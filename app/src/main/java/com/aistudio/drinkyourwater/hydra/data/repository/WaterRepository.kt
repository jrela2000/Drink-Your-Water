package com.aistudio.drinkyourwater.hydra.data.repository

import com.aistudio.drinkyourwater.hydra.data.db.AppDatabase
import com.aistudio.drinkyourwater.hydra.data.model.CompletionLog
import com.aistudio.drinkyourwater.hydra.data.model.Framework
import com.aistudio.drinkyourwater.hydra.data.model.Reminder
import com.aistudio.drinkyourwater.hydra.data.model.UserProfile
import kotlinx.coroutines.flow.Flow

class WaterRepository(private val db: AppDatabase) {

    val reminders: Flow<List<Reminder>> = db.reminderDao().getAllReminders()
    val frameworks: Flow<List<Framework>> = db.frameworkDao().getAllFrameworks()
    val completionLogs: Flow<List<CompletionLog>> = db.completionLogDao().getAllLogs()
    val userProfile: Flow<UserProfile?> = db.userProfileDao().getUserProfile()

    suspend fun ensureInitialDataSeeded() {
        var profile = db.userProfileDao().getUserProfileDirect()
        if (profile == null) {
            profile = UserProfile(
                id = 1,
                onboardingComplete = false,
                motivationalStyle = "waterFacts",
                overlayTheme = "midnight-water",
                notificationSound = "tone1",
                isPremium = false
            )
            db.userProfileDao().insertOrUpdateProfile(profile)
        }

        // Seed default free Water Framework if none exists
        val currentFrameworks = db.frameworkDao().getAllFrameworks()
        // Check direct insert if table is empty
        val waterFramework = Framework(
            id = 1,
            name = "Water Hydration",
            overlayTheme = "midnight-water",
            motivationalContent = "waterFacts",
            customMessage = "Drink a glass of cold fresh water now!",
            status = "active",
            isWater = true
        )
        db.frameworkDao().insertFramework(waterFramework)

        // Seed initial 6 water reminders if reminders table is empty
        val existingReminder = db.reminderDao().getReminderById(1)
        if (existingReminder == null) {
            val defaultReminders = listOf(
                Reminder(
                    id = 1,
                    text = "Morning Hydration (First Glass)",
                    frequency = "daily",
                    startTime = "08:00",
                    endTime = "22:00",
                    isActive = true,
                    frameworkId = 1,
                    scheduledTime = "08:00 AM"
                ),
                Reminder(
                    id = 2,
                    text = "Post-Breakfast Water Refresh",
                    frequency = "daily",
                    startTime = "08:00",
                    endTime = "22:00",
                    isActive = true,
                    frameworkId = 1,
                    scheduledTime = "10:30 AM"
                ),
                Reminder(
                    id = 3,
                    text = "Mid-Day Hydration Boost",
                    frequency = "daily",
                    startTime = "08:00",
                    endTime = "22:00",
                    isActive = true,
                    frameworkId = 1,
                    scheduledTime = "01:00 PM"
                ),
                Reminder(
                    id = 4,
                    text = "Afternoon Energy Hydration",
                    frequency = "daily",
                    startTime = "08:00",
                    endTime = "22:00",
                    isActive = true,
                    frameworkId = 1,
                    scheduledTime = "03:30 PM"
                ),
                Reminder(
                    id = 5,
                    text = "Pre-Dinner Glass of Water",
                    frequency = "daily",
                    startTime = "08:00",
                    endTime = "22:00",
                    isActive = true,
                    frameworkId = 1,
                    scheduledTime = "06:30 PM"
                ),
                Reminder(
                    id = 6,
                    text = "Evening Wind-Down Hydration",
                    frequency = "daily",
                    startTime = "08:00",
                    endTime = "22:00",
                    isActive = true,
                    frameworkId = 1,
                    scheduledTime = "09:00 PM"
                )
            )
            db.reminderDao().insertReminders(defaultReminders)
        }
    }

    suspend fun getReminderById(id: Long): Reminder? {
        return db.reminderDao().getReminderById(id)
    }

    suspend fun getAllFrameworksOnce(): List<Framework> = db.frameworkDao().getAllFrameworksDirect()

    suspend fun getAllRemindersOnce(): List<Reminder> {
        return db.reminderDao().getAllRemindersDirect()
    }

    suspend fun getRemindersForFrameworkOnce(frameworkId: Long): List<Reminder> {
        return db.reminderDao().getRemindersForFrameworkDirect(frameworkId)
    }

    suspend fun insertOrUpdateReminder(reminder: Reminder): Long {
        return db.reminderDao().insertReminder(reminder)
    }

    suspend fun updateReminderStatus(reminderId: Long, isActive: Boolean) {
        val reminder = db.reminderDao().getReminderById(reminderId)
        if (reminder != null) {
            db.reminderDao().updateReminder(reminder.copy(isActive = isActive))
        }
    }

    /**
     * Called when a reminder's regular (non-snooze) alarm fires: that's a new firing, so it
     * gets a fresh 2-snooze allowance. Without this, a reminder snoozed twice and then
     * ignored would show "No snoozes left" on every later firing.
     */
    suspend fun startNewFiring(reminderId: Long): Reminder? {
        val reminder = db.reminderDao().getReminderById(reminderId) ?: return null
        if (reminder.snoozeCount == 0) return reminder
        val reset = reminder.copy(snoozeCount = 0)
        db.reminderDao().updateReminder(reset)
        return reset
    }

    /** True when the reminder was confirmed at or after [since] (stops escalation). */
    suspend fun isCompletedSince(reminderId: Long, since: Long): Boolean =
        db.completionLogDao().countCompletionsSince(reminderId, since) > 0

    /** Persists a snooze so the UI's 2-snooze cap is real, and returns the updated reminder. */
    suspend fun incrementSnoozeCount(reminderId: Long): Reminder? {
        val reminder = db.reminderDao().getReminderById(reminderId) ?: return null
        val updated = reminder.copy(snoozeCount = reminder.snoozeCount + 1)
        db.reminderDao().updateReminder(updated)
        return updated
    }

    /**
     * Custom frameworks activate immediately and for free in this build — there is no
     * real payment integration, so nothing here should claim (or actually grant) a paid tier.
     */
    suspend fun createFrameworkWithReminders(
        frameworkName: String,
        remindersList: List<Pair<String, String>>, // time, text
        overlayTheme: String,
        motivationalContent: String,
        customMessage: String
    ): Long {
        val framework = Framework(
            name = frameworkName,
            overlayTheme = overlayTheme,
            motivationalContent = motivationalContent,
            customMessage = customMessage,
            status = "active",
            isWater = false
        )
        val frameworkId = db.frameworkDao().insertFramework(framework)

        val remindersToInsert = remindersList.map { (time, text) ->
            Reminder(
                text = text,
                scheduledTime = time,
                frameworkId = frameworkId,
                isActive = true
            )
        }
        db.reminderDao().insertReminders(remindersToInsert)

        return frameworkId
    }

    /** Returns the new log's id. */
    suspend fun logCompletionAndUnlock(
        reminderId: Long,
        reminderText: String,
        snoozeCount: Int,
        amountMl: Int? = null
    ): Long {
        val log = CompletionLog(
            reminderId = reminderId,
            reminderText = reminderText,
            wasScheduledAt = System.currentTimeMillis(),
            completedAt = System.currentTimeMillis(),
            snoozeCount = snoozeCount,
            amountMl = amountMl
        )
        // Streaks and totals are computed from the completion log (see HabitStats), so
        // there's no counter to bump here.
        val logId = db.completionLogDao().insertLog(log)

        // Confirming resets the snooze count, so the next time this reminder fires it
        // again has its full 2-snooze allowance rather than staying maxed out forever.
        val reminder = db.reminderDao().getReminderById(reminderId)
        if (reminder != null) {
            db.reminderDao().updateReminder(reminder.copy(snoozeCount = 0))
        }
        return logId
    }

    suspend fun getProfileOnce(): UserProfile = db.userProfileDao().getUserProfileDirect() ?: UserProfile()

    /**
     * Water reminders ask how much was drunk; custom habits (vitamins, prayer...) don't.
     * Reminders added by hand on Home have no framework and are water reminders.
     */
    suspend fun isWater(reminder: Reminder): Boolean {
        val frameworkId = reminder.frameworkId ?: return true
        return db.frameworkDao().getFrameworkById(frameworkId)?.isWater ?: true
    }

    suspend fun updateProfile(profile: UserProfile) {
        db.userProfileDao().insertOrUpdateProfile(profile)
    }

    suspend fun completeOnboarding(motivationalStyle: String) {
        val current = db.userProfileDao().getUserProfileDirect() ?: UserProfile()
        db.userProfileDao().insertOrUpdateProfile(
            current.copy(
                onboardingComplete = true,
                motivationalStyle = motivationalStyle
            )
        )
    }

    suspend fun wipeAllUserDataAndReset() {
        db.reminderDao().deleteAll()
        db.frameworkDao().deleteAll()
        db.completionLogDao().deleteAll()
        db.userProfileDao().deleteAll()
        ensureInitialDataSeeded()
    }
}
