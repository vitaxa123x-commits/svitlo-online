package com.averyanov.svitloonline.shortcuts

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.averyanov.svitloonline.MainActivity
import com.averyanov.svitloonline.R
import com.averyanov.svitloonline.data.CachedScheduleState
import com.averyanov.svitloonline.data.ScheduleCalculator
import com.averyanov.svitloonline.data.SettingsRepository

object ShortcutHelper {

    fun updateDynamicShortcuts(
        context: Context,
        cachedState: CachedScheduleState,
        queue: String
    ) {
        val payload = cachedState.payload
        val summary = payload?.let { ScheduleCalculator.calculateSummary(it, queue) }

        val nextOnText = summary?.nextPowerOnLabel ?: "немає даних"
        val nextOffText = summary?.nextPowerOffLabel ?: "немає даних"
        val cacheStatus = SettingsRepository.formatCacheFreshness(cachedState)

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
        }

        val icon = IconCompat.createWithResource(context, R.drawable.ic_tile_svitlo)

        val shortcuts = listOf(
            ShortcutInfoCompat.Builder(context, "shortcut_next_on")
                .setShortLabel("Увімкнення: $nextOnText")
                .setLongLabel("Наступне увімкнення: $nextOnText")
                .setIcon(icon)
                .setIntent(launchIntent)
                .build(),
            ShortcutInfoCompat.Builder(context, "shortcut_next_off")
                .setShortLabel("Вимкнення: $nextOffText")
                .setLongLabel("Наступне вимкнення: $nextOffText")
                .setIcon(icon)
                .setIntent(launchIntent)
                .build(),
            ShortcutInfoCompat.Builder(context, "shortcut_cache_status")
                .setShortLabel(cacheStatus.take(25))
                .setLongLabel("Стан кешу: $cacheStatus")
                .setIcon(icon)
                .setIntent(launchIntent)
                .build()
        )

        ShortcutManagerCompat.setDynamicShortcuts(context, shortcuts)
    }
}
