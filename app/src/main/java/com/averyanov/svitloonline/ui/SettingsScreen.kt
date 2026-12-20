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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.averyanov.svitloonline.BuildConfig
import com.averyanov.svitloonline.data.model.AudioChannelMode
import com.averyanov.svitloonline.data.model.QuietModeBehavior
import com.averyanov.svitloonline.data.model.UserSettings
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: MainUiState,
    onUpdateSettings: ((UserSettings) -> UserSettings) -> Unit,
    onTestNotification: () -> Unit,
    onOpenGeminiKeyDialog: () -> Unit,
    onCheckUpdates: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settings = state.settings
    val presetMinutes = listOf(5, 10, 15, 20, 25, 30, 45, 60)
    var leadExpanded by remember { mutableStateOf(false) }
    var customMinutesText by remember(settings.leadMinutes) {
        mutableStateOf(settings.leadMinutes.toString())
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionTitle("Попередження та час")
        }

        // Комбо-список часу з кроком 5 хв + поле "Введіть свій час"
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExposedDropdownMenuBox(
                    expanded = leadExpanded,
                    onExpandedChange = { leadExpanded = !leadExpanded },
                    modifier = Modifier.weight(1f)
                ) {
                    OutlinedTextField(
                        value = "${settings.leadMinutes} хв",
                        onValueChange = { },
                        readOnly = true,
                        label = { Text("Список (крок 5 хв)") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = leadExpanded) },
                        modifier = Modifier
                            .menuAnchor()
                            .fillMaxWidth()
                            .semantics {
                                contentDescription = "Вибір часу попередження зі списку з кроком 5 хвилин"
                            }
                    )
                    ExposedDropdownMenu(
                        expanded = leadExpanded,
                        onDismissRequest = { leadExpanded = false }
                    ) {
                        presetMinutes.forEach { mins ->
                            DropdownMenuItem(
                                text = { Text("За $mins хвилин") },
                                onClick = {
                                    onUpdateSettings { it.copy(leadMinutes = mins) }
                                    leadExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = customMinutesText,
                    onValueChange = { raw ->
                        val digits = raw.filter(Char::isDigit).take(3)
                        customMinutesText = digits
                        val parsed = digits.toIntOrNull()
                        if (parsed != null && parsed in 1..180) {
                            onUpdateSettings { it.copy(leadMinutes = parsed) }
                        }
                    },
                    label = { Text("Введіть свій час") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .semantics {
                            contentDescription = "Введіть свій час попередження у хвилинах"
                        }
                )
            }
        }

        item {
            SettingSwitchRow(
                title = "Сповіщати про увімкнення",
                checked = settings.notifyOnPowerOn,
                onCheckedChange = { v -> onUpdateSettings { it.copy(notifyOnPowerOn = v) } }
            )
            SettingSwitchRow(
                title = "Сповіщати про вимкнення",
                checked = settings.notifyOnPowerOff,
                onCheckedChange = { v -> onUpdateSettings { it.copy(notifyOnPowerOff = v) } }
            )
            SettingSwitchRow(
                title = "Звукові сигнали (загальний)",
                checked = settings.soundEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(soundEnabled = v) } }
            )
            SettingSwitchRow(
                title = "Звук увімкнення світла",
                checked = settings.soundOnEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(soundOnEnabled = v) } }
            )
            SettingSwitchRow(
                title = "Звук вимкнення світла",
                checked = settings.soundOffEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(soundOffEnabled = v) } }
            )
            SettingSwitchRow(
                title = "Вібрація",
                checked = settings.vibrationEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(vibrationEnabled = v) } }
            )
            SettingSwitchRow(
                title = "Промовляти синтезатором (TTS)",
                checked = settings.ttsEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(ttsEnabled = v) } }
            )
            SettingSwitchRow(
                title = "Озвучувати відсоток заряду батареї",
                subtitle = "Перед увімкненням: «Заряд телефону 42 відсотки»",
                checked = settings.speakBatteryBeforeOn,
                onCheckedChange = { v -> onUpdateSettings { it.copy(speakBatteryBeforeOn = v) } }
            )
            SettingSwitchRow(
                title = "Постійне сповіщення у шторці",
                subtitle = "Показує статус та час до зміни світла",
                checked = settings.liveNotificationEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(liveNotificationEnabled = v) } }
            )
        }

        item {
            HorizontalDivider()
            Spacer(Modifier.height(6.dp))
            SectionTitle("Канал звуку та гучність")
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = settings.audioChannel == AudioChannelMode.ALARM,
                    onClick = { onUpdateSettings { it.copy(audioChannel = AudioChannelMode.ALARM) } }
                )
                Text("Будильник", modifier = Modifier.weight(1f))
                RadioButton(
                    selected = settings.audioChannel == AudioChannelMode.NOTIFICATION,
                    onClick = { onUpdateSettings { it.copy(audioChannel = AudioChannelMode.NOTIFICATION) } }
                )
                Text("Сповіщення", modifier = Modifier.weight(1f))
            }

            Text("Гучність: ${settings.volumePercent}%")
            Slider(
                value = settings.volumePercent.toFloat(),
                onValueChange = { v -> onUpdateSettings { it.copy(volumePercent = v.roundToInt()) } },
                valueRange = 10f..100f,
                modifier = Modifier.semantics {
                    contentDescription = "Гучність сигналів та голосу: ${settings.volumePercent} відсотків"
                }
            )

            Button(
                onClick = onTestNotification,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        contentDescription =
                            "Перевірити сповіщення: відтворює звук, вібрацію та фразу TTS на обраному каналі"
                    }
            ) {
                Icon(Icons.Default.NotificationsActive, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Перевірити сповіщення")
            }
        }

        item {
            HorizontalDivider()
            Spacer(Modifier.height(6.dp))
            SectionTitle("Нічний «тихий» режим")
        }

        item {
            SettingSwitchRow(
                title = "Нічний тихий режим",
                subtitle = "Перекриває TTS та звук; при зсуві графіка дає 3 вібро-сигнали",
                checked = settings.quietModeEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(quietModeEnabled = v) } }
            )
            if (settings.quietModeEnabled) {
                HourRangeRow(
                    startHour = settings.quietStartHour,
                    endHour = settings.quietEndHour,
                    onStartChange = { h -> onUpdateSettings { it.copy(quietStartHour = h) } },
                    onEndChange = { h -> onUpdateSettings { it.copy(quietEndHour = h) } }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = settings.quietBehavior == QuietModeBehavior.SILENT,
                        onClick = { onUpdateSettings { it.copy(quietBehavior = QuietModeBehavior.SILENT) } }
                    )
                    Text("Повністю мовчати", modifier = Modifier.weight(1f))
                    RadioButton(
                        selected = settings.quietBehavior == QuietModeBehavior.VIBRATE_ONLY,
                        onClick = { onUpdateSettings { it.copy(quietBehavior = QuietModeBehavior.VIBRATE_ONLY) } }
                    )
                    Text("Тільки вібрація", modifier = Modifier.weight(1f))
                }
            }

            SettingSwitchRow(
                title = "Озвучувати тільки вимкнення",
                subtitle = "У вказані години сповіщення про увімкнення не звучать",
                checked = settings.offOnlyModeEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(offOnlyModeEnabled = v) } }
            )
            if (settings.offOnlyModeEnabled) {
                HourRangeRow(
                    startHour = settings.offOnlyStartHour,
                    endHour = settings.offOnlyEndHour,
                    onStartChange = { h -> onUpdateSettings { it.copy(offOnlyStartHour = h) } },
                    onEndChange = { h -> onUpdateSettings { it.copy(offOnlyEndHour = h) } }
                )
            }
        }

        item {
            HorizontalDivider()
            Spacer(Modifier.height(6.dp))
            SectionTitle("Резервне джерело та оновлення")
        }

        item {
            OutlinedButton(
                onClick = onOpenGeminiKeyDialog,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        contentDescription = "Налаштувати безкоштовний API ключ Google Gemini"
                    }
            ) {
                Icon(Icons.Default.Key, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (state.hasGeminiKey) "Ключ Gemini збережено (змінити)"
                    else "Додати ключ Google Gemini (резерв)"
                )
            }

            Spacer(Modifier.height(8.dp))

            Button(
                onClick = onCheckUpdates,
                enabled = !state.isCheckingUpdate,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        contentDescription = "Перевірити та встановити оновлення додатка з GitHub"
                    }
            ) {
                Icon(Icons.Default.SystemUpdate, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (state.isCheckingUpdate) "Перевірка GitHub Releases..."
                    else "Оновити додаток з GitHub (v${BuildConfig.VERSION_NAME})"
                )
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .padding(14.dp)
                        .semantics(mergeDescendants = true) {
                            contentDescription =
                                "Про додаток Світло-Онлайн. Версія ${BuildConfig.VERSION_NAME}. Автор: Авер'янов Віталій. Електронна пошта: vitaxa.123x@gmail.com"
                        }
                ) {
                    Text(
                        text = "Про додаток",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text("Світло-Онлайн • версія ${BuildConfig.VERSION_NAME}")
                    Text("Автор: Авер'янов Віталій")
                    Text("Email: vitaxa.123x@gmail.com")
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.semantics { heading() }
    )
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = if (subtitle != null) "$title. $subtitle" else title
                stateDescription = if (checked) "Увімкнено" else "Вимкнено"
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun HourRangeRow(
    startHour: Int,
    endHour: Int,
    onStartChange: (Int) -> Unit,
    onEndChange: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = startHour.toString(),
            onValueChange = { raw ->
                val h = raw.filter(Char::isDigit).toIntOrNull()
                if (h != null && h in 0..23) onStartChange(h)
            },
            label = { Text("З години (0-23)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
            value = endHour.toString(),
            onValueChange = { raw ->
                val h = raw.filter(Char::isDigit).toIntOrNull()
                if (h != null && h in 0..23) onEndChange(h)
            },
            label = { Text("До години (0-23)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
    }
}
