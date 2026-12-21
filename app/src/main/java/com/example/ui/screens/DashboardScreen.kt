package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.MealLog
import com.example.data.model.MealType
import com.example.data.model.UserProfile
import com.example.data.model.formatDisplayDate
import com.example.data.model.todayDateKey
import com.example.ui.DataUiState
import com.example.ui.components.CalorieProgressRing
import com.example.ui.components.MacroProgressColumn
import com.example.ui.components.MealLogCard
import com.example.ui.components.mealTypeIcon
import com.example.ui.theme.LocalMacroColors

@Composable
fun DashboardScreen(
    profileState: DataUiState<UserProfile>,
    mealsState: DataUiState<List<MealLog>>,
    selectedDateKey: String,
    onPrevDay: () -> Unit,
    onNextDay: () -> Unit,
    onScanClick: () -> Unit,
    onMealClick: (MealLog) -> Unit,
    modifier: Modifier = Modifier
) {
    val profile = (profileState as? DataUiState.Success)?.data ?: UserProfile()
    val allMeals = (mealsState as? DataUiState.Success)?.data.orEmpty()
    val dayMeals = remember(allMeals, selectedDateKey) {
        allMeals.filter { it.dateKey == selectedDateKey }
    }

    val totalCalories = remember(dayMeals) { dayMeals.sumOf { it.calories }.toInt() }
    val totalProtein = remember(dayMeals) { dayMeals.sumOf { it.proteinG } }
    val totalCarbs = remember(dayMeals) { dayMeals.sumOf { it.carbsG } }
    val totalFat = remember(dayMeals) { dayMeals.sumOf { it.fatG } }

    val groupedMeals = remember(dayMeals) {
        MealType.entries.mapNotNull { type ->
            val entries = dayMeals.filter { it.mealTypeEnum == type }
            if (entries.isEmpty()) null else type to entries
        }
    }

    val isToday = selectedDateKey == todayDateKey()
    val macroColors = LocalMacroColors.current

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header & Date Navigator
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Hi, ${profile.displayName.substringBefore(" ")}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onPrevDay,
                                modifier = Modifier.testTag("prev_day_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                    contentDescription = stringResource(R.string.cd_previous_day)
                                )
                            }
                            Text(
                                text = formatDisplayDate(selectedDateKey),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            IconButton(
                                onClick = onNextDay,
                                enabled = !isToday,
                                modifier = Modifier.testTag("next_day_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = stringResource(R.string.cd_next_day)
                                )
                            }
                        }
                    }
                }
            }

            // Calorie Ring Hero Card
            item {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            CalorieProgressRing(
                                consumed = totalCalories,
                                goal = profile.dailyCalorieGoal.toInt()
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                CalorieStatRow(
                                    label = "Eaten",
                                    value = "$totalCalories kcal",
                                    accent = macroColors.calorieAccent
                                )
                                CalorieStatRow(
                                    label = "Daily goal",
                                    value = "${profile.dailyCalorieGoal} kcal",
                                    accent = MaterialTheme.colorScheme.primary
                                )
                                CalorieStatRow(
                                    label = "Meals logged",
                                    value = "${dayMeals.size}",
                                    accent = MaterialTheme.colorScheme.tertiary
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            MacroProgressColumn(
                                label = "Protein",
                                currentG = totalProtein,
                                goalG = profile.proteinGoalG.toInt(),
                                barColor = macroColors.protein,
                                trackColor = macroColors.proteinTrack,
                                modifier = Modifier.weight(1f)
                            )
                            MacroProgressColumn(
                                label = "Carbs",
                                currentG = totalCarbs,
                                goalG = profile.carbsGoalG.toInt(),
                                barColor = macroColors.carbs,
                                trackColor = macroColors.carbsTrack,
                                modifier = Modifier.weight(1f)
                            )
                            MacroProgressColumn(
                                label = "Fat",
                                currentG = totalFat,
                                goalG = profile.fatGoalG.toInt(),
                                barColor = macroColors.fat,
                                trackColor = macroColors.fatTrack,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Quick Scan CTA Card
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.dashboard_scan_banner_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Text(
                                text = stringResource(R.string.dashboard_scan_banner_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.84f)
                            )
                        }
                        Button(
                            onClick = onScanClick,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.primary
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier.testTag("dashboard_scan_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CameraAlt,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Scan",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }

            // Meal Log Section
            when (mealsState) {
                is DataUiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }

                is DataUiState.Error -> {
                    item {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = mealsState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }

                is DataUiState.Success -> {
                    if (dayMeals.isEmpty()) {
                        item {
                            EmptyMealsCard(
                                dateLabel = formatDisplayDate(selectedDateKey),
                                onScanClick = onScanClick
                            )
                        }
                    } else {
                        groupedMeals.forEach { (mealType, meals) ->
                            val sectionCalories = meals.sumOf { it.calories }
                            item(key = "header_${mealType.wireValue}") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = mealTypeIcon(mealType),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = mealType.label,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onBackground
                                        )
                                    }
                                    Text(
                                        text = "$sectionCalories kcal",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            items(items = meals, key = { it.id }) { meal ->
                                MealLogCard(
                                    meal = meal,
                                    onClick = { onMealClick(meal) }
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
private fun CalorieStatRow(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(accent)
        )
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun EmptyMealsCard(
    dateLabel: String,
    onScanClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_scan_placeholder),
                contentDescription = stringResource(R.string.cd_empty_plate),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .clip(RoundedCornerShape(18.dp))
            )
            Icon(
                imageVector = Icons.Rounded.LocalFireDepartment,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(28.dp)
            )
            Text(
                text = "No meals logged for $dateLabel",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(R.string.empty_meals_tip),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onScanClick,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.testTag("empty_scan_cta_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.CameraAlt,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.scan_first_meal))
            }
        }
    }
}
