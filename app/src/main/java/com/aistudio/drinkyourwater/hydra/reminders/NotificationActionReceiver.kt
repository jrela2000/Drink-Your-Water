package com.aistudio.drinkyourwater.hydra.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.aistudio.drinkyourwater.hydra.data.db.AppDatabase
import com.aistudio.drinkyourwater.hydra.data.repository.WaterRepository
import com.aistudio.drinkyourwater.hydra.water.CheckIns
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * The reminder notification's buttons: Drank/Done (confirm without opening the app) and
 * Snooze. Android bridges phone notifications to a paired Wear OS watch with their buttons,
 * so this is also how people check in from their wrist.
 */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getLongExtra(NotificationHelper.EXTRA_REMINDER_ID, -1L)
        if (reminderId <= 0) return
        val firingAt = intent.getLongExtra(ReminderScheduler.EXTRA_FIRING_AT, 0L)
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repository = WaterRepository(AppDatabase.getDatabase(appContext))
                when (intent.action) {
                    ACTION_CONFIRM -> CheckIns.confirm(appContext, repository, reminderId, firingAt = firingAt)
                    ACTION_SNOOZE -> {
                        val reminder = repository.getReminderById(reminderId) ?: return@launch
                        if (reminder.snoozeCount < MAX_SNOOZES) {
                            repository.incrementSnoozeCount(reminderId)?.let {
                                ReminderScheduler.scheduleSnooze(appContext, it)
                            }
                        }
                        NotificationHelper.dismissReminderNotification(appContext, reminderId)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_CONFIRM = "com.aistudio.drinkyourwater.hydra.action.CONFIRM"
        const val ACTION_SNOOZE = "com.aistudio.drinkyourwater.hydra.action.SNOOZE"
        /** Same two-snooze cap as the check-in screen. */
        const val MAX_SNOOZES = 2
    }
}
