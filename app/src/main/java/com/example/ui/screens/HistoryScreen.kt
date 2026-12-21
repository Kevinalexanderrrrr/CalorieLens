package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.MealLog
import com.example.data.model.UserProfile
import com.example.data.model.formatDisplayDate
import com.example.data.model.formatShortDayLabel
import com.example.data.model.formatShortMonthDay
import com.example.data.model.lastNDaysKeys
import com.example.data.model.todayDateKey
import com.example.ui.DataUiState
import com.example.ui.theme.LocalMacroColors
import kotlin.math.max

data class DailyNutritionSummary(
    val dateKey: String,
    val calories: Int,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val mealCount: Int
)

@Composable
fun HistoryScreen(
    profileState: DataUiState<UserProfile>,
    mealsState: DataUiState<List<MealLog>>,
    onDayClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val profile = (profileState as? DataUiState.Success)?.data ?: UserProfile()
    val allMeals = (mealsState as? DataUiState.Success)?.data.orEmpty()
    val goal = profile.dailyCalorieGoal.toInt().coerceAtLeast(800)

    val last7Keys = remember { lastNDaysKeys(7, todayDateKey()) }
    val summariesByDay = remember(allMeals) {
        allMeals.groupBy { it.dateKey }.mapValues { (dateKey, meals) ->
            DailyNutritionSummary(
                dateKey = dateKey,
                calories = meals.sumOf { it.calories }.toInt(),
                proteinG = meals.sumOf { it.proteinG },
                carbsG = meals.sumOf { it.carbsG },
                fatG = meals.sumOf { it.fatG },
                mealCount = meals.size
            )
        }
    }

    val last7Summaries = remember(last7Keys, summariesByDay) {
        last7Keys.map { key ->
            summariesByDay[key] ?: DailyNutritionSummary(key, 0, 0.0, 0.0, 0.0, 0)
        }
    }

    val activeDays = last7Summaries.filter { it.mealCount > 0 }
    val avgCalories = if (activeDays.isNotEmpty()) activeDays.sumOf { it.calories } / activeDays.size else 0
    val avgProtein = if (activeDays.isNotEmpty()) (activeDays.sumOf { it.proteinG } / activeDays.size).toInt() else 0
    val onTargetCount = activeDays.count { it.calories <= goal + 150 }

    val historyList = remember(summariesByDay) {
        summariesByDay.values.sortedByDescending { it.dateKey }
    }

    val macroColors = LocalMacroColors.current

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column {
                    Text(
                        text = stringResource(R.string.history_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.history_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Summary KPI Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SummaryStatCard(
                        label = "Daily avg",
                        value = if (avgCalories > 0) "$avgCalories" else "—",
                        unit = "kcal",
                        modifier = Modifier.weight(1f)
                    )
                    SummaryStatCard(
                        label = "Avg protein",
                        value = if (avgProtein > 0) "$avgProtein" else "—",
                        unit = "grams",
                        modifier = Modifier.weight(1f)
                    )
                    SummaryStatCard(
                        label = "On target",
                        value = "$onTargetCount/${activeDays.size}",
                        unit = "days",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 7-day Bar Chart Card
            item {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    shadowElevation = 0.5.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.TrendingUp,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Last 7 days",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = "Goal: $goal kcal",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        val maxScale = max(
                            goal.toFloat() * 1.15f,
                            (last7Summaries.maxOfOrNull { it.calories } ?: 0).toFloat() * 1.1f
                        ).coerceAtLeast(1000f)

                        val barColorPrimary = MaterialTheme.colorScheme.primary
                        val barColorOver = macroColors.calorieAccent
                        val barTrack = MaterialTheme.colorScheme.surfaceVariant
                        val goalLineColor = MaterialTheme.colorScheme.outline

                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                        ) {
                            val goalY = size.height * (1f - (goal.toFloat() / maxScale))
                            val slotWidth = size.width / last7Summaries.size
                            val barWidth = (slotWidth * 0.54f).coerceAtMost(36.dp.toPx())
                            val corner = CornerRadius(10.dp.toPx(), 10.dp.toPx())

                            last7Summaries.forEachIndexed { idx, day ->
                                val x = idx * slotWidth + (slotWidth - barWidth) / 2f
                                drawRoundRect(
                                    color = barTrack,
                                    topLeft = Offset(x, 0f),
                                    size = Size(barWidth, size.height),
                                    cornerRadius = corner
                                )
                                if (day.calories > 0) {
                                    val barHeight = (size.height * (day.calories / maxScale)).coerceIn(8f, size.height)
                                    val y = size.height - barHeight
                                    drawRoundRect(
                                        color = if (day.calories > goal) barColorOver else barColorPrimary,
                                        topLeft = Offset(x, y),
                                        size = Size(barWidth, barHeight),
                                        cornerRadius = corner
                                    )
                                }
                            }

                            drawLine(
                                color = goalLineColor,
                                start = Offset(0f, goalY),
                                end = Offset(size.width, goalY),
                                strokeWidth = 2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
                            )
                        }

                        Row(modifier = Modifier.fillMaxWidth()) {
                            last7Summaries.forEach { day ->
                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = formatShortDayLabel(day.dateKey),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (day.dateKey == todayDateKey()) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Logged days",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (historyList.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocalFireDepartment,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = "Your meal history will appear here once you log your first scan.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(items = historyList, key = { it.dateKey }) { day ->
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { onDayClick(day.dateKey) }
                            .testTag("history_day_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = formatDisplayDate(day.dateKey),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${formatShortMonthDay(day.dateKey)} • ${day.mealCount} meals • P ${day.proteinG.toInt()}g  C ${day.carbsG.toInt()}g  F ${day.fatG.toInt()}g",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "${day.calories} kcal",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (day.calories > goal) macroColors.calorieAccent else MaterialTheme.colorScheme.primary
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                                    contentDescription = "Open day",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryStatCard(
    label: String,
    value: String,
    unit: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = unit,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
