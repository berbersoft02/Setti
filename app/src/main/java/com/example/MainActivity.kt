package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.UserSettings
import com.example.data.WaterLog
import com.example.ui.components.DrinkScreeniOS
import com.example.ui.components.HistoryScreen
import com.example.ui.components.OnboardingScreenNew
import com.example.ui.components.ReminderDialog
import com.example.ui.components.SettiBottomNavBar
import com.example.ui.components.SettiHeader
import com.example.ui.components.SettingsScreen
import com.example.ui.theme.SettiFlowTheme
import com.example.viewmodel.WaterViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SettiFlowTheme {
                SettiFlowApp()
            }
        }
    }
}

@Composable
fun SettiFlowApp(viewModel: WaterViewModel = viewModel()) {
    val context = LocalContext.current
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val userSettings by viewModel.userSettings.collectAsStateWithLifecycle()
    val todayLogs by viewModel.todayLogs.collectAsStateWithLifecycle()
    val allLogs by viewModel.allLogs.collectAsStateWithLifecycle()
    val showReminderDialog by viewModel.showReminderDialog.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(toastMessage) {
        toastMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.clearToast()
        }
    }

    // Request notification permission once on launch (Android 13+).
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Permission state is checked again before posting notifications. */ }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    SettiFlowScaffold(
        activeTab = activeTab,
        userSettings = userSettings,
        todayLogs = todayLogs,
        allLogs = allLogs,
        showReminderDialog = showReminderDialog,
        snackbarHostState = snackbarHostState,
        onTabSelected = { viewModel.setActiveTab(it) },
        onDrinkWater = { amount -> viewModel.drinkWater(amount) },
        onUndoLast = { id -> viewModel.removeLog(id) },
        onSaveSettings = { settings ->
            viewModel.updateSettings(settings)
            viewModel.setActiveTab(0)
        },
        onOpenReminder = { viewModel.openReminderDialog() },
        onConfirmReminderDrink = { viewModel.confirmReminderDrink() },
        onSnoozeReminder = { viewModel.snoozeReminder() },
        onCloseReminderDialog = { viewModel.closeReminderDialog() },
        onFinishOnboarding = { settings -> viewModel.finishOnboarding(settings) }
    )
}

@Composable
fun SettiFlowScaffold(
    activeTab: Int,
    userSettings: UserSettings,
    todayLogs: List<WaterLog>,
    allLogs: List<WaterLog>,
    showReminderDialog: Boolean,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onTabSelected: (Int) -> Unit,
    onDrinkWater: (Int) -> Unit,
    onUndoLast: (Int) -> Unit,
    onSaveSettings: (UserSettings) -> Unit,
    onOpenReminder: () -> Unit,
    onConfirmReminderDrink: () -> Unit,
    onSnoozeReminder: () -> Unit,
    onCloseReminderDialog: () -> Unit,
    onFinishOnboarding: (UserSettings) -> Unit
) {
    if (!userSettings.onboardingCompleted) {
        OnboardingScreenNew(onComplete = onFinishOnboarding)
        return
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            if (activeTab != 0) {
                SettiHeader(
                    activeTab = activeTab,
                    onTabSelected = onTabSelected,
                    onOpenReminder = onOpenReminder
                )
            }
        },
        bottomBar = {
            SettiBottomNavBar(
                selectedTab = activeTab,
                onTabSelected = onTabSelected
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (activeTab) {
                0 -> DrinkScreeniOS(
                    userSettings = userSettings,
                    todayLogs = todayLogs,
                    onDrinkWater = onDrinkWater,
                    onUndoLast = onUndoLast
                )
                1 -> HistoryScreen(
                    userSettings = userSettings,
                    allLogs = allLogs,
                    onDeleteLog = onUndoLast,
                    onAddCustomLog = onDrinkWater
                )
                else -> SettingsScreen(
                    userSettings = userSettings,
                    onSaveSettings = onSaveSettings
                )
            }
        }
    }

    if (showReminderDialog) {
        ReminderDialog(
            userName = userSettings.userName,
            onConfirmDrink = onConfirmReminderDrink,
            onSnooze = onSnoozeReminder,
            onDismiss = onCloseReminderDialog
        )
    }
}
