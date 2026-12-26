package com.aistudio.drinkyourwater.hydra.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.app.Activity
import com.aistudio.drinkyourwater.hydra.HydraApplication
import com.aistudio.drinkyourwater.hydra.billing.BillingManager
import com.aistudio.drinkyourwater.hydra.billing.BillingState
import com.aistudio.drinkyourwater.hydra.billing.DisabledBillingManager
import com.aistudio.drinkyourwater.hydra.billing.FrameworkAccess
import com.aistudio.drinkyourwater.hydra.billing.Grandfathering
import com.aistudio.drinkyourwater.hydra.billing.Plan
import com.aistudio.drinkyourwater.hydra.billing.PurchaseResult
import com.aistudio.drinkyourwater.hydra.data.db.AppDatabase
import com.aistudio.drinkyourwater.hydra.data.model.CompletionLog
import com.aistudio.drinkyourwater.hydra.data.model.Framework
import com.aistudio.drinkyourwater.hydra.data.model.Reminder
import com.aistudio.drinkyourwater.hydra.data.model.UserProfile
import com.aistudio.drinkyourwater.hydra.data.repository.WaterRepository
import com.aistudio.drinkyourwater.hydra.reminders.NotificationHelper
import com.aistudio.drinkyourwater.hydra.reminders.ReminderScheduler
import com.aistudio.drinkyourwater.hydra.settings.HomeTourPreference
import com.aistudio.drinkyourwater.hydra.settings.StrictModePreference
import com.aistudio.drinkyourwater.hydra.health.WaterHealthConnect
import com.aistudio.drinkyourwater.hydra.water.CheckIns
import com.aistudio.drinkyourwater.hydra.water.VolumeUnit
import com.aistudio.drinkyourwater.hydra.water.glassMl
import com.aistudio.drinkyourwater.hydra.water.goalMl
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class WaterUiState(
    val userProfile: UserProfile = UserProfile(),
    val reminders: List<Reminder> = emptyList(),
    val frameworks: List<Framework> = emptyList(),
    val completionLogs: List<CompletionLog> = emptyList(),
    val isLoading: Boolean = false
)

class WaterViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: WaterRepository

    private val billing: BillingManager =
        (application as? HydraApplication)?.billing ?: DisabledBillingManager

    /** Subscription status and prices; [BillingState.isAvailable] is false when billing is off. */
    val billingState: StateFlow<BillingState> = billing.state

    private val _grandfathered = MutableStateFlow(Grandfathering.ids(application))

    /** Custom frameworks made before paid plans: free, and not counted toward a plan. */
    val grandfathered: StateFlow<Set<Long>> = _grandfathered

    init {
        viewModelScope.launch { if (billing.state.value.isAvailable) billing.refresh() }
    }

    init {
        val db = AppDatabase.getDatabase(application)
        repository = WaterRepository(db)
        viewModelScope.launch {
            repository.ensureInitialDataSeeded()
            _grandfathered.value = Grandfathering.recordOnce(application, repository.getAllFrameworksOnce())
            // Re-sync alarms with the active reminder set on every app open, since alarms
            // set with AlarmManager don't persist across reboots and edits made while the
            // app was closed (or before exact-alarm permission was granted) need to be honored.
            val active = repository.getAllRemindersOnce().filter { it.isActive }
            ReminderScheduler.rescheduleAll(application, active)
        }
    }

    val uiState: StateFlow<WaterUiState> = combine(
        repository.userProfile,
        repository.reminders,
        repository.frameworks,
        repository.completionLogs
    ) { profile, reminders, frameworks, logs ->
        WaterUiState(
            userProfile = profile ?: UserProfile(),
            reminders = reminders,
            frameworks = frameworks,
            completionLogs = logs,
            isLoading = false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = WaterUiState(isLoading = true)
    )

    fun toggleReminder(reminderId: Long, isActive: Boolean) {
        viewModelScope.launch {
            repository.updateReminderStatus(reminderId, isActive)
            if (isActive) {
                val reminder = repository.getReminderById(reminderId)
                if (reminder != null) ReminderScheduler.scheduleReminder(getApplication(), reminder)
            } else {
                ReminderScheduler.cancelReminder(getApplication(), reminderId)
            }
        }
    }

    /**
     * Persists a new or edited reminder (unlike [toggleReminder], which only flips
     * isActive) and re-schedules its alarm to match the saved text/time/frequency.
     */
    fun saveReminder(reminder: Reminder) {
        viewModelScope.launch {
            val savedId = repository.insertOrUpdateReminder(reminder)
            val saved = reminder.copy(id = savedId)
            if (saved.isActive) {
                ReminderScheduler.scheduleReminder(getApplication(), saved)
            } else {
                ReminderScheduler.cancelReminder(getApplication(), saved.id)
            }
        }
    }

    /**
     * Persists the snooze and re-fires this reminder in ~10 minutes. Snoozing also stops the
     * current re-alerts; the snoozed prompt starts its own escalation if it's ignored too.
     */
    fun snoozeReminder(reminderId: Long) {
        viewModelScope.launch {
            val updated = repository.incrementSnoozeCount(reminderId)
            if (updated != null) {
                ReminderScheduler.scheduleSnooze(getApplication(), updated)
                NotificationHelper.dismissReminderNotification(getApplication(), reminderId)
            }
        }
    }

    /**
     * Logs the check-in and stops any pending snooze or re-alert for it. Water reminders record
     * [amountMl] (or the glass size when null) and save it to Health Connect if that's on.
     */
    fun logCompletion(reminderId: Long, amountMl: Int? = null) {
        viewModelScope.launch {
            CheckIns.confirm(getApplication(), repository, reminderId, amountMl)
        }
    }

    /** Whether a reminder asks how much water was drunk (custom habits don't). */
    fun isWaterReminder(reminder: Reminder): Boolean {
        val frameworkId = reminder.frameworkId ?: return true
        return uiState.value.frameworks.firstOrNull { it.id == frameworkId }?.isWater ?: true
    }

    // Water settings

    /** Switching units moves the glass size and goal to the nearest tidy value in the new unit. */
    fun setVolumeUnit(unit: VolumeUnit) {
        viewModelScope.launch {
            val current = repository.getProfileOnce()
            repository.updateProfile(
                current.copy(
                    volumeUnit = unit.id,
                    glassSizeMl = unit.nearest(current.glassMl, unit.glassChoicesMl),
                    dailyGoalMl = unit.nearest(current.goalMl, unit.goalChoicesMl)
                )
            )
        }
    }

    fun setGlassSize(ml: Int) {
        viewModelScope.launch { repository.updateProfile(repository.getProfileOnce().copy(glassSizeMl = ml.coerceAtLeast(1))) }
    }

    fun setDailyGoal(ml: Int) {
        viewModelScope.launch { repository.updateProfile(repository.getProfileOnce().copy(dailyGoalMl = ml.coerceAtLeast(1))) }
    }

    val isHealthConnectAvailable: Boolean get() = WaterHealthConnect.isAvailable(getApplication())

    /**
     * Turns Health Connect saving on only when the write permission is granted (the screen
     * asks for it first). Returns whether it ended up on.
     */
    fun setSaveToHealth(on: Boolean, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val enabled = on && WaterHealthConnect.hasPermission(getApplication())
            repository.updateProfile(repository.getProfileOnce().copy(saveToHealth = enabled))
            onResult(enabled)
        }
    }

    fun createFrameworkWithReminders(
        name: String,
        reminders: List<Pair<String, String>>,
        theme: String,
        motivationalContent: String,
        customMessage: String,
        onBlocked: () -> Unit = {},
        onComplete: (Long) -> Unit
    ) {
        viewModelScope.launch {
            // Custom habits need a subscription with room left; the UI routes to the paywall
            // first, this keeps the rule in one place if something else reaches the builder.
            val active = FrameworkAccess.counted(uiState.value.frameworks, _grandfathered.value)
            if (!FrameworkAccess.canCreate(billing.state.value.tier, active)) {
                onBlocked()
                return@launch
            }
            val id = repository.createFrameworkWithReminders(
                frameworkName = name,
                remindersList = reminders,
                overlayTheme = theme,
                motivationalContent = motivationalContent,
                customMessage = customMessage
            )
            repository.getRemindersForFrameworkOnce(id)
                .filter { it.isActive }
                .forEach { ReminderScheduler.scheduleReminder(getApplication(), it) }
            onComplete(id)
        }
    }

    fun purchase(activity: Activity, plan: Plan, onResult: (PurchaseResult) -> Unit) {
        viewModelScope.launch { onResult(billing.purchase(activity, plan)) }
    }

    fun restorePurchases(onResult: (PurchaseResult) -> Unit) {
        viewModelScope.launch { onResult(billing.restore()) }
    }

    fun refreshBilling() {
        viewModelScope.launch { billing.refresh() }
    }

    fun updateNotificationSound(sound: String) {
        viewModelScope.launch {
            val current = uiState.value.userProfile
            repository.updateProfile(current.copy(notificationSound = sound))
        }
    }

    fun updateOverlayTheme(theme: String) {
        viewModelScope.launch {
            val current = uiState.value.userProfile
            repository.updateProfile(current.copy(overlayTheme = theme))
        }
    }

    fun updateMotivationalStyle(style: String) {
        viewModelScope.launch {
            val current = uiState.value.userProfile
            repository.updateProfile(current.copy(motivationalStyle = style))
        }
    }

    fun updateVacationMode(endDays: Int?) {
        viewModelScope.launch {
            val current = uiState.value.userProfile
            val endTime = if (endDays != null && endDays > 0) {
                System.currentTimeMillis() + (endDays * 24 * 60 * 60 * 1000L)
            } else null
            repository.updateProfile(current.copy(vacationModeEnd = endTime))
        }
    }

    private val _strictMode = MutableStateFlow(StrictModePreference.isEnabled(application))

    /** Whether check-ins pin the screen. See [StrictModePreference]. */
    val strictMode: StateFlow<Boolean> = _strictMode

    fun setStrictMode(enabled: Boolean) {
        StrictModePreference.setEnabled(getApplication(), enabled)
        _strictMode.value = enabled
    }

    private val _homeTourSeen = MutableStateFlow(HomeTourPreference.isSeen(application))

    /** False until the first-run Home tour has been finished or skipped. */
    val homeTourSeen: StateFlow<Boolean> = _homeTourSeen

    fun setHomeTourSeen(seen: Boolean) {
        HomeTourPreference.setSeen(getApplication(), seen)
        _homeTourSeen.value = seen
    }

    fun completeOnboarding(style: String) {
        viewModelScope.launch {
            repository.completeOnboarding(style)
        }
    }

    fun wipeAllData() {
        setStrictMode(false)
        setHomeTourSeen(false)
        Grandfathering.clear(getApplication())
        _grandfathered.value = emptySet()
        viewModelScope.launch {
            uiState.value.reminders.forEach { ReminderScheduler.cancelReminder(getApplication(), it.id) }
            repository.wipeAllUserDataAndReset()
            repository.getAllRemindersOnce()
                .filter { it.isActive }
                .forEach { ReminderScheduler.scheduleReminder(getApplication(), it) }
        }
    }
}
