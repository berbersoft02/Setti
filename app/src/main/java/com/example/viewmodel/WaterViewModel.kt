package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.HydrationAnalytics
import com.example.data.ReminderScheduleConfig
import com.example.data.UserSettings
import com.example.data.WaterLog
import com.example.data.WaterRepository
import com.example.notifications.ReminderScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class WaterViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: WaterRepository
    
    val userSettings: StateFlow<UserSettings>
    val todayLogs: StateFlow<List<WaterLog>>
    val allLogs: StateFlow<List<WaterLog>>

    private val _showReminderDialog = MutableStateFlow(false)
    val showReminderDialog: StateFlow<Boolean> = _showReminderDialog.asStateFlow()

    private val _activeTab = MutableStateFlow(0) // 0: Boire, 1: Historique, 2: Réglages
    val activeTab: StateFlow<Int> = _activeTab.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    init {
        val database = AppDatabase.getDatabase(application)
        repository = WaterRepository(database.waterDao())

        viewModelScope.launch {
            repository.ensureDefaultSettings()
        }

        userSettings = repository.getUserSettings()
            .map { it ?: UserSettings() }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = UserSettings()
            )

        allLogs = repository.getAllLogs()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList()
            )

        todayLogs = allLogs
            .map { logs ->
                val todayStr = HydrationAnalytics.formatDate(System.currentTimeMillis())
                logs.filter { it.dateString == todayStr }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList()
            )

        // Keep scheduled water reminders in sync without resetting the timer on cold starts or unrelated edits.
        viewModelScope.launch {
            var previousConfig: ReminderScheduleConfig? = null
            repository.getUserSettings()
                .filterNotNull()
                .distinctUntilChangedBy { it.toReminderScheduleConfig() }
                .collect { settings ->
                    val currentConfig = settings.toReminderScheduleConfig()
                    val forceReplace = previousConfig != null
                    previousConfig = currentConfig
                    ReminderScheduler.schedule(getApplication(), settings, forceReplacePeriodic = forceReplace)
                }
        }
    }

    fun setActiveTab(tabIndex: Int) {
        _activeTab.value = tabIndex
    }

    fun drinkWater(amountMl: Int = 250) {
        if (amountMl <= 0) return
        viewModelScope.launch {
            repository.addWaterLog(amountMl)
            _toastMessage.value = "+$amountMl ml d'eau enregistré ! Bravo ! 💧"
        }
    }

    fun removeLog(id: Int) {
        viewModelScope.launch {
            repository.removeWaterLog(id)
            _toastMessage.value = "Entrée supprimée"
        }
    }

    fun updateDailyGoalGlasses(glasses: Int) {
        val current = userSettings.value
        val updated = current.copy(dailyGoalGlasses = glasses).sanitized()
        viewModelScope.launch {
            repository.updateSettings(updated)
            _toastMessage.value = "Objectif mis à jour : ${updated.dailyGoalGlasses} verres (${updated.totalGoalLiters} L)"
        }
    }

    fun updateSettings(newSettings: UserSettings) {
        val sanitized = newSettings.sanitized()
        viewModelScope.launch {
            repository.updateSettings(sanitized)
            _toastMessage.value = "Réglages enregistrés !"
        }
    }

    fun openReminderDialog() {
        _showReminderDialog.value = true
    }

    fun closeReminderDialog() {
        _showReminderDialog.value = false
    }

    fun confirmReminderDrink() {
        drinkWater(userSettings.value.glassSizeMl)
        _showReminderDialog.value = false
    }

    fun snoozeReminder() {
        _showReminderDialog.value = false
        ReminderScheduler.snooze(getApplication())
        _toastMessage.value = "Rappel décalé de 30 minutes ⏰"
    }

    fun finishOnboarding(settings: UserSettings) {
        viewModelScope.launch {
            repository.updateSettings(settings.sanitized().copy(onboardingCompleted = true))
            _activeTab.value = 0
        }
    }

    fun clearToast() {
        _toastMessage.value = null
    }
}
