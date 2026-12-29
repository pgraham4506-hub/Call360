package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddReaction
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.AddReaction
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.telecom.CarrierCallNotifier
import com.example.ui.screens.CallsScreen
import com.example.ui.screens.CamerasScreen
import com.example.ui.screens.LiveStudioScreen
import com.example.ui.screens.ProtocolScreen
import com.example.ui.screens.SplashSupportScreen
import com.example.ui.screens.StickersScreen
import com.example.ui.theme.SphereCastTheme
import com.example.viewmodel.SphereCastViewModel

enum class StudioDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    LIVE("live", "Live", Icons.Filled.Videocam, Icons.Outlined.Videocam),
    CAMERAS("cameras", "Cameras", Icons.Filled.CameraAlt, Icons.Outlined.CameraAlt),
    CALLS("calls", "Calls", Icons.Filled.Call, Icons.Outlined.Call),
    STICKERS("stickers", "Stickers", Icons.Filled.AddReaction, Icons.Outlined.AddReaction),
    PROTOCOL("protocol", "Protocol", Icons.Filled.Hub, Icons.Outlined.Hub),
}

class MainActivity : ComponentActivity() {

    private val viewModel: SphereCastViewModel by viewModels {
        val app = application as SphereCastApp
        SphereCastViewModel.factory(app.container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        handleCarrierIntent(intent)
        setContent {
            SphereCastTheme {
                SphereCastRoot(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleCarrierIntent(intent)
    }

    private fun handleCarrierIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(CarrierCallNotifier.EXTRA_FROM_CARRIER_CALL, false) == true) {
            val callerName = intent.getStringExtra(CarrierCallNotifier.EXTRA_CALLER_NAME).orEmpty()
            val phoneNumber = intent.getStringExtra(CarrierCallNotifier.EXTRA_CALLER_NUMBER).orEmpty()
            val autoAnswer = intent.getBooleanExtra(CarrierCallNotifier.EXTRA_AUTO_ANSWER_360, false)
            viewModel.handleIncomingCarrierCall(callerName, phoneNumber, autoAnswer)
            intent.removeExtra(CarrierCallNotifier.EXTRA_FROM_CARRIER_CALL)
        }
    }
}

@Composable
private fun SphereCastRoot(viewModel: SphereCastViewModel) {
    val liveState by viewModel.liveState.collectAsStateWithLifecycle()
    val cameras by viewModel.cameras.collectAsStateWithLifecycle()
    val stickers by viewModel.stickers.collectAsStateWithLifecycle()
    val pinnedStickers by viewModel.pinnedStickers.collectAsStateWithLifecycle()
    val callRecords by viewModel.callRecords.collectAsStateWithLifecycle()
    val supportLinks by viewModel.supportLinks.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val discoveredDevices by viewModel.discoveredLanDevices.collectAsStateWithLifecycle()
    val isScanningLan by viewModel.isScanningLan.collectAsStateWithLifecycle()
    val lanStatusText by viewModel.lanStatusText.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(StudioDestination.LIVE) }
    var splashDismissed by rememberSaveable { mutableStateOf(false) }
    var forceShowSplash by rememberSaveable { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(liveState.toastMessage) {
        val message = liveState.toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearToast()
    }

    LaunchedEffect(liveState.incomingCall?.isCarrierCall) {
        if (liveState.incomingCall?.isCarrierCall == true) {
            splashDismissed = true
            forceShowSplash = false
            currentTab = StudioDestination.LIVE
        }
    }

    val showingSplash = forceShowSplash || (!splashDismissed && settings.showSplashOnLaunch)

    if (currentTab != StudioDestination.LIVE && !showingSplash) {
        BackHandler { currentTab = StudioDestination.LIVE }
    }
    if (forceShowSplash) {
        BackHandler { forceShowSplash = false }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!useNavRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            tonalElevation = 4.dp,
                            windowInsets = WindowInsets.navigationBars,
                        ) {
                            StudioDestination.entries.forEach { dest ->
                                val selected = currentTab == dest
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentTab = dest },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label,
                                        )
                                    },
                                    label = { Text(dest.label, style = MaterialTheme.typography.labelSmall) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                    modifier = Modifier.testTag("nav_${dest.route}"),
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding),
                ) {
                    if (useNavRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            windowInsets = WindowInsets.navigationBars,
                        ) {
                            StudioDestination.entries.forEach { dest ->
                                val selected = currentTab == dest
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentTab = dest },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label,
                                        )
                                    },
                                    label = { Text(dest.label) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        when (currentTab) {
                            StudioDestination.LIVE -> LiveStudioScreen(
                                liveState = liveState,
                                settings = settings,
                                stickers = stickers,
                                pinnedStickers = pinnedStickers,
                                onOrientationChange = viewModel::updateOrientation,
                                onResetOrientation = viewModel::resetOrientation,
                                onToggleGyro = viewModel::toggleGyro,
                                onToggleGrid = viewModel::toggleGridOverlay,
                                onToggle3dSphere = viewModel::toggle3dSphereMode,
                                onToggleWebServer = viewModel::toggleWebViewerServer,
                                onToggleMic = viewModel::toggleMic,
                                onToggleRecord = viewModel::toggleRecording,
                                onPreviewIncomingCall = { viewModel.previewIncomingCall() },
                                onAnswerIncomingCall = viewModel::answerIncomingCallWith360,
                                onDeclineIncomingCall = viewModel::declineIncomingCall,
                                onEndCall = viewModel::endCall,
                                onPinSticker = viewModel::pinStickerAtCurrentView,
                                onReactSticker = viewModel::reactToPinnedSticker,
                                onRemovePinnedSticker = viewModel::removePinnedSticker,
                                onRotateE2eeKey = viewModel::rotateE2eeKey,
                                onRunCryptoTest = viewModel::runCryptoSelfTest,
                                onOpenSplash = { forceShowSplash = true },
                                onOpenCameras = { currentTab = StudioDestination.CAMERAS },
                                onOpenCalls = { currentTab = StudioDestination.CALLS },
                                onNotify = viewModel::showToast,
                            )

                            StudioDestination.CAMERAS -> CamerasScreen(
                                liveState = liveState,
                                cameras = cameras,
                                discoveredDevices = discoveredDevices,
                                isScanning = isScanningLan,
                                lanStatusText = lanStatusText,
                                onStartScan = viewModel::startLanScan,
                                onStopScan = viewModel::stopLanScan,
                                onConnectCamera = viewModel::connectCamera,
                                onDisconnectCamera = viewModel::disconnectCamera,
                                onAddCamera = viewModel::addOrSaveCamera,
                                onDeleteCamera = viewModel::deleteCamera,
                                onRefreshWifi = viewModel::refreshWifiStatus,
                            )

                            StudioDestination.CALLS -> CallsScreen(
                                liveState = liveState,
                                settings = settings,
                                callRecords = callRecords,
                                onAddParticipant = viewModel::addParticipant,
                                onToggleMute = viewModel::toggleParticipantMute,
                                onToggleReactions = viewModel::toggleParticipantReactions,
                                onToggleSpotlight = viewModel::toggleParticipantSpotlight,
                                onRemoveParticipant = viewModel::removeParticipant,
                                onStart360Call = viewModel::startOutgoing360Call,
                                onPreviewIncomingCall = { viewModel.previewIncomingCall() },
                                onToggleWebServer = viewModel::toggleWebViewerServer,
                                onConnectRelay = viewModel::connectRelay,
                                onDisconnectRelay = viewModel::disconnectRelay,
                                onToggleCarrierIntercept = viewModel::setCarrierInterceptEnabled,
                                onDeleteRecord = viewModel::deleteCallRecord,
                                onGoLive = { currentTab = StudioDestination.LIVE },
                                onNotify = viewModel::showToast,
                            )

                            StudioDestination.STICKERS -> StickersScreen(
                                stickers = stickers,
                                pinnedStickers = pinnedStickers,
                                onImportPhotoSticker = viewModel::importPhotoSticker,
                                onCreateEmojiSticker = viewModel::createEmojiSticker,
                                onDeleteSticker = viewModel::deleteSticker,
                                onPinSticker = viewModel::pinStickerAtCurrentView,
                                onJumpToPinned = { viewModel.jumpToAngle(it.yawDeg, it.pitchDeg) },
                                onRemovePinned = viewModel::removePinnedSticker,
                                onClearPinned = viewModel::clearAllPinnedStickers,
                                onGoLive = { currentTab = StudioDestination.LIVE },
                            )

                            StudioDestination.PROTOCOL -> ProtocolScreen(
                                settings = settings,
                                onUpdateStreamPreset = viewModel::updateStreamPreset,
                                onRotateE2eeKey = viewModel::rotateE2eeKey,
                            )
                        }
                    }
                }
            }
        }

        // Full-bleed Creator Support ("Shout Me a Coffee") Splash Screen overlay
        AnimatedVisibility(
            visible = showingSplash,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            SplashSupportScreen(
                settings = settings,
                supportLinks = supportLinks,
                onEnterStudio = {
                    splashDismissed = true
                    forceShowSplash = false
                },
                onSaveCreatorProfile = viewModel::updateCreatorProfile,
                onSaveSupportLink = viewModel::saveSupportLink,
                onDeleteSupportLink = viewModel::deleteSupportLink,
                onNotify = viewModel::showToast,
            )
        }
    }
}
