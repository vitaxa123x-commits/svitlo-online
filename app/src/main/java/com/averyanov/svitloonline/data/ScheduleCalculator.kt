package com.averyanov.svitloonline.data

import com.averyanov.svitloonline.data.model.EmergencyMode
import com.averyanov.svitloonline.data.model.PowerState
import com.averyanov.svitloonline.data.model.SchedulePayload
import com.averyanov.svitloonline.data.model.ScheduleSummary
import com.averyanov.svitloonline.data.model.TimeInterval
import com.averyanov.svitloonline.data.model.UpcomingInterval
import java.time.LocalTime

object ScheduleCalculator {

    fun parseMinutes(hhMm: String): Int {
        val parts = hhMm.trim().split(":")
        if (parts.size != 2) return 0
        val h = parts[0].toIntOrNull() ?: 0
        val m = parts[1].toIntOrNull() ?: 0
        return (h * 60 + m).coerceIn(0, 1440)
    }

    fun formatMinutes(totalMinutes: Int): String {
        val clamped = totalMinutes.coerceIn(0, 1440)
        return "%02d:%02d".format(clamped / 60, clamped % 60)
    }

    fun toPowerState(raw: String): PowerState = when (raw.lowercase()) {
        "off" -> PowerState.OFF
        "possible" -> PowerState.POSSIBLE
        else -> PowerState.ON
    }

    /**
     * Повертає зведення графіка починаючи з поточного часу (минулі інтервали приховуються).
     */
    fun calculateSummary(
        payload: SchedulePayload,
        queue: String,
        now: LocalTime = LocalTime.now()
    ): ScheduleSummary {
        val nowMinutes = now.hour * 60 + now.minute
        val rawIntervals = payload.queues[queue].orEmpty()

        val upcoming = rawIntervals.mapNotNull { interval ->
            val startMin = parseMinutes(interval.start)
            val endMin = parseMinutes(interval.end)
            if (endMin <= nowMinutes) {
                null // Минулий графік не показуємо
            } else {
                val isCurrent = startMin <= nowMinutes && nowMinutes < endMin
                UpcomingInterval(
                    startMinutes = if (isCurrent) nowMinutes else startMin,
                    endMinutes = endMin,
                    startLabel = if (isCurrent) formatMinutes(nowMinutes) else interval.start,
                    endLabel = interval.end,
                    state = toPowerState(interval.state),
                    isCurrent = isCurrent
                )
            }
        }

        val current = upcoming.firstOrNull { it.isCurrent }
        val currentState = current?.state ?: PowerState.ON

        // Наступне увімкнення (перехід з OFF/POSSIBLE у ON)
        val nextOnInterval = upcoming.firstOrNull { interval ->
            !interval.isCurrent && interval.state == PowerState.ON &&
                (currentState != PowerState.ON || upcoming.indexOf(interval) > 0)
        }
        val nextOnMinutes = when {
            currentState != PowerState.ON && nextOnInterval != null -> nextOnInterval.startMinutes
            currentState == PowerState.ON -> {
                // Якщо зараз світло є, шукаємо коли увімкнеться після наступного вимкнення
                val firstOffIdx = upcoming.indexOfFirst { it.state == PowerState.OFF }
                if (firstOffIdx >= 0) {
                    upcoming.drop(firstOffIdx + 1)
                        .firstOrNull { it.state == PowerState.ON }
                        ?.startMinutes
                } else null
            }
            else -> null
        }

        // Наступне вимкнення (початок інтервалу OFF)
        val nextOffInterval = upcoming.firstOrNull { interval ->
            interval.state == PowerState.OFF && !interval.isCurrent
        }
        val nextOffMinutes = nextOffInterval?.startMinutes

        return ScheduleSummary(
            currentState = currentState,
            currentInterval = current,
            upcomingIntervals = upcoming,
            nextPowerOnLabel = nextOnMinutes?.let(::formatMinutes),
            nextPowerOffLabel = nextOffMinutes?.let(::formatMinutes),
            minutesToNextOn = nextOnMinutes?.let { (it - nowMinutes).coerceAtLeast(0) },
            minutesToNextOff = nextOffMinutes?.let { (it - nowMinutes).coerceAtLeast(0) },
            emergencyMode = payload.emergencyMode
        )
    }

    /**
     * Перевіряє, чи зсунувся графік для обраної черги між старим та новим оновленням.
     */
    fun detectScheduleShift(
        oldPayload: SchedulePayload?,
        newPayload: SchedulePayload,
        queue: String
    ): Boolean {
        if (oldPayload == null) return false
        val oldList = oldPayload.queues[queue].orEmpty()
        val newList = newPayload.queues[queue].orEmpty()
        if (oldList.isEmpty() || newList.isEmpty()) return false
        return oldList != newList
    }

    fun isInHourRange(hour: Int, startHour: Int, endHour: Int): Boolean {
        return if (startHour <= endHour) {
            hour in startHour until endHour
        } else {
            // Наприклад, 23:00 .. 07:00
            hour >= startHour || hour < endHour
        }
    }

    /**
     * Формує читабельний український текст тривалості для TTS та доступності.
     */
    fun formatRemainingUkrainian(totalMinutes: Int): String {
        if (totalMinutes <= 0) return "менше хвилини"
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        val parts = mutableListOf<String>()
        if (hours > 0) {
            parts.add("$hours ${pluralize(hours, "година", "години", "годин")}")
        }
        if (minutes > 0) {
            parts.add("$minutes ${pluralize(minutes, "хвилина", "хвилини", "хвилин")}")
        }
        return parts.joinToString(" ")
    }

    fun pluralize(n: Int, one: String, few: String, many: String): String {
        val mod100 = n % 100
        val mod10 = n % 10
        return when {
            mod100 in 11..19 -> many
            mod10 == 1 -> one
            mod10 in 2..4 -> few
            else -> many
        }
    }

    fun findQueueByAddress(
        payload: SchedulePayload,
        city: String,
        street: String,
        house: String
    ): String? {
        val cityObj = payload.cities.firstOrNull {
            it.name.equals(city.trim(), ignoreCase = true) ||
                city.contains(it.name, ignoreCase = true)
        } ?: return null

        val streetObj = cityObj.streets.firstOrNull {
            it.name.equals(street.trim(), ignoreCase = true) ||
                street.contains(it.name.removePrefix("вул. ").removePrefix("просп. "), ignoreCase = true)
        } ?: return null

        return streetObj.houses.firstOrNull {
            it.number.equals(house.trim(), ignoreCase = true)
        }?.queue ?: streetObj.houses.firstOrNull()?.queue
    }
}
