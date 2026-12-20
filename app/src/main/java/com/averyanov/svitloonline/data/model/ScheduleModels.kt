package com.averyanov.svitloonline.data.model

import kotlinx.serialization.Serializable

@Serializable
data class SchedulePayload(
    val schemaVersion: Int = 1,
    val region: String = "poltava",
    val regionName: String = "Полтаваобленерго",
    val date: String = "",
    val updatedAt: String = "",
    val sourceStatus: String = "ok",
    val lastError: String = "",
    val emergencyMode: EmergencyMode = EmergencyMode(),
    val queues: Map<String, List<TimeInterval>> = emptyMap(),
    val cities: List<CityInfo> = emptyList()
)

@Serializable
data class EmergencyMode(
    val active: Boolean = false,
    val type: String = "NONE", // NONE, GAV, SGAV
    val message: String = ""
)

@Serializable
data class TimeInterval(
    val start: String, // HH:mm
    val end: String,   // HH:mm (up to 24:00)
    val state: String  // "on", "off", "possible"
)

@Serializable
data class CityInfo(
    val name: String,
    val streets: List<StreetInfo> = emptyList()
)

@Serializable
data class StreetInfo(
    val name: String,
    val houses: List<HouseInfo> = emptyList()
)

@Serializable
data class HouseInfo(
    val number: String,
    val queue: String
)

enum class PowerState {
    ON, OFF, POSSIBLE
}

enum class AudioChannelMode {
    ALARM, NOTIFICATION
}

enum class QuietModeBehavior {
    SILENT, VIBRATE_ONLY
}

@Serializable
data class UserSettings(
    val region: String = "poltava",
    val city: String = "Полтава",
    val street: String = "вул. Соборності",
    val house: String = "1",
    val queue: String = "1.1",
    val leadMinutes: Int = 15,
    val notifyOnPowerOn: Boolean = true,
    val notifyOnPowerOff: Boolean = true,
    val soundEnabled: Boolean = true,
    val soundOnEnabled: Boolean = true,
    val soundOffEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val ttsEnabled: Boolean = true,
    val speakBatteryBeforeOn: Boolean = true,
    val audioChannel: AudioChannelMode = AudioChannelMode.ALARM,
    val volumePercent: Int = 85,
    val quietModeEnabled: Boolean = false,
    val quietStartHour: Int = 23,
    val quietEndHour: Int = 7,
    val quietBehavior: QuietModeBehavior = QuietModeBehavior.VIBRATE_ONLY,
    val offOnlyModeEnabled: Boolean = false,
    val offOnlyStartHour: Int = 21,
    val offOnlyEndHour: Int = 23,
    val liveNotificationEnabled: Boolean = true,
    val onboardingCompleted: Boolean = false
)

data class UpcomingInterval(
    val startMinutes: Int,
    val endMinutes: Int,
    val startLabel: String,
    val endLabel: String,
    val state: PowerState,
    val isCurrent: Boolean
)

data class ScheduleSummary(
    val currentState: PowerState,
    val currentInterval: UpcomingInterval?,
    val upcomingIntervals: List<UpcomingInterval>,
    val nextPowerOnLabel: String?,
    val nextPowerOffLabel: String?,
    val minutesToNextOn: Int?,
    val minutesToNextOff: Int?,
    val emergencyMode: EmergencyMode
)
