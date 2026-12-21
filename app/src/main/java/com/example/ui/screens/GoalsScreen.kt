package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.UserProfile
import com.example.ui.DataUiState
import com.example.ui.theme.LocalMacroColors
import kotlin.math.roundToInt

private enum class MacroPreset(
    val label: String,
    val proteinPct: Double,
    val carbsPct: Double,
    val fatPct: Double
) {
    BALANCED("Balanced", 0.27, 0.43, 0.30),
    HIGH_PROTEIN("High Protein", 0.35, 0.35, 0.30),
    LOW_CARB("Low Carb", 0.30, 0.20, 0.50)
}

@Composable
fun GoalsScreen(
    profileState: DataUiState<UserProfile>,
    userEmail: String?,
    isSaving: Boolean,
    onSaveGoals: (displayName: String, calories: Int, protein: Int, carbs: Int, fat: Int) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val loadedProfile = (profileState as? DataUiState.Success)?.data ?: UserProfile()
    var displayName by remember(loadedProfile.displayName) { mutableStateOf(loadedProfile.displayName) }
    var calorieGoal by remember(loadedProfile.dailyCalorieGoal) { mutableIntStateOf(loadedProfile.dailyCalorieGoal.toInt()) }
    var proteinGoal by remember(loadedProfile.proteinGoalG) { mutableIntStateOf(loadedProfile.proteinGoalG.toInt()) }
    var carbsGoal by remember(loadedProfile.carbsGoalG) { mutableIntStateOf(loadedProfile.carbsGoalG.toInt()) }
    var fatGoal by remember(loadedProfile.fatGoalG) { mutableIntStateOf(loadedProfile.fatGoalG.toInt()) }
    var activePreset by remember { mutableStateOf<MacroPreset?>(null) }

    val macroSumCalories = proteinGoal * 4 + carbsGoal * 4 + fatGoal * 9
    val macroColors = LocalMacroColors.current

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.goals_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )

            // Account card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = loadedProfile.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (!userEmail.isNullOrBlank()) {
                            Text(
                                text = userEmail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it.take(80) },
                label = { Text("Display name") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("display_name_input")
            )

            // Daily calorie target
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Daily calorie goal",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "$calorieGoal kcal",
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = macroColors.calorieAccent
                        )
                    }
                    Slider(
                        value = calorieGoal.toFloat(),
                        onValueChange = { raw ->
                            val rounded = (raw / 50f).roundToInt() * 50
                            calorieGoal = rounded.coerceIn(1000, 5000)
                            activePreset?.let { preset ->
                                proteinGoal = ((calorieGoal * preset.proteinPct) / 4.0).roundToInt()
                                carbsGoal = ((calorieGoal * preset.carbsPct) / 4.0).roundToInt()
                                fatGoal = ((calorieGoal * preset.fatPct) / 9.0).roundToInt()
                            }
                        },
                        valueRange = 1200f..4000f,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = "Quick macro presets",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MacroPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = activePreset == preset,
                                onClick = {
                                    activePreset = preset
                                    proteinGoal = ((calorieGoal * preset.proteinPct) / 4.0).roundToInt()
                                    carbsGoal = ((calorieGoal * preset.carbsPct) / 4.0).roundToInt()
                                    fatGoal = ((calorieGoal * preset.fatPct) / 9.0).roundToInt()
                                },
                                label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    GoalMacroSlider(
                        label = "Protein",
                        valueG = proteinGoal,
                        range = 40f..300f,
                        color = macroColors.protein,
                        onValueChange = {
                            activePreset = null
                            proteinGoal = it
                        }
                    )
                    GoalMacroSlider(
                        label = "Carbohydrates",
                        valueG = carbsGoal,
                        range = 40f..450f,
                        color = macroColors.carbs,
                        onValueChange = {
                            activePreset = null
                            carbsGoal = it
                        }
                    )
                    GoalMacroSlider(
                        label = "Fat",
                        valueG = fatGoal,
                        range = 25f..180f,
                        color = macroColors.fat,
                        onValueChange = {
                            activePreset = null
                            fatGoal = it
                        }
                    )

                    Text(
                        text = "Macro total equals ~$macroSumCalories kcal",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Button(
                onClick = {
                    onSaveGoals(displayName, calorieGoal, proteinGoal, carbsGoal, fatGoal)
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("save_goals_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.5.dp
                    )
                } else {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Save goals", style = MaterialTheme.typography.titleSmall)
                }
            }

            OutlinedButton(
                onClick = onSignOut,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("sign_out_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.sign_out))
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun GoalMacroSlider(
    label: String,
    valueG: Int,
    range: ClosedFloatingPointRange<Float>,
    color: androidx.compose.ui.graphics.Color,
    onValueChange: (Int) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "${valueG}g",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = color
            )
        }
        Slider(
            value = valueG.toFloat(),
            onValueChange = { onValueChange(it.roundToInt()) },
            valueRange = range
        )
    }
}
