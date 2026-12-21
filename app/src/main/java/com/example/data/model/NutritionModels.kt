package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

enum class MealType(val wireValue: String, val label: String) {
    BREAKFAST("breakfast", "Breakfast"),
    LUNCH("lunch", "Lunch"),
    DINNER("dinner", "Dinner"),
    SNACK("snack", "Snack");

    companion object {
        fun fromWire(raw: String?): MealType =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: LUNCH

        fun suggestForCurrentHour(): MealType {
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            return when (hour) {
                in 5..10 -> BREAKFAST
                in 11..15 -> LUNCH
                in 17..22 -> DINNER
                else -> SNACK
            }
        }
    }
}

enum class ConfidenceLevel(val wireValue: String, val label: String) {
    HIGH("high", "High accuracy"),
    MEDIUM("medium", "Moderate"),
    LOW("low", "Estimate");

    companion object {
        fun fromWire(raw: String?): ConfidenceLevel =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: MEDIUM
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Friend",
    val dailyCalorieGoal: Long = 2000L,
    val proteinGoalG: Long = 135L,
    val carbsGoalG: Long = 215L,
    val fatGoalG: Long = 67L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MealItemBreakdown(
    val name: String = "",
    val portion: String = "",
    val calories: Long = 0L,
    val proteinG: Double = 0.0,
    val carbsG: Double = 0.0,
    val fatG: Double = 0.0
)

@Keep
@IgnoreExtraProperties
data class MealLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val mealType: String = MealType.LUNCH.wireValue,
    val dateKey: String = todayDateKey(),
    val servingSize: String = "1 serving",
    val portionMultiplier: Double = 1.0,
    val calories: Long = 0L,
    val proteinG: Double = 0.0,
    val carbsG: Double = 0.0,
    val fatG: Double = 0.0,
    val fiberG: Double = 0.0,
    val sugarG: Double = 0.0,
    val sodiumMg: Long = 0L,
    val healthScore: Long = 7L,
    val confidence: String = ConfidenceLevel.MEDIUM.wireValue,
    val notes: String? = null,
    val items: List<MealItemBreakdown> = emptyList(),
    val localImageName: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val mealTypeEnum: MealType get() = MealType.fromWire(mealType)
    val confidenceEnum: ConfidenceLevel get() = ConfidenceLevel.fromWire(confidence)
}

data class FoodAnalysisResult(
    val isFood: Boolean,
    val notFoodReason: String = "",
    val mealName: String,
    val servingSize: String,
    val calories: Int,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val fiberG: Double,
    val sugarG: Double,
    val sodiumMg: Int,
    val healthScore: Int,
    val confidence: ConfidenceLevel,
    val notes: String,
    val items: List<MealItemBreakdown>
) {
    fun scaledCalories(multiplier: Double): Int = (calories * multiplier).roundToInt().coerceIn(0, 15000)
    fun scaledProtein(multiplier: Double): Double = roundOneDecimal((proteinG * multiplier).coerceIn(0.0, 1000.0))
    fun scaledCarbs(multiplier: Double): Double = roundOneDecimal((carbsG * multiplier).coerceIn(0.0, 1500.0))
    fun scaledFat(multiplier: Double): Double = roundOneDecimal((fatG * multiplier).coerceIn(0.0, 1000.0))
    fun scaledFiber(multiplier: Double): Double = roundOneDecimal((fiberG * multiplier).coerceIn(0.0, 300.0))
    fun scaledSugar(multiplier: Double): Double = roundOneDecimal((sugarG * multiplier).coerceIn(0.0, 500.0))
    fun scaledSodium(multiplier: Double): Int = (sodiumMg * multiplier).roundToInt().coerceIn(0, 20000)
}

fun roundOneDecimal(value: Double): Double = (value * 10.0).roundToInt() / 10.0

fun todayDateKey(): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    return sdf.format(Calendar.getInstance().time)
}

fun shiftDateKey(dateKey: String, deltaDays: Int): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val cal = Calendar.getInstance()
    runCatching { sdf.parse(dateKey) }.getOrNull()?.let { cal.time = it }
    cal.add(Calendar.DAY_OF_YEAR, deltaDays)
    return sdf.format(cal.time)
}

fun lastNDaysKeys(days: Int, anchorDateKey: String = todayDateKey()): List<String> =
    (days - 1 downTo 0).map { offset -> shiftDateKey(anchorDateKey, -offset) }

fun formatDisplayDate(dateKey: String): String {
    val today = todayDateKey()
    val yesterday = shiftDateKey(today, -1)
    val tomorrow = shiftDateKey(today, 1)
    return when (dateKey) {
        today -> "Today"
        yesterday -> "Yesterday"
        tomorrow -> "Tomorrow"
        else -> {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val formatter = SimpleDateFormat("EEE, MMM d", Locale.US)
            val parsed = runCatching { parser.parse(dateKey) }.getOrNull()
            if (parsed != null) formatter.format(parsed) else dateKey
        }
    }
}

fun formatShortDayLabel(dateKey: String): String {
    val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val formatter = SimpleDateFormat("EEE", Locale.US)
    val parsed = runCatching { parser.parse(dateKey) }.getOrNull()
    return if (parsed != null) formatter.format(parsed).take(3) else dateKey.takeLast(2)
}

fun formatShortMonthDay(dateKey: String): String {
    val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val formatter = SimpleDateFormat("MMM d", Locale.US)
    val parsed = runCatching { parser.parse(dateKey) }.getOrNull()
    return if (parsed != null) formatter.format(parsed) else dateKey
}

fun formatTimeFromTimestamp(timestamp: Timestamp?): String {
    if (timestamp == null) return "Just now"
    val formatter = SimpleDateFormat("h:mm a", Locale.getDefault())
    return formatter.format(timestamp.toDate())
}

fun formatGrams(value: Double): String {
    return if (value % 1.0 == 0.0) {
        "${value.toInt()}g"
    } else {
        "${roundOneDecimal(value)}g"
    }
}
