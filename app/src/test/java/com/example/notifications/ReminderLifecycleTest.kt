package com.example.notifications

import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import com.example.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReminderLifecycleTest {

    @Test
    fun ensureChannelAndCancelNotification_managesReminderNotificationLifecycle() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        ReminderScheduler.ensureChannel(context)
        val channel = manager.getNotificationChannel(ReminderScheduler.CHANNEL_ID)
        assertNotNull(channel)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.importance)

        val reminderNotification = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Rappel")
            .build()
        val unrelatedNotification = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Autre")
            .build()

        manager.notify(WaterReminderWorker.NOTIFICATION_ID, reminderNotification)
        manager.notify(9999, unrelatedNotification)
        assertEquals(2, shadowOf(manager).allNotifications.size)

        ReminderScheduler.cancelNotification(context)

        val remaining = shadowOf(manager).allNotifications
        assertEquals(1, remaining.size)
        assertTrue(shadowOf(manager).getNotification(WaterReminderWorker.NOTIFICATION_ID) == null)
        assertNotNull(shadowOf(manager).getNotification(9999))
    }
}
