package com.averyanov.svitloonline.service

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.averyanov.svitloonline.SvitloApplication
import com.averyanov.svitloonline.data.ScheduleCalculator
import com.averyanov.svitloonline.data.model.PowerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Quick Settings Tile у шторці Android: одним натисканням промовляє статус світла,
 * час до наступної зміни та заряд батареї.
 */
class SvitloTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = Tile.STATE_ACTIVE
            label = "Промовити світло"
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        CoroutineScope(Dispatchers.Main).launch {
            val app = applicationContext as SvitloApplication
            val settings = app.settingsRepository.getSettings()
            val cached = app.settingsRepository.getCachedState()
            val payload = cached.payload
            val battery = app.audioManager.getBatteryPercent()

            val speech = if (payload == null) {
                "Графік ще не завантажено. Заряд телефону $battery відсотків."
            } else {
                val summary = ScheduleCalculator.calculateSummary(payload, settings.queue)
                if (summary.emergencyMode.active) {
                    "Увага! Діють аварійні відключення ${summary.emergencyMode.type}. Заряд телефону $battery відсотків."
                } else {
                    when (summary.currentState) {
                        PowerState.ON -> {
                            val rem = summary.minutesToNextOff?.let {
                                "${ScheduleCalculator.formatRemainingUkrainian(it)} до вимкнення"
                            } ?: "вимкнень сьогодні не очікується"
                            "Зараз світло є. $rem. Заряд телефону $battery відсотків."
                        }
                        PowerState.OFF, PowerState.POSSIBLE -> {
                            val rem = summary.minutesToNextOn?.let {
                                "${ScheduleCalculator.formatRemainingUkrainian(it)} до увімкнення"
                            } ?: "час увімкнення невідомий"
                            "Зараз світла немає. $rem. Заряд телефону $battery відсотків."
                        }
                    }
                }
            }
            app.audioManager.speakDirect(speech, settings)
        }
    }
}
