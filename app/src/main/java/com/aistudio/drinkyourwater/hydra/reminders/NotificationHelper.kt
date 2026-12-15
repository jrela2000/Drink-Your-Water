package com.aistudio.drinkyourwater.hydra.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.aistudio.drinkyourwater.hydra.MainActivity
import com.aistudio.drinkyourwater.hydra.R
import com.aistudio.drinkyourwater.hydra.data.model.Reminder
import com.aistudio.drinkyourwater.hydra.data.model.UserProfile
import com.aistudio.drinkyourwater.hydra.ui.components.soundOptions

object NotificationHelper {
    const val EXTRA_REMINDER_ID = "extra_reminder_id"

    /** Pre-chime channel with the system default sound. Removed so it doesn't linger in Settings. */
    private const val LEGACY_CHANNEL_ID = "hydration_reminders"
    private const val CHANNEL_PREFIX = "hydration_reminders_"
    private const val DEFAULT_SOUND = "tone1"

    private val toneResources = mapOf(
        "tone1" to R.raw.tone1,
        "tone2" to R.raw.tone2,
        "tone3" to R.raw.tone3,
        "tone4" to R.raw.tone4
    )

    private fun soundKey(sound: String?): String = sound?.takeIf { it in toneResources } ?: DEFAULT_SOUND

    /**
     * Android 8+ fixes a channel's sound when the channel is created, so each chime gets its
     * own channel and the profile's chosen chime picks which channel a reminder posts to.
     */
    fun channelIdFor(sound: String?): String = CHANNEL_PREFIX + soundKey(sound)

    private fun soundUri(context: Context, sound: String?): Uri =
        Uri.parse("android.resource://${context.packageName}/${toneResources.getValue(soundKey(sound))}")

    /** Creates the channel for [sound] if needed and returns its id. */
    fun ensureChannel(context: Context, sound: String? = DEFAULT_SOUND): String {
        val channelId = channelIdFor(sound)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return channelId
        val manager = context.getSystemService(NotificationManager::class.java) ?: return channelId
        if (manager.getNotificationChannel(LEGACY_CHANNEL_ID) != null) {
            manager.deleteNotificationChannel(LEGACY_CHANNEL_ID)
        }
        if (manager.getNotificationChannel(channelId) == null) {
            val title = soundOptions.firstOrNull { it.id == soundKey(sound) }?.title ?: "Chime"
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val channel = NotificationChannel(
                channelId,
                "Hydration Reminders ($title)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Reminders to complete your hydration and habit check-ins"
                enableVibration(true)
                setSound(soundUri(context, sound), audioAttributes)
            }
            manager.createNotificationChannel(channel)
        }
        return channelId
    }

    /** Plays [sound] once, for previewing chimes in Settings. */
    fun previewSound(context: Context, sound: String) {
        MediaPlayer.create(context, toneResources.getValue(soundKey(sound)))?.apply {
            setOnCompletionListener { it.release() }
            start()
        }
    }

    /**
     * Posts (or replaces) the reminder's notification. [escalationLevel] > 0 marks a re-alert
     * for a check-in that is still waiting; it uses the same notification id, so it replaces
     * the earlier one and sounds again.
     *
     * [confirmLabel] adds a confirm button ("Drank 8 oz ✓" / "Done ✓"); null leaves it off
     * (Strict Mode, where the full check-in screen is the only way to confirm). [firingAt] is
     * when this check-in started, so a stale button can't confirm a later firing.
     */
    fun showReminderNotification(
        context: Context,
        reminder: Reminder,
        profile: UserProfile?,
        escalationLevel: Int = 0,
        confirmLabel: String? = null,
        firingAt: Long = System.currentTimeMillis()
    ) {
        val channelId = ensureChannel(context, profile?.notificationSound)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val contentIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_REMINDER_ID, reminder.id)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            reminder.id.toInt(),
            contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val body = when {
            escalationLevel > 0 ->
                "Still waiting on this check-in (reminder ${escalationLevel + 1} of " +
                    "${ReminderScheduler.MAX_ESCALATIONS + 1}). Confirm or snooze."
            profile?.motivationalStyle == "affirmations" -> "You show up for yourself. Every single time."
            profile?.motivationalStyle == "scripture" ->
                "\"Let anyone who is thirsty come to me and drink.\" - John 7:37"
            else -> "Tap to confirm and unlock your screen."
        }
        val title = if (escalationLevel > 0) "Still waiting: ${reminder.text}" else reminder.text

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setSound(soundUri(context, profile?.notificationSound)) // pre-Android 8; channels own it after
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
        if (confirmLabel != null) {
            builder.addAction(0, confirmLabel, actionIntent(context, NotificationActionReceiver.ACTION_CONFIRM, reminder.id, firingAt))
        }
        if (reminder.snoozeCount < NotificationActionReceiver.MAX_SNOOZES) {
            builder.addAction(0, "Snooze 10 min", actionIntent(context, NotificationActionReceiver.ACTION_SNOOZE, reminder.id, firingAt))
        }

        NotificationManagerCompat.from(context).notify(reminder.id.toInt(), builder.build())
    }

    private fun actionIntent(context: Context, action: String, reminderId: Long, firingAt: Long): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_REMINDER_ID, reminderId)
            putExtra(ReminderScheduler.EXTRA_FIRING_AT, firingAt)
        }
        // Distinct request codes per reminder and action, so extras aren't shared between them.
        val requestCode = reminderId.toInt() * 4 + if (action == NotificationActionReceiver.ACTION_CONFIRM) 1 else 2
        return PendingIntent.getBroadcast(
            context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Removes the reminder's notification once its check-in is handled. */
    fun dismissReminderNotification(context: Context, reminderId: Long) {
        NotificationManagerCompat.from(context).cancel(reminderId.toInt())
    }
}
