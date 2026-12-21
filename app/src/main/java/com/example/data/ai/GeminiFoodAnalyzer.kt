package com.example.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import com.example.data.model.ConfidenceLevel
import com.example.data.model.FoodAnalysisResult
import com.example.data.model.MealItemBreakdown
import com.example.data.model.roundOneDecimal
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import kotlin.math.max

private const val TAG = "GeminiFoodAnalyzer"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

private val foodItemSchema = Schema.obj(
    properties = mapOf(
        "name" to Schema.string(description = "Specific ingredient or food component name"),
        "portion" to Schema.string(description = "Estimated portion weight/volume, e.g. '140g' or '1 cup'"),
        "calories" to Schema.integer(description = "Estimated calories (kcal) for this item"),
        "proteinG" to Schema.double(description = "Protein in grams"),
        "carbsG" to Schema.double(description = "Total carbohydrates in grams"),
        "fatG" to Schema.double(description = "Total fat in grams")
    )
)

private val foodAnalysisSchema = Schema.obj(
    properties = mapOf(
        "isFood" to Schema.boolean(
            description = "True if the photo clearly depicts edible food or beverages; false otherwise."
        ),
        "notFoodReason" to Schema.string(
            description = "If isFood is false, briefly explain what the image shows instead. Empty string when isFood is true."
        ),
        "mealName" to Schema.string(
            description = "Concise appetizing name of the meal (e.g. 'Seared Salmon Quinoa Bowl')"
        ),
        "servingSize" to Schema.string(
            description = "Total estimated serving size (e.g. '1 bowl (~420g)')"
        ),
        "calories" to Schema.integer(
            description = "Accurate total estimated kcal matching sum of items and 4*protein + 4*carbs + 9*fat."
        ),
        "proteinG" to Schema.double(description = "Total protein in grams"),
        "carbsG" to Schema.double(description = "Total carbohydrates in grams"),
        "fatG" to Schema.double(description = "Total fat in grams"),
        "fiberG" to Schema.double(description = "Total dietary fiber in grams"),
        "sugarG" to Schema.double(description = "Total sugar in grams"),
        "sodiumMg" to Schema.integer(description = "Estimated sodium in milligrams"),
        "healthScore" to Schema.integer(
            description = "Holistic nutrition balance score from 1 (very indulgent) to 10 (nutrient-dense whole foods)"
        ),
        "confidence" to Schema.enumeration(
            values = listOf("high", "medium", "low"),
            description = "Visual estimation confidence considering lighting, occlusion, and hidden ingredients."
        ),
        "notes" to Schema.string(
            description = "1-2 concise sentences of practical nutritional insight, including hidden oil/dressing assumptions."
        ),
        "items" to Schema.array(
            items = foodItemSchema,
            description = "Individual food components visible in the photo (up to 15 items)."
        )
    )
)

private val SYSTEM_INSTRUCTION = content {
    text(
        """
        You are an expert registered dietitian and computer-vision nutrition analyst.
        When shown a photo of food:
        1. Verify whether the image contains food or beverages. If not, set isFood=false and explain politely in notFoodReason (set all numbers to 0, items to []).
        2. Estimate portion weights realistically using visual depth cues: plate diameter (standard dinner plate ~26cm), bowl depth, utensils, cup sizes, and relative food heights.
        3. Decompose the meal into every visible component in `items`, including hidden high-density calories when evident (cooking oil sheen, dressings, sauces, butter, cheese, toasted seeds, avocado).
        4. Use USDA FoodData Central standard nutritional densities so item calories sum closely to total `calories` and satisfy 4*proteinG + 4*carbsG + 9*fatG ≈ calories.
        5. Honor any extra user hint (e.g., preparation method, restaurant portion, dairy-free swap).
        6. Keep `notes` concise, grounded, and constructive without lecturing.
        """.trimIndent()
    )
}

class GeminiFoodAnalyzer {
    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = foodAnalysisSchema
        maxOutputTokens = 4096
        temperature = 0.2f
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; use LOW.
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = SYSTEM_INSTRUCTION
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = SYSTEM_INSTRUCTION
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun analyzeFoodPhoto(
        bitmap: Bitmap,
        userHint: String = "",
        onChunkProgress: ((Int) -> Unit)? = null
    ): FoodAnalysisResult {
        val optimizedBitmap = withContext(Dispatchers.Default) {
            scaleDownBitmap(bitmap, maxEdge = 1280)
        }

        val promptText = buildString {
            append("Analyze this food photograph carefully and estimate accurate calories, portion weights, and macronutrients.")
            val trimmedHint = userHint.trim()
            if (trimmedHint.isNotEmpty()) {
                append("\nAdditional context from user: ")
                append(trimmedHint)
            }
        }

        val requestContent = content {
            image(optimizedBitmap)
            text(promptText)
        }

        val jsonText = runWithFallback { model ->
            val buffer = StringBuilder()
            var receivedChars = 0
            model.generateContentStream(requestContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    receivedChars += delta.length
                    onChunkProgress?.invoke(receivedChars)
                }
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("Gemini returned an empty nutrition response. Please try again.")
        }

        return parseAnalysisJson(jsonText)
    }

    private fun parseAnalysisJson(rawJson: String): FoodAnalysisResult {
        val json = JSONObject(rawJson)
        val isFood = json.optBoolean("isFood", true)
        if (!isFood) {
            return FoodAnalysisResult(
                isFood = false,
                notFoodReason = json.optString("notFoodReason", "No recognizable food or drink was detected in this photo."),
                mealName = "",
                servingSize = "",
                calories = 0,
                proteinG = 0.0,
                carbsG = 0.0,
                fatG = 0.0,
                fiberG = 0.0,
                sugarG = 0.0,
                sodiumMg = 0,
                healthScore = 1,
                confidence = ConfidenceLevel.LOW,
                notes = "",
                items = emptyList()
            )
        }

        val itemsList = mutableListOf<MealItemBreakdown>()
        val itemsJson = json.optJSONArray("items")
        if (itemsJson != null) {
            val count = itemsJson.length().coerceAtMost(20)
            for (i in 0 until count) {
                val obj = itemsJson.optJSONObject(i) ?: continue
                itemsList.add(
                    MealItemBreakdown(
                        name = obj.optString("name", "Food item").take(80),
                        portion = obj.optString("portion", "1 serving").take(40),
                        calories = obj.optInt("calories", 0).coerceIn(0, 15000).toLong(),
                        proteinG = roundOneDecimal(obj.optDouble("proteinG", 0.0).coerceIn(0.0, 1000.0)),
                        carbsG = roundOneDecimal(obj.optDouble("carbsG", 0.0).coerceIn(0.0, 1500.0)),
                        fatG = roundOneDecimal(obj.optDouble("fatG", 0.0).coerceIn(0.0, 1000.0))
                    )
                )
            }
        }

        return FoodAnalysisResult(
            isFood = true,
            mealName = json.optString("mealName", "Scanned Meal").ifBlank { "Scanned Meal" }.take(120),
            servingSize = json.optString("servingSize", "1 serving").ifBlank { "1 serving" }.take(80),
            calories = json.optInt("calories", 0).coerceIn(0, 15000),
            proteinG = roundOneDecimal(json.optDouble("proteinG", 0.0).coerceIn(0.0, 1000.0)),
            carbsG = roundOneDecimal(json.optDouble("carbsG", 0.0).coerceIn(0.0, 1500.0)),
            fatG = roundOneDecimal(json.optDouble("fatG", 0.0).coerceIn(0.0, 1000.0)),
            fiberG = roundOneDecimal(json.optDouble("fiberG", 0.0).coerceIn(0.0, 300.0)),
            sugarG = roundOneDecimal(json.optDouble("sugarG", 0.0).coerceIn(0.0, 500.0)),
            sodiumMg = json.optInt("sodiumMg", 0).coerceIn(0, 20000),
            healthScore = json.optInt("healthScore", 7).coerceIn(1, 10),
            confidence = ConfidenceLevel.fromWire(json.optString("confidence", "medium")),
            notes = json.optString("notes", "").take(500),
            items = itemsList
        )
    }

    companion object {
        fun scaleDownBitmap(source: Bitmap, maxEdge: Int): Bitmap {
            val longest = max(source.width, source.height)
            if (longest <= maxEdge) return source
            val ratio = maxEdge.toFloat() / longest.toFloat()
            val targetW = (source.width * ratio).toInt().coerceAtLeast(1)
            val targetH = (source.height * ratio).toInt().coerceAtLeast(1)
            return Bitmap.createScaledBitmap(source, targetW, targetH, true)
        }

        suspend fun decodeBitmapFromUri(context: Context, uri: Uri, maxEdge: Int = 1280): Bitmap? =
            withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = context.applicationContext.contentResolver
                    // 1. Read bounds only
                    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    resolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, boundsOpts)
                    }
                    val origW = boundsOpts.outWidth
                    val origH = boundsOpts.outHeight
                    if (origW <= 0 || origH <= 0) return@runCatching null

                    var sampleSize = 1
                    while (max(origW, origH) / sampleSize > maxEdge * 2) {
                        sampleSize *= 2
                    }

                    val decodeOpts = BitmapFactory.Options().apply {
                        inSampleSize = sampleSize
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    val raw = resolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, decodeOpts)
                    } ?: return@runCatching null

                    val rotationDegrees = resolver.openInputStream(uri)?.use { stream ->
                        val exif = ExifInterface(stream)
                        when (exif.getAttributeInt(
                            ExifInterface.TAG_ORIENTATION,
                            ExifInterface.ORIENTATION_NORMAL
                        )) {
                            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                            else -> 0f
                        }
                    } ?: 0f

                    val rotated = if (rotationDegrees != 0f) {
                        val matrix = Matrix().apply { postRotate(rotationDegrees) }
                        Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
                    } else {
                        raw
                    }

                    scaleDownBitmap(rotated, maxEdge)
                }.onFailure {
                    Log.e(TAG, "Failed to decode bitmap from URI: $uri", it)
                }.getOrNull()
            }

        suspend fun decodeBitmapFromDrawable(context: Context, resId: Int, maxEdge: Int = 1280): Bitmap? =
            withContext(Dispatchers.IO) {
                runCatching {
                    val raw = BitmapFactory.decodeResource(context.resources, resId) ?: return@runCatching null
                    scaleDownBitmap(raw, maxEdge)
                }.getOrNull()
            }
    }
}
