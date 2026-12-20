package com.averyanov.svitloonline

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.core.content.ContextCompat
import com.averyanov.svitloonline.ui.GeminiApiKeyDialog
import com.averyanov.svitloonline.ui.MainScreen
import com.averyanov.svitloonline.ui.MainViewModel
import com.averyanov.svitloonline.ui.ManualAddressDialog
import com.averyanov.svitloonline.ui.OnboardingPermissionsDialog
import com.averyanov.svitloonline.ui.SettingsScreen
import com.averyanov.svitloonline.ui.UpdateAvailableDialog

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                SvitloOnlineApp(viewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SvitloOnlineApp(viewModel: MainViewModel) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedTab by remember { mutableIntStateOf(0) }
    var showManualAddressDialog by remember { mutableStateOf(false) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            viewModel.detectAddressByGps()
        } else {
            // Якщо користувач не дав дозволи — відкриваємо ручне введення адреси
            showManualAddressDialog = true
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissStatusMessage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Світло-Онлайн") }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Bolt, contentDescription = null) },
                    label = { Text("Графік") },
                    modifier = Modifier.semantics { contentDescription = "Вкладка графіка відключень" }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                    label = { Text("Налаштування") },
                    modifier = Modifier.semantics { contentDescription = "Вкладка налаштувань" }
                )
            }
        }
    ) { innerPadding ->
        if (selectedTab == 0) {
            MainScreen(
                state = state,
                onFindAddressClick = {
                    val fine = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED
                    val coarse = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED
                    if (fine || coarse) {
                        viewModel.detectAddressByGps()
                    } else {
                        locationPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }
                },
                onManualAddressClick = { showManualAddressDialog = true },
                onSpeakClick = { viewModel.speakCurrentStatus() },
                onRefreshClick = { viewModel.refreshSchedule() },
                onDismissShiftWarning = { viewModel.dismissShiftWarning() },
                onOpenGeminiDialog = { viewModel.openGeminiKeyDialog(true) },
                modifier = Modifier.padding(innerPadding)
            )
        } else {
            SettingsScreen(
                state = state,
                onUpdateSettings = { viewModel.updateSettings(it) },
                onTestNotification = { viewModel.testNotificationAlert() },
                onOpenGeminiKeyDialog = { viewModel.openGeminiKeyDialog(true) },
                onCheckUpdates = { viewModel.checkForAppUpdate() },
                modifier = Modifier.padding(innerPadding)
            )
        }
    }

    if (!state.settings.onboardingCompleted) {
        OnboardingPermissionsDialog(
            onRequestNotifications = {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            },
            onRequestBatteryOptimization = {
                val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
                if (!pm.isIgnoringBatteryOptimizations(context.packageName)) {
                    val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                        data = Uri.parse("package:${context.packageName}")
                    }
                    context.startActivity(intent)
                }
            },
            onRequestExactAlarms = {
                val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                if (!am.canScheduleExactAlarms()) {
                    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                        data = Uri.parse("package:${context.packageName}")
                    }
                    context.startActivity(intent)
                }
            },
            onComplete = {
                viewModel.updateSettings { it.copy(onboardingCompleted = true) }
            }
        )
    }

    if (showManualAddressDialog) {
        ManualAddressDialog(
            cities = state.cachedState.payload?.cities.orEmpty(),
            initialCity = state.settings.city,
            initialStreet = state.settings.street,
            initialHouse = state.settings.house,
            initialQueue = state.settings.queue,
            onDismiss = { showManualAddressDialog = false },
            onConfirm = { city, street, house, queue ->
                viewModel.applyManualAddress(city, street, house, queue)
                showManualAddressDialog = false
            }
        )
    }

    if (state.showGeminiKeyDialog) {
        GeminiApiKeyDialog(
            onDismiss = { viewModel.openGeminiKeyDialog(false) },
            onSave = { key -> viewModel.saveGeminiApiKey(key) }
        )
    }

    val release = state.releaseInfo
    if (release != null && release.isNewer) {
        UpdateAvailableDialog(
            release = release,
            onDismiss = { viewModel.clearReleasePrompt() },
            onInstall = {
                viewModel.downloadAndInstallUpdate()
                viewModel.clearReleasePrompt()
            }
        )
    }
}
