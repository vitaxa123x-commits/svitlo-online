package com.averyanov.svitloonline.worker

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.averyanov.svitloonline.SvitloApplication
import com.averyanov.svitloonline.alarm.AlarmScheduler
import com.averyanov.svitloonline.data.ScheduleCalculator
import com.averyanov.svitloonline.data.network.GeminiFallbackDataSource
import com.averyanov.svitloonline.data.network.ScheduleRemoteDataSource
import com.averyanov.svitloonline.notifications.SvitloNotificationManager
import com.averyanov.svitloonline.shortcuts.ShortcutHelper
import com.averyanov.svitloonline.widget.SvitloWidget
import java.util.concurrent.TimeUnit

class ScheduleSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as SvitloApplication
        val repo = app.settingsRepository
        val settings = repo.getSettings()
        val oldCached = repo.getCachedState()
        val notifManager = SvitloNotificationManager(applicationContext)

        val remoteResult = ScheduleRemoteDataSource().fetchSchedule()
        var finalPayload = remoteResult.getOrNull()
        var errorMessage = remoteResult.exceptionOrNull()?.message

        // Резервне отримання через безкоштовний Gemini API, якщо GitHub/сайт недоступний
        if (finalPayload == null) {
            val apiKey = app.secureKeyStorage.getGeminiApiKey()
            if (!apiKey.isNullOrBlank()) {
                val geminiRes = GeminiFallbackDataSource().fetchForAddress(
                    apiKey = apiKey,
                    city = settings.city,
                    street = settings.street,
                    house = settings.house,
                    fallbackQueue = settings.queue
                )
                if (geminiRes.isSuccess) {
                    finalPayload = geminiRes.getOrNull()?.second
                    errorMessage = null
                } else {
                    errorMessage = geminiRes.exceptionOrNull()?.message ?: errorMessage
                }
            }
        }

        if (finalPayload == null) {
            val msg = errorMessage ?: "Невідома помилка з'єднання"
            repo.saveScheduleFailure(msg)
            notifManager.showSyncErrorNotification(msg)
        } else {
            val shifted = ScheduleCalculator.detectScheduleShift(
                oldPayload = oldCached.payload,
                newPayload = finalPayload,
                queue = settings.queue
            )
            val shiftNotice = if (shifted) {
                "Увага! Графік для черги ${settings.queue} змінився. Нагадування перенесено."
            } else {
                null
            }

            repo.saveScheduleSuccess(finalPayload, shiftNotice)
            AlarmScheduler.rescheduleAll(applicationContext, finalPayload, settings)

            if (shifted) {
                app.audioManager.handleScheduleShiftAlert(settings)
                notifManager.showAlertNotification(
                    title = "Графік відключень зсунувся",
                    body = shiftNotice.orEmpty(),
                    notificationId = 1009
                )
            }
        }

        val updatedState = repo.getCachedState()
        val summary = updatedState.payload?.let {
            ScheduleCalculator.calculateSummary(it, settings.queue)
        }
        notifManager.updateLiveStatusNotification(summary, settings.queue, settings.liveNotificationEnabled)
        ShortcutHelper.updateDynamicShortcuts(applicationContext, updatedState, settings.queue)
        runCatching { SvitloWidget().updateAll(applicationContext) }

        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "svitlo_periodic_sync_30m"

        fun schedulePeriodic(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<ScheduleSyncWorker>(30, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
