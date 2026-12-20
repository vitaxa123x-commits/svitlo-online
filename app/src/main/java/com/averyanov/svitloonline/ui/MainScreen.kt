package com.averyanov.svitloonline.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EditLocationAlt
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.averyanov.svitloonline.data.ScheduleCalculator
import com.averyanov.svitloonline.data.model.PowerState
import com.averyanov.svitloonline.data.model.UpcomingInterval

@Composable
fun MainScreen(
    state: MainUiState,
    onFindAddressClick: () -> Unit,
    onManualAddressClick: () -> Unit,
    onSpeakClick: () -> Unit,
    onRefreshClick: () -> Unit,
    onDismissShiftWarning: () -> Unit,
    onOpenGeminiDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val summary = state.summary
    val settings = state.settings

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Кнопки локації та адреси
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onFindAddressClick,
                    enabled = !state.isLocating,
                    modifier = Modifier
                        .weight(1f)
                        .semantics {
                            contentDescription = "Знайти мою адресу за GPS та мобільною мережею"
                        }
                ) {
                    if (state.isLocating) {
                        CircularProgressIndicator(
                            modifier = Modifier.height(18.dp).width(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(Icons.Default.MyLocation, contentDescription = null)
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("Знайти мою адресу")
                }

                OutlinedButton(
                    onClick = onManualAddressClick,
                    modifier = Modifier.semantics {
                        contentDescription = "Ввести адресу або обрати чергу вручну"
                    }
                ) {
                    Icon(Icons.Default.EditLocationAlt, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Вручну")
                }
            }
        }

        // Індикатор аварійних відключень ГАВ / СГАВ
        if (summary?.emergencyMode?.active == true) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics(mergeDescendants = true) {
                            contentDescription =
                                "Увага! ${summary.emergencyMode.type}. ${summary.emergencyMode.message}"
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Аварійні відключення (${summary.emergencyMode.type})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = summary.emergencyMode.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        }

        // Попередження про зсув графіка
        if (state.cachedState.shiftWarningMessage.isNotBlank()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = state.cachedState.shiftWarningMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onDismissShiftWarning) {
                            Text("OK")
                        }
                    }
                }
            }
        }

        // Попередження про помилку оновлення / кеш
        if (state.cachedState.lastSyncFailed) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = state.cacheFreshnessLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (!state.hasGeminiKey) {
                            TextButton(onClick = onOpenGeminiDialog) {
                                Text("Додати безкоштовний ключ Gemini для резерву")
                            }
                        }
                    }
                }
            }
        }

        // Головна картка статусу
        item {
            val isLightOn = summary?.currentState == PowerState.ON
            val statusColor = when (summary?.currentState) {
                PowerState.ON -> Color(0xFF1B5E20)
                PowerState.OFF -> Color(0xFFB71C1C)
                PowerState.POSSIBLE -> Color(0xFFE65100)
                null -> MaterialTheme.colorScheme.surfaceVariant
            }
            val statusTitle = when (summary?.currentState) {
                PowerState.ON -> "Зараз світло Є"
                PowerState.OFF -> "Зараз світла НЕМАЄ"
                PowerState.POSSIBLE -> "Можливе відключення"
                null -> "Очікування даних"
            }

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (summary != null) statusColor else MaterialTheme.colorScheme.surfaceVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {
                        contentDescription = "$statusTitle. Черга ${settings.queue}. " +
                            "Адреса: ${settings.city}, ${settings.street} ${settings.house}. " +
                            state.cacheFreshnessLabel
                    }
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = statusTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (summary != null) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${settings.city}, ${settings.street} ${settings.house} • Черга ${settings.queue}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (summary != null) Color.White.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (summary != null) {
                        Spacer(Modifier.height(8.dp))
                        val nextOnText = summary.nextPowerOnLabel?.let {
                            val rem = summary.minutesToNextOn?.let { m ->
                                " (через ${ScheduleCalculator.formatRemainingUkrainian(m)})"
                            }.orEmpty()
                            "Наступне увімкнення: $it$rem"
                        } ?: "Наступне увімкнення: невідомо"

                        val nextOffText = summary.nextPowerOffLabel?.let {
                            val rem = summary.minutesToNextOff?.let { m ->
                                " (через ${ScheduleCalculator.formatRemainingUkrainian(m)})"
                            }.orEmpty()
                            "Наступне вимкнення: $it$rem"
                        } ?: "Наступне вимкнення: не очікується"

                        Text(
                            text = if (isLightOn) nextOffText else nextOnText,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = Color.White
                        )
                        Text(
                            text = if (isLightOn) nextOnText else nextOffText,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = state.cacheFreshnessLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (summary != null) Color.White.copy(alpha = 0.75f) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Кнопки "Промовити" та "Оновити зараз"
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSpeakClick,
                    modifier = Modifier
                        .weight(1f)
                        .semantics {
                            contentDescription =
                                "Промовити голосом, скільки залишилось годин і хвилин до зміни світла"
                        }
                ) {
                    Icon(Icons.Default.VolumeUp, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Промовити")
                }

                OutlinedButton(
                    onClick = onRefreshClick,
                    enabled = !state.isRefreshing,
                    modifier = Modifier
                        .weight(1f)
                        .semantics {
                            contentDescription = "Оновити графік з сервера зараз"
                        }
                ) {
                    if (state.isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.height(18.dp).width(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("Оновити")
                }
            }
        }

        // Заголовок списку графіка (починаючи з поточного часу)
        item {
            Text(
                text = "Графік на сьогодні (від поточного часу)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )
        }

        val intervals = summary?.upcomingIntervals.orEmpty()
        if (intervals.isEmpty()) {
            item {
                Text(
                    text = "Натисніть «Оновити», щоб завантажити актуальний графік.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        } else {
            items(intervals) { item ->
                ScheduleIntervalRow(item)
            }
        }
    }
}

@Composable
private fun ScheduleIntervalRow(item: UpcomingInterval) {
    val label = when (item.state) {
        PowerState.ON -> "Світло є"
        PowerState.OFF -> "Відключення"
        PowerState.POSSIBLE -> "Можливе відключення"
    }
    val containerColor = when (item.state) {
        PowerState.ON -> Color(0xFFE8F5E9)
        PowerState.OFF -> Color(0xFFFFEBEE)
        PowerState.POSSIBLE -> Color(0xFFFFF3E0)
    }
    val textColor = when (item.state) {
        PowerState.ON -> Color(0xFF1B5E20)
        PowerState.OFF -> Color(0xFFB71C1C)
        PowerState.POSSIBLE -> Color(0xFFE65100)
    }
    val currentTag = if (item.isCurrent) " (зараз)" else ""

    Card(
        colors = CardDefaults.cardColors(containerColor = containerColor),
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = "З ${item.startLabel} до ${item.endLabel}: $label$currentTag"
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${item.startLabel} – ${item.endLabel}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = textColor
            )
            Text(
                text = "$label$currentTag",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = textColor
            )
        }
    }
}
