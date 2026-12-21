package com.example.data.firestore

import android.content.Context
import android.graphics.Bitmap
import com.example.R
import com.example.data.model.FoodAnalysisResult
import com.example.data.model.MealLog
import com.example.data.model.MealType
import com.example.data.model.UserProfile
import com.example.data.model.roundOneDecimal
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class NutritionRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(uid == expectedUserId) { "Signed-in account changed; refusing cross-user operation." }
        return uid
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> {
        val path = "users/$userId"
        return db.collection("users").document(userId)
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) {
                    null
                } else {
                    snapshot.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                    handleFirestoreError(exceptionToLog, OperationType.GET, path)
                }
                throw error
            }
    }

    suspend fun ensureUserProfile(userId: String, displayName: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val safeName = displayName.trim().ifBlank { "Friend" }.take(80)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "dailyCalorieGoal" to 2000,
                    "proteinGoalG" to 135,
                    "carbsGoalG" to 215,
                    "fatGoalG" to 67,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateGoals(
        userId: String,
        displayName: String,
        dailyCalorieGoal: Int,
        proteinGoalG: Int,
        carbsGoalG: Int,
        fatGoalG: Int
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val safeName = displayName.trim().ifBlank { "Friend" }.take(80)
            val safeCalories = dailyCalorieGoal.coerceIn(800, 10000)
            val safeProtein = proteinGoalG.coerceIn(20, 500)
            val safeCarbs = carbsGoalG.coerceIn(20, 800)
            val safeFat = fatGoalG.coerceIn(15, 300)
            db.collection("users").document(uid).update(
                mapOf(
                    "displayName" to safeName,
                    "dailyCalorieGoal" to safeCalories,
                    "proteinGoalG" to safeProtein,
                    "carbsGoalG" to safeCarbs,
                    "fatGoalG" to safeFat,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeMeals(userId: String): Flow<List<MealLog>> {
        val path = "users/$userId/meals"
        return db.collection("users").document(userId).collection("meals")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    MealLog::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                    handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                }
                throw error
            }
    }

    suspend fun addMeal(
        userId: String,
        analysis: FoodAnalysisResult,
        mealType: MealType,
        dateKey: String,
        portionMultiplier: Double,
        localImageName: String?
    ): Result<String> {
        var docPath = "users/$userId/meals"
        return try {
            val uid = requireUserId(userId)
            val docRef = db.collection("users").document(uid).collection("meals").document()
            docPath = docRef.path

            val safeMultiplier = portionMultiplier.coerceIn(0.25, 10.0)
            val scaledItems = analysis.items.take(20).map { item ->
                mapOf(
                    "name" to item.name.take(80),
                    "portion" to item.portion.take(40),
                    "calories" to (item.calories * safeMultiplier).toInt().coerceIn(0, 15000),
                    "proteinG" to roundOneDecimal((item.proteinG * safeMultiplier).coerceIn(0.0, 1000.0)),
                    "carbsG" to roundOneDecimal((item.carbsG * safeMultiplier).coerceIn(0.0, 1500.0)),
                    "fatG" to roundOneDecimal((item.fatG * safeMultiplier).coerceIn(0.0, 1000.0))
                )
            }

            val baseMap = mutableMapOf<String, Any?>(
                "userId" to uid,
                "name" to analysis.mealName.trim().ifBlank { "Logged Meal" }.take(120),
                "mealType" to mealType.wireValue,
                "dateKey" to dateKey,
                "servingSize" to analysis.servingSize.trim().ifBlank { "1 serving" }.take(80),
                "portionMultiplier" to safeMultiplier,
                "calories" to analysis.scaledCalories(safeMultiplier),
                "proteinG" to analysis.scaledProtein(safeMultiplier),
                "carbsG" to analysis.scaledCarbs(safeMultiplier),
                "fatG" to analysis.scaledFat(safeMultiplier),
                "fiberG" to analysis.scaledFiber(safeMultiplier),
                "sugarG" to analysis.scaledSugar(safeMultiplier),
                "sodiumMg" to analysis.scaledSodium(safeMultiplier),
                "healthScore" to analysis.healthScore.coerceIn(1, 10),
                "confidence" to analysis.confidence.wireValue,
                "notes" to analysis.notes.trim().takeIf { it.isNotEmpty() }?.take(500),
                "items" to scaledItems,
                "localImageName" to localImageName?.trim()?.takeIf { it.isNotEmpty() }?.take(120),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            @Suppress("UNCHECKED_CAST")
            val cleanPayload = baseMap.filterValues { it != null } as Map<String, Any>

            docRef.set(cleanPayload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateMealPortion(
        userId: String,
        meal: MealLog,
        newMultiplier: Double,
        newMealType: MealType
    ): Result<Unit> {
        val docPath = "users/$userId/meals/${meal.id}"
        return try {
            val uid = requireUserId(userId)
            require(meal.id.isNotBlank()) { "Meal ID must not be blank." }

            val oldMultiplier = meal.portionMultiplier.coerceIn(0.25, 10.0)
            val safeNewMultiplier = newMultiplier.coerceIn(0.25, 10.0)
            val ratio = safeNewMultiplier / oldMultiplier

            val updatedItems = meal.items.take(20).map { item ->
                mapOf(
                    "name" to item.name.take(80),
                    "portion" to item.portion.take(40),
                    "calories" to (item.calories * ratio).toInt().coerceIn(0, 15000),
                    "proteinG" to roundOneDecimal((item.proteinG * ratio).coerceIn(0.0, 1000.0)),
                    "carbsG" to roundOneDecimal((item.carbsG * ratio).coerceIn(0.0, 1500.0)),
                    "fatG" to roundOneDecimal((item.fatG * ratio).coerceIn(0.0, 1000.0))
                )
            }

            db.collection("users").document(uid).collection("meals").document(meal.id).update(
                mapOf(
                    "mealType" to newMealType.wireValue,
                    "portionMultiplier" to roundOneDecimal(safeNewMultiplier),
                    "calories" to (meal.calories * ratio).toInt().coerceIn(0, 15000),
                    "proteinG" to roundOneDecimal((meal.proteinG * ratio).coerceIn(0.0, 1000.0)),
                    "carbsG" to roundOneDecimal((meal.carbsG * ratio).coerceIn(0.0, 1500.0)),
                    "fatG" to roundOneDecimal((meal.fatG * ratio).coerceIn(0.0, 1000.0)),
                    "fiberG" to roundOneDecimal((meal.fiberG * ratio).coerceIn(0.0, 300.0)),
                    "sugarG" to roundOneDecimal((meal.sugarG * ratio).coerceIn(0.0, 500.0)),
                    "sodiumMg" to (meal.sodiumMg * ratio).toInt().coerceIn(0, 20000),
                    "items" to updatedItems,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMeal(userId: String, mealId: String): Result<Unit> {
        val docPath = "users/$userId/meals/$mealId"
        return try {
            val uid = requireUserId(userId)
            require(mealId.isNotBlank()) { "Meal ID must not be blank." }
            db.collection("users").document(uid).collection("meals").document(mealId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    companion object {
        suspend fun saveLocalThumbnail(context: Context, bitmap: Bitmap): String? =
            withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(context.applicationContext.filesDir, "meals")
                    if (!dir.exists()) dir.mkdirs()
                    val fileName = "meal_${UUID.randomUUID()}.jpg"
                    val file = File(dir, fileName)
                    val maxEdge = 512
                    val scaled = if (bitmap.width > maxEdge || bitmap.height > maxEdge) {
                        val ratio = maxEdge.toFloat() / maxOf(bitmap.width, bitmap.height)
                        Bitmap.createScaledBitmap(
                            bitmap,
                            (bitmap.width * ratio).toInt().coerceAtLeast(1),
                            (bitmap.height * ratio).toInt().coerceAtLeast(1),
                            true
                        )
                    } else {
                        bitmap
                    }
                    FileOutputStream(file).use { out ->
                        scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
                    }
                    fileName
                }.getOrNull()
            }

        fun resolveLocalThumbnail(context: Context, fileName: String?): File? {
            if (fileName.isNullOrBlank()) return null
            val safeName = File(fileName).name
            val file = File(File(context.applicationContext.filesDir, "meals"), safeName)
            return file.takeIf { it.exists() }
        }

        fun deleteLocalThumbnail(context: Context, fileName: String?) {
            if (fileName.isNullOrBlank()) return
            runCatching {
                resolveLocalThumbnail(context, fileName)?.delete()
            }
        }
    }
}
