package com.averyanov.svitloonline.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.averyanov.svitloonline.MainActivity
import com.averyanov.svitloonline.SvitloApplication
import com.averyanov.svitloonline.data.ScheduleCalculator
import com.averyanov.svitloonline.data.SettingsRepository
import com.averyanov.svitloonline.data.model.PowerState

class SvitloWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as SvitloApplication
        val settings = app.settingsRepository.getSettings()
        val cached = app.settingsRepository.getCachedState()
        val summary = cached.payload?.let {
            ScheduleCalculator.calculateSummary(it, settings.queue)
        }
        val cacheLabel = SettingsRepository.formatCacheFreshness(cached)

        provideContent {
            WidgetContent(
                queue = settings.queue,
                state = summary?.currentState,
                emergencyActive = summary?.emergencyMode?.active == true,
                emergencyType = summary?.emergencyMode?.type.orEmpty(),
                nextOn = summary?.nextPowerOnLabel ?: "—",
                nextOff = summary?.nextPowerOffLabel ?: "—",
                cacheLabel = cacheLabel,
                isError = cached.lastSyncFailed
            )
        }
    }

    @Composable
    private fun WidgetContent(
        queue: String,
        state: PowerState?,
        emergencyActive: Boolean,
        emergencyType: String,
        nextOn: String,
        nextOff: String,
        cacheLabel: String,
        isError: Boolean
    ) {
        val bgColor = Color(0xFF1B2A4A)
        val statusText = when {
            emergencyActive -> "Аварійне ($emergencyType)"
            state == PowerState.ON -> "Світло Є"
            state == PowerState.OFF -> "Світла НЕМАЄ"
            state == PowerState.POSSIBLE -> "Можливе відкл."
            else -> "Немає даних"
        }

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(bgColor)
                .padding(12.dp)
                .clickable(actionStartActivity<MainActivity>())
        ) {
            Row(modifier = GlanceModifier.fillMaxWidth()) {
                Text(
                    text = "Черга $queue • $statusText",
                    style = TextStyle(
                        color = ColorProvider(Color.White),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
            Spacer(modifier = GlanceModifier.height(6.dp))
            Text(
                text = "Увімкнення: $nextOn",
                style = TextStyle(color = ColorProvider(Color(0xFFA5D6A7)), fontSize = 13.sp)
            )
            Text(
                text = "Вимкнення: $nextOff",
                style = TextStyle(color = ColorProvider(Color(0xFFFFAB91)), fontSize = 13.sp)
            )
            Spacer(modifier = GlanceModifier.height(6.dp))
            Text(
                text = cacheLabel,
                style = TextStyle(
                    color = ColorProvider(if (isError) Color(0xFFFFCC80) else Color(0xFFB0BEC5)),
                    fontSize = 11.sp
                )
            )
        }
    }
}

class SvitloWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SvitloWidget()
}
