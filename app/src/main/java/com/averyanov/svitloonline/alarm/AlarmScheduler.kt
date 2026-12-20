package com.averyanov.svitloonline.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.averyanov.svitloonline.data.ScheduleCalculator
import com.averyanov.svitloonline.data.model.PowerState
import com.averyanov.svitloonline.data.model.SchedulePayload
import com.averyanov.svitloonline.data.model.UserSettings
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

object AlarmScheduler {

    private const val MAX_ALARMS = 24

    fun rescheduleAll(
        context: Context,
        payload: SchedulePayload?,
        settings: UserSettings
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        cancelAll(context, alarmManager)

        if (payload == null) return
        val summary = ScheduleCalculator.calculateSummary(payload, settings.queue)
        val now = LocalDateTime.now()
        val today = LocalDate.now()
        val lead = settings.leadMinutes.coerceAtLeast(1)

        var reqCode = 100
        for (interval in summary.upcomingIntervals) {
            if (interval.isCurrent) continue
            if (reqCode >= 100 + MAX_ALARMS) break

            val isPowerOn = interval.state == PowerState.ON
            val isPowerOff = interval.state == PowerState.OFF
            if (isPowerOn && !settings.notifyOnPowerOn) continue
            if (isPowerOff && !settings.notifyOnPowerOff) continue
            if (!isPowerOn && !isPowerOff) continue

            val eventTime = if (interval.startMinutes >= 1440) {
                today.plusDays(1).atStartOfDay()
            } else {
                LocalDateTime.of(
                    today,
                    LocalTime.of(interval.startMinutes / 60, interval.startMinutes % 60)
                )
            }
            val triggerTime = eventTime.minusMinutes(lead.toLong())
            if (triggerTime.isAfter(now)) {
                val triggerMillis = triggerTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                val intent = Intent(context, AlarmReceiver::class.java).apply {
                    putExtra(EXTRA_IS_POWER_ON, isPowerOn)
                    putExtra(EXTRA_EVENT_TIME, interval.startLabel)
                }
                val pi = PendingIntent.getBroadcast(
                    context,
                    reqCode++,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                if (alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerMillis,
                        pi
                    )
                } else {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerMillis,
                        pi
                    )
                }
            }
        }
    }

    private fun cancelAll(context: Context, alarmManager: AlarmManager) {
        for (code in 100 until 100 + MAX_ALARMS) {
            val intent = Intent(context, AlarmReceiver::class.java)
            val pi = PendingIntent.getBroadcast(
                context,
                code,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                alarmManager.cancel(pi)
                pi.cancel()
            }
        }
    }

    const val EXTRA_IS_POWER_ON = "extra_is_power_on"
    const val EXTRA_EVENT_TIME = "extra_event_time"
}
