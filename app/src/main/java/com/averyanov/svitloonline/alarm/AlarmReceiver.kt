package com.averyanov.svitloonline.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.averyanov.svitloonline.SvitloApplication
import com.averyanov.svitloonline.data.ScheduleCalculator
import com.averyanov.svitloonline.notifications.SvitloNotificationManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val isPowerOn = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_POWER_ON, false)
        val eventTime = intent.getStringExtra(AlarmScheduler.EXTRA_EVENT_TIME).orEmpty()

        CoroutineScope(Dispatchers.Default).launch {
            try {
                val app = context.applicationContext as SvitloApplication
                val settings = app.settingsRepository.getSettings()
                app.audioManager.handleScheduledAlert(isPowerOn, settings)

                val lead = settings.leadMinutes
                val leadText = "$lead ${ScheduleCalculator.pluralize(lead, "хвилину", "хвилини", "хвилин")}"
                val title = if (isPowerOn) "Увімкнення о $eventTime" else "Вимкнення о $eventTime"
                val body = if (isPowerOn && settings.speakBatteryBeforeOn) {
                    val battery = app.audioManager.getBatteryPercent()
                    "Увага, підключення через $leadText. Заряд телефону $battery%."
                } else {
                    val action = if (isPowerOn) "увімкнення" else "вимкнення"
                    "Увага, $action світла через $leadText."
                }
                SvitloNotificationManager(context).showAlertNotification(title, body, 1005)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
