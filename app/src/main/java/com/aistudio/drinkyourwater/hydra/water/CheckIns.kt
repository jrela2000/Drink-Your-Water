package com.aistudio.drinkyourwater.hydra.water

import android.content.Context
import com.aistudio.drinkyourwater.hydra.data.repository.WaterRepository
import com.aistudio.drinkyourwater.hydra.health.WaterHealthConnect
import com.aistudio.drinkyourwater.hydra.reminders.NotificationHelper
import com.aistudio.drinkyourwater.hydra.reminders.ReminderScheduler

/**
 * Confirming a check-in, shared by the check-in screen and the notification's Drank/Done
 * button (which also appears on a paired Wear OS watch).
 */
object CheckIns {
    /**
     * Logs the check-in, stops its snooze and re-alerts, and saves water to Health Connect when
     * that's turned on. Water reminders record [amountMl], or the glass size when null; habit
     * reminders record no amount. Returns false if this firing was already confirmed at or
     * after [firingAt] (e.g. a stale notification button tapped on the watch).
     */
    suspend fun confirm(
        context: Context,
        repository: WaterRepository,
        reminderId: Long,
        amountMl: Int? = null,
        firingAt: Long? = null
    ): Boolean {
        if (firingAt != null && repository.isCompletedSince(reminderId, firingAt)) return false
        val reminder = repository.getReminderById(reminderId) ?: return false
        val profile = repository.getProfileOnce()
        val amount = if (repository.isWater(reminder)) amountMl ?: profile.glassMl else null
        val logId = repository.logCompletionAndUnlock(reminder.id, reminder.text, reminder.snoozeCount, amount)
        ReminderScheduler.clearPendingCheckIn(context, reminder.id)
        NotificationHelper.dismissReminderNotification(context, reminder.id)
        if (amount != null && profile.saveToHealth) {
            WaterHealthConnect.saveWater(context, amount, System.currentTimeMillis(), logId)
        }
        return true
    }
}
