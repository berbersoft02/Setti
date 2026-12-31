package com.example.notifications

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.AlarmActivity
import com.example.R
import com.example.data.AppDatabase
import com.example.data.HydrationAnalytics
import com.example.data.UserSettings
import java.util.Calendar

class WaterReminderWorker(appContext: Context, params: WorkerParameters) :
    CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val settings = AppDatabase.getDatabase(applicationContext)
            .waterDao()
            .getUserSettingsDirect() ?: return Result.success()

        if (!settings.reminderEnabled) return Result.success()

        // Check if we're in quiet hours
        if (isQuietHours(settings)) return Result.success()

        ReminderScheduler.ensureChannel(applicationContext)
        if (hasNotificationPermission()) {
            showReminderNotification(settings)
        }
        return Result.success()
    }

    private fun isQuietHours(settings: UserSettings): Boolean {
        val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return settings.isInQuietHours(currentHour)
    }

    private fun hasNotificationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            applicationContext,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun showReminderNotification(settings: UserSettings) {
        val context = applicationContext
        val cleanSettings = settings.sanitized()

        // Launch fullscreen alarm activity with personalized user details
        val alarmIntent = Intent(context, AlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(AlarmActivity.EXTRA_USER_NAME, cleanSettings.userName)
            putExtra(AlarmActivity.EXTRA_GLASS_SIZE_ML, cleanSettings.glassSizeMl)
        }

        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            0,
            alarmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val drinkPendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_DRINK,
            Intent(context, ReminderActionReceiver::class.java)
                .setAction(ReminderActionReceiver.ACTION_DRINK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozePendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_SNOOZE,
            Intent(context, ReminderActionReceiver::class.java)
                .setAction(ReminderActionReceiver.ACTION_SNOOZE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(HydrationAnalytics.formatReminderNotificationTitle(cleanSettings.userName))
            .setContentText("Prenez un verre de ${cleanSettings.glassSizeMl} ml pour atteindre votre objectif du jour.")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(false)
            .setOngoing(true)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setContentIntent(fullScreenPendingIntent)
            .addAction(0, "J'ai bu", drinkPendingIntent)
            .addAction(0, "Plus tard", snoozePendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)

        // Attempt direct launch when allowed; fullScreenIntent covers lockscreen/background cases.
        try {
            context.startActivity(alarmIntent)
        } catch (_: Exception) {
            // Background activity launch may be restricted on newer Android versions.
        }
    }

    companion object {
        const val NOTIFICATION_ID = 1001
        private const val REQUEST_DRINK = 1
        private const val REQUEST_SNOOZE = 2
    }
}
