package com.averyanov.svitloonline

import android.app.Application
import com.averyanov.svitloonline.audio.AlertAudioManager
import com.averyanov.svitloonline.data.SecureKeyStorage
import com.averyanov.svitloonline.data.SettingsRepository
import com.averyanov.svitloonline.notifications.SvitloNotificationManager
import com.averyanov.svitloonline.worker.ScheduleSyncWorker

class SvitloApplication : Application() {

    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var secureKeyStorage: SecureKeyStorage
        private set
    lateinit var audioManager: AlertAudioManager
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
        secureKeyStorage = SecureKeyStorage(this)
        audioManager = AlertAudioManager(this)

        SvitloNotificationManager(this).ensureChannels()
        ScheduleSyncWorker.schedulePeriodic(this)
    }
}
