package com.averyanov.svitloonline.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.averyanov.svitloonline.data.model.CityInfo
import com.averyanov.svitloonline.data.network.ReleaseInfo

@Composable
fun OnboardingPermissionsDialog(
    onRequestNotifications: () -> Unit,
    onRequestBatteryOptimization: () -> Unit,
    onRequestExactAlarms: () -> Unit,
    onComplete: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onComplete,
        title = {
            Text(
                text = "Налаштування стабільної роботи",
                modifier = Modifier.semantics { heading() }
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Щоб будильники за 5/10/15 хв та 30-хвилинна звірка графіка працювали без затримок на Android 13+, надайте потрібні дозволи:",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedButton(
                    onClick = onRequestNotifications,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "Дозволити сповіщення додатка" }
                ) {
                    Text("1. Дозвіл на сповіщення")
                }
                OutlinedButton(
                    onClick = onRequestBatteryOptimization,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "Вимкнути оптимізацію батареї для фонової роботи" }
                ) {
                    Text("2. Виключити з економії батареї")
                }
                OutlinedButton(
                    onClick = onRequestExactAlarms,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "Дозволити точні будильники та нагадування" }
                ) {
                    Text("3. Точні будильники")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onComplete,
                modifier = Modifier.semantics { contentDescription = "Завершити початкове налаштування" }
            ) {
                Text("Продовжити")
            }
        }
    )
}

@Composable
fun GeminiApiKeyDialog(
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var apiKey by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Резервний ключ Google Gemini",
                modifier = Modifier.semantics { heading() }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Коли дані з офіційного сайту недоступні, додаток може брати графік через безкоштовний Google Gemini API. Ключ зберігається виключно локально у зашифрованому сховищі Android Keystore і нікуди не передається.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("Вставте API ключ Gemini") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "Поле для вставки безкоштовного API ключа Google Gemini" }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(apiKey) },
                enabled = apiKey.isNotBlank(),
                modifier = Modifier.semantics { contentDescription = "Готово, зберегти ключ Gemini" }
            ) {
                Text("Готово")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Скасувати")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualAddressDialog(
    cities: List<CityInfo>,
    initialCity: String,
    initialStreet: String,
    initialHouse: String,
    initialQueue: String,
    onDismiss: () -> Unit,
    onConfirm: (city: String, street: String, house: String, queue: String?) -> Unit
) {
    var city by remember { mutableStateOf(initialCity) }
    var street by remember { mutableStateOf(initialStreet) }
    var house by remember { mutableStateOf(initialHouse) }
    var queue by remember { mutableStateOf(initialQueue) }

    var cityExpanded by remember { mutableStateOf(false) }
    var streetExpanded by remember { mutableStateOf(false) }
    var queueExpanded by remember { mutableStateOf(false) }

    val selectedCityObj = cities.firstOrNull { it.name.equals(city, ignoreCase = true) }
    val availableStreets = selectedCityObj?.streets.orEmpty()
    val allQueues = listOf(
        "1.1", "1.2", "2.1", "2.2", "3.1", "3.2",
        "4.1", "4.2", "5.1", "5.2", "6.1", "6.2"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Адреса та черга",
                modifier = Modifier.semantics { heading() }
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExposedDropdownMenuBox(
                    expanded = cityExpanded,
                    onExpandedChange = { cityExpanded = !cityExpanded }
                ) {
                    OutlinedTextField(
                        value = city,
                        onValueChange = { city = it },
                        label = { Text("Місто / Населений пункт") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = cityExpanded) },
                        modifier = Modifier
                            .menuAnchor()
                            .fillMaxWidth()
                            .semantics { contentDescription = "Місто або населений пункт" }
                    )
                    if (cities.isNotEmpty()) {
                        ExposedDropdownMenu(
                            expanded = cityExpanded,
                            onDismissRequest = { cityExpanded = false }
                        ) {
                            cities.forEach { c ->
                                DropdownMenuItem(
                                    text = { Text(c.name) },
                                    onClick = {
                                        city = c.name
                                        cityExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                ExposedDropdownMenuBox(
                    expanded = streetExpanded,
                    onExpandedChange = { streetExpanded = !streetExpanded }
                ) {
                    OutlinedTextField(
                        value = street,
                        onValueChange = { street = it },
                        label = { Text("Вулиця") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = streetExpanded) },
                        modifier = Modifier
                            .menuAnchor()
                            .fillMaxWidth()
                            .semantics { contentDescription = "Назва вулиці" }
                    )
                    if (availableStreets.isNotEmpty()) {
                        ExposedDropdownMenu(
                            expanded = streetExpanded,
                            onDismissRequest = { streetExpanded = false }
                        ) {
                            availableStreets.forEach { s ->
                                DropdownMenuItem(
                                    text = { Text(s.name) },
                                    onClick = {
                                        street = s.name
                                        streetExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = house,
                    onValueChange = { house = it },
                    label = { Text("Номер будинку") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "Номер будинку" }
                )

                Spacer(modifier = Modifier.height(4.dp))

                ExposedDropdownMenuBox(
                    expanded = queueExpanded,
                    onExpandedChange = { queueExpanded = !queueExpanded }
                ) {
                    OutlinedTextField(
                        value = queue,
                        onValueChange = { },
                        readOnly = true,
                        label = { Text("Черга та підчерга (за потреби вручну)") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = queueExpanded) },
                        modifier = Modifier
                            .menuAnchor()
                            .fillMaxWidth()
                            .semantics { contentDescription = "Вибір черги та підчерги відключень" }
                    )
                    ExposedDropdownMenu(
                        expanded = queueExpanded,
                        onDismissRequest = { queueExpanded = false }
                    ) {
                        allQueues.forEach { q ->
                            DropdownMenuItem(
                                text = { Text("Черга $q") },
                                onClick = {
                                    queue = q
                                    queueExpanded = false
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(city, street, house, queue) },
                modifier = Modifier.semantics { contentDescription = "Зберегти адресу та чергу" }
            ) {
                Text("Зберегти")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Скасувати")
            }
        }
    )
}

@Composable
fun UpdateAvailableDialog(
    release: ReleaseInfo,
    onDismiss: () -> Unit,
    onInstall: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Доступне оновлення ${release.versionName}",
                modifier = Modifier.semantics { heading() }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Знайдено нову версію на GitHub Releases. Бажаєте завантажити та встановити APK?")
                if (release.releaseNotes.isNotBlank()) {
                    Text(
                        text = release.releaseNotes,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onInstall,
                    enabled = release.apkDownloadUrl != null,
                    modifier = Modifier.semantics { contentDescription = "Завантажити та встановити оновлення" }
                ) {
                    Text("Оновити")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Пізніше")
            }
        }
    )
}
