package com.averyanov.svitloonline.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.BatteryManager
import android.os.Bundle
import android.os.VibrationEffect
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import com.averyanov.svitloonline.data.ScheduleCalculator
import com.averyanov.svitloonline.data.model.AudioChannelMode
import com.averyanov.svitloonline.data.model.QuietModeBehavior
import com.averyanov.svitloonline.data.model.UserSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.util.Locale

class AlertAudioManager(private val context: Context) {

    private val scope = CoroutineScope(Dispatchers.Main)
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingSpeech: Pair<String, UserSettings>? = null

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val ukLocale = Locale("uk", "UA")
                val res = tts?.setLanguage(ukLocale)
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts?.setLanguage(Locale.getDefault())
                }
                ttsReady = true
                pendingSpeech?.let { (text, settings) ->
                    pendingSpeech = null
                    speakInternal(text, settings)
                }
            }
        }
    }

    fun getBatteryPercent(): Int {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        return bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
    }

    fun isQuietNow(settings: UserSettings, now: LocalTime = LocalTime.now()): Boolean {
        return settings.quietModeEnabled &&
            ScheduleCalculator.isInHourRange(now.hour, settings.quietStartHour, settings.quietEndHour)
    }

    fun isOffOnlyNow(settings: UserSettings, now: LocalTime = LocalTime.now()): Boolean {
        return settings.offOnlyModeEnabled &&
            ScheduleCalculator.isInHourRange(now.hour, settings.offOnlyStartHour, settings.offOnlyEndHour)
    }

    fun handleScheduledAlert(isPowerOn: Boolean, settings: UserSettings) {
        val now = LocalTime.now()
        if (isPowerOn && isOffOnlyNow(settings, now)) {
            return // У ці години озвучується тільки вимкнення
        }

        if (isQuietNow(settings, now)) {
            if (settings.quietBehavior == QuietModeBehavior.VIBRATE_ONLY && settings.vibrationEnabled) {
                vibrateSingle()
            }
            return
        }

        val soundAllowed = settings.soundEnabled &&
            if (isPowerOn) settings.soundOnEnabled else settings.soundOffEnabled

        scope.launch {
            if (settings.vibrationEnabled) {
                vibrateSingle()
            }
            if (soundAllowed) {
                playAlertTone(isPowerOn, settings)
                delay(700)
            }
            if (settings.ttsEnabled) {
                val message = buildAlertSpeech(isPowerOn, settings)
                speakInternal(message, settings)
            }
        }
    }

    fun handleScheduleShiftAlert(settings: UserSettings) {
        val now = LocalTime.now()
        if (isQuietNow(settings, now)) {
            // Під час нічного тихого режиму 3 короткі сигнали подаються тільки вібрацією
            vibrateTripleShort()
            return
        }

        scope.launch {
            if (settings.vibrationEnabled) {
                vibrateTripleShort()
            }
            if (settings.soundEnabled) {
                playTripleShortTone(settings)
            }
        }
    }

    fun playTestAlert(settings: UserSettings) {
        scope.launch {
            if (settings.vibrationEnabled) {
                vibrateSingle()
            }
            if (settings.soundEnabled) {
                playAlertTone(isPowerOn = true, settings = settings)
                delay(700)
            }
            if (settings.ttsEnabled) {
                val battery = getBatteryPercent()
                val text = if (settings.speakBatteryBeforeOn) {
                    "Тестове сповіщення. Увага, підключення через ${settings.leadMinutes} хвилин. Заряд телефону $battery відсотків."
                } else {
                    "Тестове сповіщення. Увага, зміна світла через ${settings.leadMinutes} хвилин."
                }
                speakInternal(text, settings)
            }
        }
    }

    fun speakDirect(text: String, settings: UserSettings) {
        speakInternal(text, settings)
    }

    private fun buildAlertSpeech(isPowerOn: Boolean, settings: UserSettings): String {
        val lead = settings.leadMinutes
        val leadText = "$lead ${ScheduleCalculator.pluralize(lead, "хвилину", "хвилини", "хвилин")}"
        return if (isPowerOn) {
            if (settings.speakBatteryBeforeOn) {
                val battery = getBatteryPercent()
                "Увага, підключення через $leadText. Заряд телефону $battery ${
                    ScheduleCalculator.pluralize(battery, "відсоток", "відсотки", "відсотків")
                }."
            } else {
                "Увага, увімкнення світла через $leadText."
            }
        } else {
            "Увага, вимкнення світла через $leadText."
        }
    }

    private fun playAlertTone(isPowerOn: Boolean, settings: UserSettings) {
        val stream = if (settings.audioChannel == AudioChannelMode.ALARM) {
            AudioManager.STREAM_ALARM
        } else {
            AudioManager.STREAM_NOTIFICATION
        }
        val volume = settings.volumePercent.coerceIn(10, 100)
        runCatching {
            val tg = ToneGenerator(stream, volume)
            val tone = if (isPowerOn) ToneGenerator.TONE_PROP_ACK else ToneGenerator.TONE_PROP_BEEP2
            tg.startTone(tone, 550)
            scope.launch {
                delay(650)
                tg.release()
            }
        }
    }

    private fun playTripleShortTone(settings: UserSettings) {
        val stream = if (settings.audioChannel == AudioChannelMode.ALARM) {
            AudioManager.STREAM_ALARM
        } else {
            AudioManager.STREAM_NOTIFICATION
        }
        val volume = settings.volumePercent.coerceIn(10, 100)
        scope.launch {
            runCatching {
                val tg = ToneGenerator(stream, volume)
                repeat(3) { idx ->
                    tg.startTone(ToneGenerator.TONE_PROP_BEEP, 180)
                    if (idx < 2) delay(280)
                }
                delay(250)
                tg.release()
            }
        }
    }

    private fun vibrateSingle() {
        val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
        vm.defaultVibrator.vibrate(
            VibrationEffect.createOneShot(350, VibrationEffect.DEFAULT_AMPLITUDE)
        )
    }

    private fun vibrateTripleShort() {
        val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
        val timings = longArrayOf(0, 160, 120, 160, 120, 160)
        val amplitudes = intArrayOf(0, 220, 0, 220, 0, 220)
        vm.defaultVibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
    }

    private fun speakInternal(text: String, settings: UserSettings) {
        val engine = tts ?: return
        if (!ttsReady) {
            pendingSpeech = text to settings
            return
        }
        val usage = if (settings.audioChannel == AudioChannelMode.ALARM) {
            AudioAttributes.USAGE_ALARM
        } else {
            AudioAttributes.USAGE_NOTIFICATION
        }
        val attrs = AudioAttributes.Builder()
            .setUsage(usage)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        engine.setAudioAttributes(attrs)

        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, (settings.volumePercent / 100f).coerceIn(0.1f, 1.0f))
        }
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, "svitlo_${System.currentTimeMillis()}")
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
