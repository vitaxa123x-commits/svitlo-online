package com.averyanov.svitloonline.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.averyanov.svitloonline.SvitloApplication
import com.averyanov.svitloonline.worker.ScheduleSyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val app = context.applicationContext as SvitloApplication
                val settings = app.settingsRepository.getSettings()
                val cached = app.settingsRepository.getCachedState()
                AlarmScheduler.rescheduleAll(context, cached.payload, settings)
                ScheduleSyncWorker.schedulePeriodic(context)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
