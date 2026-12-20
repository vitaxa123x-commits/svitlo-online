package com.averyanov.svitloonline.ui

import android.app.Application
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.averyanov.svitloonline.SvitloApplication
import com.averyanov.svitloonline.alarm.AlarmScheduler
import com.averyanov.svitloonline.data.CachedScheduleState
import com.averyanov.svitloonline.data.ScheduleCalculator
import com.averyanov.svitloonline.data.SettingsRepository
import com.averyanov.svitloonline.data.location.AddressLocator
import com.averyanov.svitloonline.data.model.PowerState
import com.averyanov.svitloonline.data.model.SchedulePayload
import com.averyanov.svitloonline.data.model.ScheduleSummary
import com.averyanov.svitloonline.data.model.UserSettings
import com.averyanov.svitloonline.data.network.GeminiFallbackDataSource
import com.averyanov.svitloonline.data.network.GitHubUpdater
import com.averyanov.svitloonline.data.network.ReleaseInfo
import com.averyanov.svitloonline.data.network.ScheduleRemoteDataSource
import com.averyanov.svitloonline.notifications.SvitloNotificationManager
import com.averyanov.svitloonline.shortcuts.ShortcutHelper
import com.averyanov.svitloonline.widget.SvitloWidget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MainUiState(
    val settings: UserSettings = UserSettings(),
    val cachedState: CachedScheduleState = CachedScheduleState(null, 0L, false, "", ""),
    val summary: ScheduleSummary? = null,
    val cacheFreshnessLabel: String = "",
    val isRefreshing: Boolean = false,
    val isLocating: Boolean = false,
    val statusMessage: String? = null,
    val showGeminiKeyDialog: Boolean = false,
    val hasGeminiKey: Boolean = false,
    val releaseInfo: ReleaseInfo? = null,
    val isCheckingUpdate: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as SvitloApplication
    private val repo = app.settingsRepository
    private val keyStorage = app.secureKeyStorage
    private val audio = app.audioManager
    private val notifManager = SvitloNotificationManager(app)
    private val locator = AddressLocator(app)
    private val updater = GitHubUpdater(app)

    private val isRefreshing = MutableStateFlow(false)
    private val isLocating = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)
    private val showGeminiDialog = MutableStateFlow(false)
    private val hasGeminiKey = MutableStateFlow(keyStorage.getGeminiApiKey() != null)
    private val releaseInfo = MutableStateFlow<ReleaseInfo?>(null)
    private val isCheckingUpdate = MutableStateFlow(false)

    val uiState: StateFlow<MainUiState> = combine(
        repo.settingsFlow,
        repo.cachedScheduleFlow,
        isRefreshing,
        isLocating,
        statusMessage,
        showGeminiDialog,
        hasGeminiKey,
        releaseInfo,
        isCheckingUpdate
    ) { values ->
        val settings = values[0] as UserSettings
        val cached = values[1] as CachedScheduleState
        val refreshing = values[2] as Boolean
        val locating = values[3] as Boolean
        val msg = values[4] as String?
        val geminiDialog = values[5] as Boolean
        val geminiPresent = values[6] as Boolean
        val release = values[7] as ReleaseInfo?
        val checkingUpd = values[8] as Boolean

        val summary = cached.payload?.let {
            ScheduleCalculator.calculateSummary(it, settings.queue)
        }
        MainUiState(
            settings = settings,
            cachedState = cached,
            summary = summary,
            cacheFreshnessLabel = SettingsRepository.formatCacheFreshness(cached),
            isRefreshing = refreshing,
            isLocating = locating,
            statusMessage = msg,
            showGeminiKeyDialog = geminiDialog,
            hasGeminiKey = geminiPresent,
            releaseInfo = release,
            isCheckingUpdate = checkingUpd
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState()
    )

    init {
        refreshSchedule(silentIfNoKey = true)
    }

    fun updateSettings(transform: (UserSettings) -> UserSettings) {
        viewModelScope.launch {
            repo.updateSettings(transform)
            val updatedSettings = repo.getSettings()
            val cached = repo.getCachedState()
            syncArtifacts(cached, updatedSettings)
        }
    }

    fun applyManualAddress(city: String, street: String, house: String, manualQueue: String?) {
        viewModelScope.launch {
            val payload = repo.getCachedState().payload
            val resolvedQueue = manualQueue?.takeIf { it.isNotBlank() }
                ?: payload?.let { ScheduleCalculator.findQueueByAddress(it, city, street, house) }
                ?: uiState.value.settings.queue

            repo.updateSettings {
                it.copy(
                    city = city.trim(),
                    street = street.trim(),
                    house = house.trim(),
                    queue = resolvedQueue
                )
            }
            val updatedSettings = repo.getSettings()
            val cached = repo.getCachedState()
            syncArtifacts(cached, updatedSettings)
            statusMessage.value = "Адресу збережено. Черга: $resolvedQueue"
        }
    }

    fun detectAddressByGps() {
        viewModelScope.launch {
            isLocating.value = true
            statusMessage.value = null
            val result = locator.detectCurrentAddress()
            result.onSuccess { addr ->
                val payload = repo.getCachedState().payload
                val foundQueue = payload?.let {
                    ScheduleCalculator.findQueueByAddress(it, addr.city, addr.street, addr.house)
                }
                repo.updateSettings {
                    it.copy(
                        city = addr.city,
                        street = addr.street,
                        house = addr.house,
                        queue = foundQueue ?: it.queue
                    )
                }
                if (foundQueue != null) {
                    statusMessage.value =
                        "Знайдено: ${addr.city}, ${addr.street} ${addr.house}. Черга $foundQueue"
                } else {
                    statusMessage.value =
                        "Адресу визначено (${addr.city}, ${addr.street} ${addr.house}), але чергу не знайдено в базі — оберіть чергу вручну або оновіть через Gemini."
                }
                syncArtifacts(repo.getCachedState(), repo.getSettings())
            }.onFailure { err ->
                statusMessage.value = err.message ?: "Не вдалося визначити адресу"
            }
            isLocating.value = false
        }
    }

    fun refreshSchedule(silentIfNoKey: Boolean = false) {
        viewModelScope.launch {
            isRefreshing.value = true
            val settings = repo.getSettings()
            val oldCached = repo.getCachedState()

            val remoteRes = ScheduleRemoteDataSource().fetchSchedule()
            var finalPayload: SchedulePayload? = remoteRes.getOrNull()
            var errorMsg = remoteRes.exceptionOrNull()?.message

            if (finalPayload == null) {
                val apiKey = keyStorage.getGeminiApiKey()
                if (!apiKey.isNullOrBlank()) {
                    val geminiRes = GeminiFallbackDataSource().fetchForAddress(
                        apiKey = apiKey,
                        city = settings.city,
                        street = settings.street,
                        house = settings.house,
                        fallbackQueue = settings.queue
                    )
                    geminiRes.onSuccess { (resolvedQueue, geminiPayload) ->
                        finalPayload = geminiPayload
                        errorMsg = null
                        if (resolvedQueue != settings.queue) {
                            repo.updateSettings { it.copy(queue = resolvedQueue) }
                        }
                    }.onFailure { e ->
                        errorMsg = e.message ?: errorMsg
                    }
                } else if (!silentIfNoKey) {
                    showGeminiDialog.value = true
                }
            }

            val latestSettings = repo.getSettings()
            if (finalPayload != null) {
                val shifted = ScheduleCalculator.detectScheduleShift(
                    oldPayload = oldCached.payload,
                    newPayload = finalPayload!!,
                    queue = latestSettings.queue
                )
                val shiftNotice = if (shifted) {
                    "Увага! Графік для черги ${latestSettings.queue} змінився. Нагадування перенесено."
                } else null

                repo.saveScheduleSuccess(finalPayload!!, shiftNotice)
                if (shifted) {
                    audio.handleScheduleShiftAlert(latestSettings)
                }
                statusMessage.value = if (shifted) shiftNotice else "Графік оновлено"
            } else {
                val msg = errorMsg ?: "Помилка оновлення"
                repo.saveScheduleFailure(msg)
                notifManager.showSyncErrorNotification(msg)
                statusMessage.value = "Помилка оновлення: показано старий графік ($msg)"
            }

            syncArtifacts(repo.getCachedState(), repo.getSettings())
            isRefreshing.value = false
        }
    }

    fun speakCurrentStatus() {
        val state = uiState.value
        val summary = state.summary
        val settings = state.settings
        if (summary == null) {
            audio.speakDirect("Графік ще не завантажено.", settings)
            return
        }
        if (summary.emergencyMode.active) {
            audio.speakDirect(
                "Увага! Діють аварійні відключення ${summary.emergencyMode.type}. ${summary.emergencyMode.message}",
                settings
            )
            return
        }

        val speech = when (summary.currentState) {
            PowerState.ON -> {
                val mins = summary.minutesToNextOff
                if (mins != null) {
                    "${ScheduleCalculator.formatRemainingUkrainian(mins)} до вимкнення"
                } else {
                    "Зараз світло є, вимкнень до кінця доби не очікується"
                }
            }
            PowerState.OFF, PowerState.POSSIBLE -> {
                val mins = summary.minutesToNextOn
                if (mins != null) {
                    "${ScheduleCalculator.formatRemainingUkrainian(mins)} до увімкнення"
                } else {
                    "Зараз світла немає, час увімкнення невідомий"
                }
            }
        }
        audio.speakDirect(speech, settings)
    }

    fun testNotificationAlert() {
        audio.playTestAlert(uiState.value.settings)
    }

    fun saveGeminiApiKey(key: String) {
        keyStorage.saveGeminiApiKey(key)
        hasGeminiKey.value = keyStorage.getGeminiApiKey() != null
        showGeminiDialog.value = false
        if (hasGeminiKey.value) {
            refreshSchedule(silentIfNoKey = true)
        }
    }

    fun openGeminiKeyDialog(open: Boolean) {
        showGeminiDialog.value = open
    }

    fun dismissShiftWarning() {
        viewModelScope.launch { repo.clearShiftWarning() }
    }

    fun dismissStatusMessage() {
        statusMessage.value = null
    }

    fun checkForAppUpdate() {
        viewModelScope.launch {
            isCheckingUpdate.value = true
            val res = updater.checkLatestRelease()
            res.onSuccess { info ->
                releaseInfo.value = info
                if (!info.isNewer) {
                    statusMessage.value = "У вас найновіша версія (${info.versionName})"
                }
            }.onFailure { err ->
                statusMessage.value = "Не вдалося перевірити оновлення: ${err.message}"
            }
            isCheckingUpdate.value = false
        }
    }

    fun downloadAndInstallUpdate() {
        val url = releaseInfo.value?.apkDownloadUrl ?: return
        viewModelScope.launch {
            statusMessage.value = "Завантаження APK..."
            val res = updater.downloadAndInstallApk(url)
            res.onFailure { err ->
                statusMessage.value = "Помилка інсталяції: ${err.message}"
            }
        }
    }

    fun clearReleasePrompt() {
        releaseInfo.value = null
    }

    private suspend fun syncArtifacts(cached: CachedScheduleState, settings: UserSettings) {
        AlarmScheduler.rescheduleAll(app, cached.payload, settings)
        val summary = cached.payload?.let {
            ScheduleCalculator.calculateSummary(it, settings.queue)
        }
        notifManager.updateLiveStatusNotification(summary, settings.queue, settings.liveNotificationEnabled)
        ShortcutHelper.updateDynamicShortcuts(app, cached, settings.queue)
        runCatching { SvitloWidget().updateAll(app) }
    }
}
