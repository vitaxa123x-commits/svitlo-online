package com.averyanov.svitloonline.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.averyanov.svitloonline.MainActivity
import com.averyanov.svitloonline.R
import com.averyanov.svitloonline.data.ScheduleCalculator
import com.averyanov.svitloonline.data.model.PowerState
import com.averyanov.svitloonline.data.model.ScheduleSummary

class SvitloNotificationManager(private val context: Context) {

    fun ensureChannels() {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val alertsChannel = NotificationChannel(
            CHANNEL_ALERTS,
            "Попередження про світло",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Сповіщення перед увімкненням/вимкненням та при зсуві графіка"
        }
        val errorsChannel = NotificationChannel(
            CHANNEL_SYNC_ERRORS,
            "Помилки оновлення графіка",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Повідомлення про збій під час 30-хвилинної звірки"
        }
        val liveChannel = NotificationChannel(
            CHANNEL_LIVE_STATUS,
            "Постійний статус світла",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Показує поточний стан та час до наступної зміни у шторці"
            setShowBadge(false)
        }
        nm.createNotificationChannels(listOf(alertsChannel, errorsChannel, liveChannel))
    }

    fun showAlertNotification(title: String, body: String, notificationId: Int = 1001) {
        if (!hasNotificationPermission()) return
        ensureChannels()
        val intent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(intent)
            .build()
        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }

    fun showSyncErrorNotification(errorText: String) {
        if (!hasNotificationPermission()) return
        ensureChannels()
        val intent = PendingIntent.getActivity(
            context,
            1,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_SYNC_ERRORS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Помилка оновлення графіка")
            .setContentText("Показано останній збережений графік. $errorText")
            .setStyle(NotificationCompat.BigTextStyle().bigText("Показано останній збережений графік. $errorText"))
            .setAutoCancel(true)
            .setContentIntent(intent)
            .build()
        NotificationManagerCompat.from(context).notify(1002, notification)
    }

    fun updateLiveStatusNotification(summary: ScheduleSummary?, queue: String, enabled: Boolean) {
        val nm = NotificationManagerCompat.from(context)
        if (!enabled || summary == null || !hasNotificationPermission()) {
            nm.cancel(LIVE_NOTIFICATION_ID)
            return
        }
        ensureChannels()

        val title = if (summary.emergencyMode.active) {
            "Черга $queue • ${summary.emergencyMode.type} (Аварійне відключення)"
        } else {
            val stateText = when (summary.currentState) {
                PowerState.ON -> "Світло є"
                PowerState.OFF -> "Світла немає"
                PowerState.POSSIBLE -> "Можливе відключення"
            }
            val nextPart = when (summary.currentState) {
                PowerState.ON -> summary.nextPowerOffLabel?.let {
                    val rem = summary.minutesToNextOff?.let { m -> " (${ScheduleCalculator.formatRemainingUkrainian(m)})" }.orEmpty()
                    " • Вимкнення о $it$rem"
                } ?: " • Відключень не очікується"
                else -> summary.nextPowerOnLabel?.let {
                    val rem = summary.minutesToNextOn?.let { m -> " (${ScheduleCalculator.formatRemainingUkrainian(m)})" }.orEmpty()
                    " • Увімкнення о $it$rem"
                } ?: ""
            }
            "$stateText$nextPart"
        }

        val intent = PendingIntent.getActivity(
            context,
            2,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_LIVE_STATUS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText("Черга $queue • Світло-Онлайн")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(intent)
            .build()

        nm.notify(LIVE_NOTIFICATION_ID, notification)
    }

    private fun hasNotificationPermission(): Boolean {
        return ActivityCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    companion object {
        const val CHANNEL_ALERTS = "svitlo_alerts"
        const val CHANNEL_SYNC_ERRORS = "svitlo_sync_errors"
        const val CHANNEL_LIVE_STATUS = "svitlo_live_status"
        const val LIVE_NOTIFICATION_ID = 2001
    }
}
