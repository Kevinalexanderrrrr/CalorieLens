package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.ai.GeminiFoodAnalyzer
import com.example.data.firestore.NutritionRepository
import com.example.data.model.FoodAnalysisResult
import com.example.data.model.MealLog
import com.example.data.model.MealType
import com.example.data.model.UserProfile
import com.example.data.model.shiftDateKey
import com.example.data.model.todayDateKey
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface DataUiState<out T> {
    data object Loading : DataUiState<Nothing>
    data class Success<T>(val data: T) : DataUiState<T>
    data class Error(val message: String) : DataUiState<Nothing>
}

sealed interface ScanUiState {
    data object Idle : ScanUiState
    data class Analyzing(val bitmap: Bitmap, val userHint: String, val receivedChars: Int = 0) : ScanUiState
    data class ReadyToLog(
        val bitmap: Bitmap,
        val analysis: FoodAnalysisResult,
        val mealType: MealType,
        val portionMultiplier: Double,
        val isSaving: Boolean = false
    ) : ScanUiState
    data class NotFood(val bitmap: Bitmap, val reason: String) : ScanUiState
    data class Error(val bitmap: Bitmap?, val userHint: String, val message: String) : ScanUiState
}

enum class AppTab(val label: String) {
    TODAY("Today"),
    SCAN("Scan"),
    HISTORY("History"),
    GOALS("Goals")
}

class NutritionViewModel(
    private val repository: NutritionRepository,
    private val analyzer: GeminiFoodAnalyzer,
    val currentUserId: String,
    private val initialDisplayName: String
) : ViewModel() {

    private val _selectedDateKey = MutableStateFlow(todayDateKey())
    val selectedDateKey: StateFlow<String> = _selectedDateKey.asStateFlow()

    private val _selectedTab = MutableStateFlow(AppTab.TODAY)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _scanState = MutableStateFlow<ScanUiState>(ScanUiState.Idle)
    val scanState: StateFlow<ScanUiState> = _scanState.asStateFlow()

    private val _pendingHint = MutableStateFlow("")
    val pendingHint: StateFlow<String> = _pendingHint.asStateFlow()

    private val _isSavingGoals = MutableStateFlow(false)
    val isSavingGoals: StateFlow<Boolean> = _isSavingGoals.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    val profileState: StateFlow<DataUiState<UserProfile>> =
        repository.observeUserProfile(currentUserId)
            .map<UserProfile?, DataUiState<UserProfile>> { profile ->
                DataUiState.Success(
                    profile ?: UserProfile(
                        userId = currentUserId,
                        displayName = initialDisplayName
                    )
                )
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing profile", rootError)
                emit(DataUiState.Error(rootError.message ?: "Failed to load nutrition goals"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = DataUiState.Loading
            )

    val mealsState: StateFlow<DataUiState<List<MealLog>>> =
        repository.observeMeals(currentUserId)
            .map<List<MealLog>, DataUiState<List<MealLog>>> { DataUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing meals", rootError)
                emit(DataUiState.Error(rootError.message ?: "Failed to load meal log"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = DataUiState.Loading
            )

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(currentUserId, initialDisplayName)
        }
    }

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun shiftSelectedDate(deltaDays: Int) {
        _selectedDateKey.value = shiftDateKey(_selectedDateKey.value, deltaDays)
    }

    fun selectDate(dateKey: String) {
        _selectedDateKey.value = dateKey
    }

    fun updatePendingHint(hint: String) {
        _pendingHint.value = hint.take(200)
    }

    fun analyzeImageUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            val bitmap = GeminiFoodAnalyzer.decodeBitmapFromUri(context, uri)
            if (bitmap == null) {
                _scanState.value = ScanUiState.Error(
                    bitmap = null,
                    userHint = _pendingHint.value,
                    message = "Could not load that image. Please try another photo."
                )
                return@launch
            }
            analyzeBitmap(bitmap, _pendingHint.value)
        }
    }

    fun analyzeSampleMeal(context: Context) {
        viewModelScope.launch {
            val bitmap = GeminiFoodAnalyzer.decodeBitmapFromDrawable(context, R.drawable.img_auth_hero)
            if (bitmap == null) {
                _scanState.value = ScanUiState.Error(
                    bitmap = null,
                    userHint = "",
                    message = "Could not load the sample meal photo."
                )
                return@launch
            }
            _pendingHint.value = ""
            analyzeBitmap(bitmap, "")
        }
    }

    fun analyzeBitmap(bitmap: Bitmap, hint: String) {
        viewModelScope.launch {
            _scanState.value = ScanUiState.Analyzing(bitmap = bitmap, userHint = hint, receivedChars = 0)
            try {
                val result = analyzer.analyzeFoodPhoto(
                    bitmap = bitmap,
                    userHint = hint,
                    onChunkProgress = { chars ->
                        val current = _scanState.value
                        if (current is ScanUiState.Analyzing) {
                            _scanState.value = current.copy(receivedChars = chars)
                        }
                    }
                )
                if (!result.isFood) {
                    _scanState.value = ScanUiState.NotFood(
                        bitmap = bitmap,
                        reason = result.notFoodReason.ifBlank { "No recognizable food was found in this image." }
                    )
                } else {
                    _scanState.value = ScanUiState.ReadyToLog(
                        bitmap = bitmap,
                        analysis = result,
                        mealType = MealType.suggestForCurrentHour(),
                        portionMultiplier = 1.0
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini food analysis timed out", e)
                _scanState.value = ScanUiState.Error(
                    bitmap = bitmap,
                    userHint = hint,
                    message = "Analysis timed out. Please try again with a clearer photo or stable connection."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini food analysis failed", e)
                _scanState.value = ScanUiState.Error(
                    bitmap = bitmap,
                    userHint = hint,
                    message = e.localizedMessage ?: "Failed to analyze the food photo."
                )
            }
        }
    }

    fun updateScanMealType(mealType: MealType) {
        val current = _scanState.value
        if (current is ScanUiState.ReadyToLog) {
            _scanState.value = current.copy(mealType = mealType)
        }
    }

    fun updateScanPortion(multiplier: Double) {
        val current = _scanState.value
        if (current is ScanUiState.ReadyToLog) {
            _scanState.value = current.copy(portionMultiplier = multiplier.coerceIn(0.25, 10.0))
        }
    }

    fun saveScannedMeal(context: Context) {
        val current = _scanState.value as? ScanUiState.ReadyToLog ?: return
        if (current.isSaving) return
        viewModelScope.launch {
            _scanState.value = current.copy(isSaving = true)
            val savedFileName = NutritionRepository.saveLocalThumbnail(context, current.bitmap)
            val result = repository.addMeal(
                userId = currentUserId,
                analysis = current.analysis,
                mealType = current.mealType,
                dateKey = _selectedDateKey.value,
                portionMultiplier = current.portionMultiplier,
                localImageName = savedFileName
            )
            result.fold(
                onSuccess = {
                    val cal = current.analysis.scaledCalories(current.portionMultiplier)
                    _snackbarEvents.tryEmit("Logged ${current.analysis.mealName} ($cal kcal)")
                    _pendingHint.value = ""
                    _scanState.value = ScanUiState.Idle
                    _selectedTab.value = AppTab.TODAY
                },
                onFailure = { error ->
                    NutritionRepository.deleteLocalThumbnail(context, savedFileName)
                    _scanState.value = current.copy(isSaving = false)
                    _snackbarEvents.tryEmit(error.localizedMessage ?: "Could not save meal")
                }
            )
        }
    }

    fun resetScan() {
        _scanState.value = ScanUiState.Idle
    }

    fun updateMeal(meal: MealLog, newMultiplier: Double, newMealType: MealType, onDone: () -> Unit) {
        viewModelScope.launch {
            val result = repository.updateMealPortion(currentUserId, meal, newMultiplier, newMealType)
            result.fold(
                onSuccess = {
                    _snackbarEvents.tryEmit("Updated ${meal.name}")
                    onDone()
                },
                onFailure = { error ->
                    _snackbarEvents.tryEmit(error.localizedMessage ?: "Failed to update meal")
                }
            )
        }
    }

    fun deleteMeal(context: Context, meal: MealLog, onDone: () -> Unit) {
        viewModelScope.launch {
            val result = repository.deleteMeal(currentUserId, meal.id)
            result.fold(
                onSuccess = {
                    NutritionRepository.deleteLocalThumbnail(context, meal.localImageName)
                    _snackbarEvents.tryEmit("Removed ${meal.name}")
                    onDone()
                },
                onFailure = { error ->
                    _snackbarEvents.tryEmit(error.localizedMessage ?: "Failed to remove meal")
                }
            )
        }
    }

    fun saveGoals(
        displayName: String,
        dailyCalorieGoal: Int,
        proteinGoalG: Int,
        carbsGoalG: Int,
        fatGoalG: Int
    ) {
        viewModelScope.launch {
            _isSavingGoals.value = true
            val result = repository.updateGoals(
                userId = currentUserId,
                displayName = displayName,
                dailyCalorieGoal = dailyCalorieGoal,
                proteinGoalG = proteinGoalG,
                carbsGoalG = carbsGoalG,
                fatGoalG = fatGoalG
            )
            _isSavingGoals.value = false
            result.fold(
                onSuccess = { _snackbarEvents.tryEmit("Nutrition goals saved") },
                onFailure = { error ->
                    _snackbarEvents.tryEmit(error.localizedMessage ?: "Could not save goals")
                }
            )
        }
    }

    private companion object {
        const val TAG = "NutritionVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
