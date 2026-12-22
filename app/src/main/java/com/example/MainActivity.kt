package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.example.alarm.RemoteRingListenerService
import com.example.data.ConnectionItem
import com.example.data.FirestoreRepository
import com.example.data.LocalAlarmStore
import com.example.data.UiState
import com.example.ui.components.FloatingGlassDock
import com.example.ui.components.FloatingGlassToast
import com.example.ui.components.GlassCard
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.MainTab
import com.example.ui.screens.AlarmScreen
import com.example.ui.screens.PeopleScreen
import com.example.ui.screens.RemoteRingScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TimerScreen
import com.example.ui.theme.LocalGlassPalette
import com.example.ui.theme.SaahTheme
import com.example.ui.theme.SuccessEmerald
import com.example.viewmodel.LocalClockViewModel
import com.example.viewmodel.SaahViewModel

private sealed interface ActiveScreen {
    data object Alarm : ActiveScreen
    data object Timer : ActiveScreen
    data object Settings : ActiveScreen
    data object People : ActiveScreen
    data class RemoteRing(val connection: ConnectionItem) : ActiveScreen
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SaahAppRoot()
        }
    }
}

@Composable
private fun SaahAppRoot() {
    val context = LocalContext.current

    val localViewModel: LocalClockViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                LocalClockViewModel(
                    localStore = LocalAlarmStore(app),
                    appContext = app.applicationContext
                )
            }
        }
    )

    val peopleViewModel: SaahViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                SaahViewModel(
                    repository = FirestoreRepository.getInstance(app),
                    localStore = LocalAlarmStore(app),
                    appContext = app.applicationContext
                )
            }
        }
    )

    // Request POST_NOTIFICATIONS on Android 13+ so Full-Screen Intent alarm notifications work reliably
    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { }
    )
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val themeMode by localViewModel.themeMode.collectAsStateWithLifecycle()
    val defaultToneId by localViewModel.defaultToneId.collectAsStateWithLifecycle()
    val volumePercent by localViewModel.volumePercent.collectAsStateWithLifecycle()
    val vibrationEnabled by localViewModel.vibrationEnabled.collectAsStateWithLifecycle()
    val previewingToneId by localViewModel.previewingToneId.collectAsStateWithLifecycle()
    val localToast by localViewModel.toastMessage.collectAsStateWithLifecycle()
    val alarmsState by localViewModel.alarmsState.collectAsStateWithLifecycle()
    val timerState by localViewModel.timerState.collectAsStateWithLifecycle()

    val currentProfile by peopleViewModel.currentProfile.collectAsStateWithLifecycle()
    val connectionsState by peopleViewModel.connectionsState.collectAsStateWithLifecycle()
    val ringsState by peopleViewModel.ringsState.collectAsStateWithLifecycle()
    val searchState by peopleViewModel.searchState.collectAsStateWithLifecycle()
    val authError by peopleViewModel.authError.collectAsStateWithLifecycle()
    val seenDismissedCount by peopleViewModel.seenDismissedCount.collectAsStateWithLifecycle()
    val dismissBanner by peopleViewModel.inAppDismissBanner.collectAsStateWithLifecycle()
    val peopleToast by peopleViewModel.toastMessage.collectAsStateWithLifecycle()

    val activeToast = peopleToast ?: localToast
    val currentUserId = currentProfile?.uid.orEmpty()

    var activeScreen by remember { mutableStateOf<ActiveScreen>(ActiveScreen.Alarm) }

    // Request Battery Optimizations exception and start listener if signed in
    LaunchedEffect(currentProfile?.uid) {
        if (currentProfile?.uid != null) {
            RemoteRingListenerService.start(context)
            
            val pm = context.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager
            if (!pm.isIgnoringBatteryOptimizations(context.packageName)) {
                try {
                    val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                        data = Uri.parse("package:${context.packageName}")
                    }
                    context.startActivity(intent)
                } catch (e: Exception) {}
            }
        } else {
            RemoteRingListenerService.stop(context)
        }
    }

    val selectedDockTab = when (activeScreen) {
        ActiveScreen.Alarm -> MainTab.ALARM
        ActiveScreen.Timer -> MainTab.TIMER
        ActiveScreen.Settings, ActiveScreen.People, is ActiveScreen.RemoteRing -> MainTab.SETTINGS
    }

    val allConnections = (connectionsState as? UiState.Success)?.data ?: emptyList()
    val allRings = (ringsState as? UiState.Success)?.data ?: emptyList()

    val dismissedSentCount = remember(allRings, currentUserId) {
        if (currentUserId.isBlank()) 0
        else allRings.count { it.fromUid == currentUserId && it.status == "dismissed" }
    }
    val hasIncomingReq = remember(allConnections, currentUserId) {
        if (currentUserId.isBlank()) false
        else allConnections.any { it.toUid == currentUserId && it.status == "pending" }
    }
    val hasPeopleBadge = currentProfile != null && (dismissedSentCount > seenDismissedCount || hasIncomingReq)

    SaahTheme(themeMode = themeMode) {
        val glass = LocalGlassPalette.current

        Box(modifier = Modifier.fillMaxSize()) {
            LiquidGlassBackdrop()

            Crossfade(
                targetState = activeScreen,
                animationSpec = tween(220),
                label = "screenCrossfade"
            ) { screen ->
                when (screen) {
                    ActiveScreen.Alarm -> AlarmScreen(
                        alarmsState = alarmsState,
                        previewingToneId = previewingToneId,
                        onSaveAlarm = localViewModel::saveAlarm,
                        onToggleAlarm = localViewModel::toggleAlarm,
                        onDeleteAlarm = localViewModel::deleteAlarm,
                        onToggleTonePreview = localViewModel::toggleTonePreview,
                        onStopTonePreview = localViewModel::stopTonePreview
                    )

                    ActiveScreen.Timer -> TimerScreen(
                        timerState = timerState,
                        onSelectPreset = localViewModel::setTimerPreset,
                        onUpdateInputs = localViewModel::updateTimerInputs,
                        onToggleTimer = localViewModel::toggleTimer,
                        onResetTimer = localViewModel::resetTimer
                    )

                    ActiveScreen.Settings -> SettingsScreen(
                        themeMode = themeMode,
                        defaultToneId = defaultToneId,
                        volumePercent = volumePercent,
                        vibrationEnabled = vibrationEnabled,
                        previewingToneId = previewingToneId,
                        isAccountSignedIn = currentProfile != null,
                        myUsername = currentProfile?.username,
                        hasPeopleBadge = hasPeopleBadge,
                        onSelectTheme = localViewModel::setThemeMode,
                        onSelectDefaultTone = localViewModel::setDefaultTone,
                        onVolumeChange = localViewModel::setVolumePercent,
                        onToggleVibration = localViewModel::setVibrationEnabled,
                        onToggleTonePreview = localViewModel::toggleTonePreview,
                        onStopTonePreview = localViewModel::stopTonePreview,
                        onPreviewDisguisedAlarm = localViewModel::previewDisguisedAlarmScreen,
                        onOpenPeople = { activeScreen = ActiveScreen.People },
                        onSignOut = {
                            localViewModel.stopTonePreview()
                            peopleViewModel.signOut()
                        }
                    )

                    ActiveScreen.People -> PeopleScreen(
                        currentProfile = currentProfile,
                        connectionsState = connectionsState,
                        ringsState = ringsState,
                        searchState = searchState,
                        authError = authError,
                        seenDismissedCount = seenDismissedCount,
                        onBack = { activeScreen = ActiveScreen.Settings },
                        onRegister = peopleViewModel::registerAccount,
                        onLogin = peopleViewModel::loginAccount,
                        onSignOut = peopleViewModel::signOut,
                        onClearAuthError = peopleViewModel::clearAuthError,
                        onSearchQueryChange = peopleViewModel::updateSearchQuery,
                        onExecuteSearch = peopleViewModel::searchUserExact,
                        onSendRequest = peopleViewModel::sendConnectionRequest,
                        onRespondRequest = peopleViewModel::respondToConnection,
                        onRemoveConnection = peopleViewModel::removeConnection,
                        onOpenRemoteRing = { conn -> activeScreen = ActiveScreen.RemoteRing(conn) },
                        onMarkActivitySeen = peopleViewModel::markActivitySeen,
                        onShowToast = localViewModel::showToast
                    )

                    is ActiveScreen.RemoteRing -> RemoteRingScreen(
                        currentUserId = currentUserId,
                        connection = screen.connection,
                        rings = allRings,
                        onBack = { activeScreen = ActiveScreen.People },
                        onSendRing = { peopleViewModel.sendRemoteRing(screen.connection) },
                        onPreviewDisguisedAlarm = localViewModel::previewDisguisedAlarmScreen
                    )
                }
            }

            // Floating Liquid Glass Bottom Dock (Strictly 3 Tabs: المنبّه، المؤقت، الإعدادات)
            FloatingGlassDock(
                selectedTab = selectedDockTab,
                onTabSelected = { tab ->
                    localViewModel.stopTonePreview()
                    activeScreen = when (tab) {
                        MainTab.ALARM -> ActiveScreen.Alarm
                        MainTab.TIMER -> ActiveScreen.Timer
                        MainTab.SETTINGS -> ActiveScreen.Settings
                    }
                },
                modifier = Modifier.align(Alignment.BottomCenter)
            )

            // Instant In-App Dismissal Confirmation Banner (strictly inside app, NEVER system tray)
            AnimatedVisibility(
                visible = !dismissBanner.isNullOrBlank(),
                enter = fadeIn(tween(220)) + slideInVertically { -it },
                exit = fadeOut(tween(220)) + slideOutVertically { -it },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 10.dp, start = 18.dp, end = 18.dp)
            ) {
                GlassCard(
                    cornerRadius = 999.dp,
                    strong = true,
                    borderColorOverride = SuccessEmerald.copy(alpha = 0.65f),
                    modifier = Modifier
                        .widthIn(max = 400.dp)
                        .testTag("in_app_dismiss_banner")
                        .clickable { peopleViewModel.dismissInAppBanner() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "تأكيد إيقاف المنبّه",
                            tint = SuccessEmerald,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = dismissBanner.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = glass.textPrimary
                        )
                    }
                }
            }

            // Subtle Floating Toast
            FloatingGlassToast(
                message = activeToast,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }
}
