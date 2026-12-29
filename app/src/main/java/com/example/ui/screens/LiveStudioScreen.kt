package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddReaction
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PhoneCallback
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.PinnedStickerEntity
import com.example.data.StickerEntity
import com.example.data.StudioSettings
import com.example.network.RelayConnectionState
import com.example.telecom.CarrierCallHelper
import com.example.telecom.CarrierCallNotifier
import com.example.ui.components.SphereViewport
import com.example.ui.theme.CoffeeAmber
import com.example.ui.theme.SignalCoral
import com.example.ui.theme.VerifiedEmerald
import com.example.viewmodel.IncomingCallPreview
import com.example.viewmodel.LiveStreamUiState
import com.example.viewmodel.formatSeconds
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveStudioScreen(
    liveState: LiveStreamUiState,
    settings: StudioSettings,
    stickers: List<StickerEntity>,
    pinnedStickers: List<PinnedStickerEntity>,
    onOrientationChange: (Float, Float, Float) -> Unit,
    onResetOrientation: () -> Unit,
    onToggleGyro: () -> Unit,
    onToggleGrid: () -> Unit,
    onToggle3dSphere: () -> Unit,
    onToggleWebServer: () -> Unit,
    onToggleMic: () -> Unit,
    onToggleRecord: () -> Unit,
    onPreviewIncomingCall: () -> Unit,
    onAnswerIncomingCall: () -> Unit,
    onDeclineIncomingCall: () -> Unit,
    onEndCall: () -> Unit,
    onPinSticker: (StickerEntity) -> Unit,
    onReactSticker: (PinnedStickerEntity) -> Unit,
    onRemovePinnedSticker: (Long) -> Unit,
    onRotateE2eeKey: () -> Unit,
    onRunCryptoTest: () -> Unit,
    onOpenSplash: () -> Unit,
    onOpenCameras: () -> Unit,
    onOpenCalls: () -> Unit,
    onNotify: (String) -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current

    var showStickerDrawer by remember { mutableStateOf(false) }
    var showE2eeSheet by remember { mutableStateOf(false) }
    var showWebServerSheet by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            onToggleMic()
        } else {
            onNotify("Microphone permission denied — audio muted")
        }
    }

    val shareInvite: () -> Unit = {
        val shareText = buildString {
            appendLine("Join my live 360° Call 360 video stream!")
            appendLine("Mode: ${settings.preferredResolution} • ${settings.preferredFps}fps • OFQ/1.0")
            appendLine("E2EE Fingerprint: ${settings.e2eeFingerprint}")
            appendLine("Look around freely in web or mobile view.")
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Call 360 360° Live Stream Invite")
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Share 360° Stream"))
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Full-bleed interactive 360° spherical viewport
        SphereViewport(
            modifier = Modifier.fillMaxSize(),
            yawDeg = liveState.yawDeg,
            pitchDeg = liveState.pitchDeg,
            fovDeg = liveState.fovDeg,
            gyroEnabled = liveState.gyroEnabled,
            showGridOverlay = liveState.showGridOverlay,
            useGl3dSphere = liveState.useGl3dSphere,
            liveCameraBitmap = liveState.liveCameraFrame,
            pinnedStickers = pinnedStickers,
            onOrientationChange = onOrientationChange,
            onResetOrientation = onResetOrientation,
            onStickerReact = { sticker ->
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onReactSticker(sticker)
            },
            onStickerLongPress = { onRemovePinnedSticker(it.id) },
        )

        // Top Floating Broadcast HUD
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Camera / Live Status Pill
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.80f),
                    border = BorderStroke(
                        1.dp,
                        when {
                            liveState.isRecording || liveState.isInCall -> SignalCoral.copy(alpha = 0.8f)
                            liveState.connectedCamera != null -> VerifiedEmerald.copy(alpha = 0.75f)
                            else -> MaterialTheme.colorScheme.outline
                        },
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { onOpenCameras() }
                        .testTag("live_status_pill"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        liveState.isRecording -> SignalCoral
                                        liveState.isInCall -> SignalCoral
                                        liveState.connectedCamera != null -> VerifiedEmerald
                                        else -> CoffeeAmber
                                    },
                                ),
                        )
                        Spacer(Modifier.width(7.dp))
                        val statusLabel = when {
                            liveState.isRecording -> "REC ${formatSeconds(liveState.recordElapsedSec)}"
                            liveState.isInCall -> "CALL ${formatSeconds(liveState.callElapsedSec)}"
                            liveState.connectedCamera != null -> liveState.connectedCamera.cameraBrand.displayName.uppercase()
                            else -> "PREVIEW 360°"
                        }
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    // E2EE Shield pill
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.80f),
                        border = BorderStroke(1.dp, VerifiedEmerald.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { showE2eeSheet = true }
                            .testTag("e2ee_shield_button"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = "End-to-end encryption details",
                                tint = VerifiedEmerald,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "E2EE",
                                style = MaterialTheme.typography.labelMedium,
                                color = VerifiedEmerald,
                            )
                        }
                    }

                    // Coffee Splash quick icon
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.80f),
                        border = BorderStroke(1.dp, CoffeeAmber.copy(alpha = 0.55f)),
                    ) {
                        IconButton(
                            onClick = onOpenSplash,
                            modifier = Modifier.testTag("open_coffee_splash_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Coffee,
                                contentDescription = "Open creator coffee support page",
                                tint = CoffeeAmber,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            // Secondary telemetry chip row (yaw/pitch/FOV + resolution target)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.68f),
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Icon(
                            Icons.Default.Explore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "YAW ${liveState.yawDeg.roundToInt()}°  PIT ${liveState.pitchDeg.roundToInt()}°  FOV ${liveState.fovDeg.roundToInt()}°",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.68f),
                    border = BorderStroke(
                        0.5.dp,
                        if (liveState.isWebServerRunning) VerifiedEmerald.copy(alpha = 0.7f)
                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showWebServerSheet = true }
                        .testTag("web_viewer_pill"),
                ) {
                    val badgeText = when {
                        liveState.relayState is RelayConnectionState.Connected -> {
                            val r = liveState.relayState
                            "WSS ${r.roomCode} • ${r.rttMs}ms"
                        }
                        liveState.measuredFps > 0.1f -> "${"%.1f".format(liveState.measuredFps)}fps • ${"%.1f".format(liveState.measuredMbps)}Mbps"
                        liveState.isWebServerRunning -> "WEB LIVE • ${liveState.webViewerCount}"
                        else -> "${settings.preferredResolution}•${settings.preferredFps}  ${settings.preferredCodec}"
                    }
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (liveState.isWebServerRunning || liveState.relayState is RelayConnectionState.Connected) VerifiedEmerald else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    )
                }
            }

            // Subtle honest badge when no real camera is linked on LAN
            if (liveState.connectedCamera == null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                    border = BorderStroke(0.5.dp, CoffeeAmber.copy(alpha = 0.45f)),
                    modifier = Modifier.clickable { onOpenCameras() },
                ) {
                    Text(
                        text = "No camera paired — drag to explore 360° preview • Tap to link WLAN camera",
                        style = MaterialTheme.typography.labelSmall,
                        color = CoffeeAmber,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }

        // Right-side optical quick tools rail
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OpticalSideButton(
                icon = Icons.Default.ScreenRotation,
                contentDescription = "Toggle gyroscope head tracking",
                active = liveState.gyroEnabled,
                onClick = onToggleGyro,
                tag = "gyro_toggle_button",
            )
            OpticalSideButton(
                icon = Icons.Default.GridOn,
                contentDescription = "Toggle 4x6 viewport tile grid",
                active = liveState.showGridOverlay,
                onClick = onToggleGrid,
                tag = "grid_toggle_button",
            )
            Surface(
                shape = CircleShape,
                color = if (liveState.useGl3dSphere) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f)
                else MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                border = BorderStroke(
                    1.dp,
                    if (liveState.useGl3dSphere) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                ),
            ) {
                IconButton(
                    onClick = onToggle3dSphere,
                    modifier = Modifier.testTag("toggle_3d_sphere_button"),
                ) {
                    Text(
                        text = if (liveState.useGl3dSphere) "3D" else "2D",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (liveState.useGl3dSphere) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            OpticalSideButton(
                icon = Icons.Default.CenterFocusStrong,
                contentDescription = "Reset 360 camera view",
                active = false,
                onClick = onResetOrientation,
                tag = "reset_fov_button",
            )
            OpticalSideButton(
                icon = Icons.Default.Group,
                contentDescription = "Manage call viewers",
                active = liveState.participants.size > 1,
                badgeCount = if (liveState.participants.size > 1) liveState.participants.size else null,
                onClick = onOpenCalls,
                tag = "open_viewers_button",
            )
        }

        // Bottom Studio Control Dock + Quick Sticker Tray
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AnimatedVisibility(
                visible = showStickerDrawer,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Pin Sticker at ${liveState.yawDeg.roundToInt()}°, ${liveState.pitchDeg.roundToInt()}°",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            TextButton(onClick = { showStickerDrawer = false }) {
                                Text("Close")
                            }
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            stickers.forEach { sticker ->
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onPinSticker(sticker)
                                            showStickerDrawer = false
                                        },
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    ) {
                                        val file = sticker.imagePath?.let { File(it) }
                                        if (file != null && file.exists()) {
                                            AsyncImage(
                                                model = file,
                                                contentDescription = sticker.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.size(34.dp).clip(CircleShape),
                                            )
                                        } else {
                                            Text(sticker.emoji, fontSize = 24.sp)
                                        }
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = sticker.name.take(10),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Primary Floating Action Dock
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                tonalElevation = 8.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DockControlButton(
                        icon = if (liveState.isMicMuted) Icons.Default.MicOff else Icons.Default.Mic,
                        label = if (liveState.isMicMuted) "Muted" else "Mic",
                        container = if (liveState.isMicMuted) SignalCoral.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                        tint = if (liveState.isMicMuted) SignalCoral else MaterialTheme.colorScheme.onSurface,
                        tag = "mic_toggle_button",
                        onClick = {
                            if (liveState.isMicMuted) {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            } else {
                                onToggleMic()
                            }
                        },
                    )

                    DockControlButton(
                        icon = if (liveState.isRecording) Icons.Default.Stop else Icons.Default.FiberManualRecord,
                        label = if (liveState.isRecording) "Stop" else "Rec",
                        container = if (liveState.isRecording) SignalCoral else MaterialTheme.colorScheme.surfaceContainerHigh,
                        tint = if (liveState.isRecording) Color.White else SignalCoral,
                        tag = "record_toggle_button",
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onToggleRecord()
                        },
                    )

                    // Center hero action: Preview incoming 360° call or End active call
                    Surface(
                        shape = CircleShape,
                        color = if (liveState.isInCall) SignalCoral else MaterialTheme.colorScheme.primary,
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (liveState.isInCall) onEndCall() else onPreviewIncomingCall()
                            }
                            .testTag("primary_call_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (liveState.isInCall) Icons.Default.CallEnd else Icons.Default.Call,
                                contentDescription = if (liveState.isInCall) "End 360 call" else "Preview incoming 360 call",
                                tint = if (liveState.isInCall) Color.White else MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }

                    DockControlButton(
                        icon = Icons.Default.AddReaction,
                        label = "Stick",
                        container = if (showStickerDrawer) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        tint = if (showStickerDrawer) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        tag = "drop_sticker_button",
                        onClick = { showStickerDrawer = !showStickerDrawer },
                    )

                    DockControlButton(
                        icon = Icons.Default.Share,
                        label = "Share",
                        container = MaterialTheme.colorScheme.surfaceContainerHigh,
                        tint = MaterialTheme.colorScheme.onSurface,
                        tag = "share_stream_button",
                        onClick = shareInvite,
                    )
                }
            }
        }
    }

    // Incoming 360° Call Intercept Sheet
    liveState.incomingCall?.let { incoming ->
        IncomingCallSheet(
            incoming = incoming,
            cameraLabel = liveState.connectedCamera?.name ?: "360° Preview Sphere",
            onAnswer360 = {
                if (incoming.isCarrierCall) {
                    val accepted = CarrierCallHelper.tryAcceptCarrierCall(context)
                    CarrierCallNotifier.dismiss(context)
                    if (!accepted) {
                        onNotify("360° stream launched — grant Answer Phone Calls to auto-accept carrier audio")
                    }
                }
                onAnswerIncomingCall()
            },
            onDecline = {
                if (incoming.isCarrierCall) CarrierCallNotifier.dismiss(context)
                onDeclineIncomingCall()
            },
            onOpenSystemDialer = {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${incoming.phoneNumber}")))
                }
            },
        )
    }

    // E2EE Key Fingerprint Sheet
    if (showE2eeSheet) {
        ModalBottomSheet(
            onDismissRequest = { showE2eeSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = VerifiedEmerald, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("End-to-End Encryption Active", style = MaterialTheme.typography.headlineSmall)
                }
                Text(
                    "Call 360 applies SFrame per-tile AES-128-GCM encryption with X25519 key agreement so relay servers never decrypt your 360° video.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, VerifiedEmerald.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("SESSION FINGERPRINT (EPOCH #${settings.e2eeEpoch})", style = MaterialTheme.typography.labelSmall, color = VerifiedEmerald)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = settings.e2eeFingerprint,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                liveState.lastCryptoTest?.let { test ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = if (test.verified) "✓ Verified ${test.algorithm}" else "✗ Verification Failed",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (test.verified) VerifiedEmerald else SignalCoral,
                            )
                            Text(
                                text = "64KB frame: enc ${test.encryptMicros}µs • dec ${test.decryptMicros}µs • +${test.overheadBytes}B tag/IV",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onRunCryptoTest,
                        modifier = Modifier.weight(1f).testTag("run_crypto_test_button"),
                    ) {
                        Text("Verify AES-GCM")
                    }
                    Button(
                        onClick = onRotateE2eeKey,
                        modifier = Modifier.weight(1f).testTag("rotate_e2ee_key_button"),
                    ) {
                        Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Rotate Key")
                    }
                }
            }
        }
    }

    // Embedded LAN Web Viewer Server Sheet
    if (showWebServerSheet) {
        ModalBottomSheet(
            onDismissRequest = { showWebServerSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Live Web Viewer Server (LAN)", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Stream your 360° view directly to any laptop, tablet, or phone browser on the same Wi-Fi — viewers can pan, zoom, and react with live stickers.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (liveState.isWebServerRunning) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, VerifiedEmerald.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("OPEN IN ANY BROWSER ON YOUR WI-FI", style = MaterialTheme.typography.labelSmall, color = VerifiedEmerald)
                            Text(liveState.webViewerUrl, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                            Text("Active web viewers: ${liveState.webViewerCount}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onToggleWebServer,
                        modifier = Modifier.weight(1f).testTag("toggle_web_server_button"),
                    ) {
                        Text(if (liveState.isWebServerRunning) "Stop Server" else "Start Web Server")
                    }
                    if (liveState.isWebServerRunning) {
                        OutlinedButton(
                            onClick = {
                                val url = liveState.webViewerUrl
                                runCatching {
                                    context.startActivity(
                                        Intent.createChooser(
                                            Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_TEXT, "Watch my live 360° Call 360 stream in your browser: $url")
                                            },
                                            "Share Web Viewer Link",
                                        ),
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share URL")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OpticalSideButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    badgeCount: Int? = null,
    tag: String,
    onClick: () -> Unit,
) {
    Box {
        Surface(
            shape = CircleShape,
            color = if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f)
            else MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
            border = BorderStroke(
                1.dp,
                if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
            ),
        ) {
            IconButton(
                onClick = onClick,
                modifier = Modifier.testTag(tag),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        if (badgeCount != null) {
            Surface(
                shape = CircleShape,
                color = SignalCoral,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(18.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = badgeCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun DockControlButton(
    icon: ImageVector,
    label: String,
    container: Color,
    tint: Color,
    tag: String,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            shape = CircleShape,
            color = container,
        ) {
            IconButton(
                onClick = onClick,
                modifier = Modifier.testTag(tag),
            ) {
                Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
            }
        }
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IncomingCallSheet(
    incoming: IncomingCallPreview,
    cameraLabel: String,
    onAnswer360: () -> Unit,
    onDecline: () -> Unit,
    onOpenSystemDialer: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDecline,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                modifier = Modifier.size(64.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Videocam, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
                }
            }
            Text("Incoming Call • Answer in 360°", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Text(incoming.callerName, style = MaterialTheme.typography.displaySmall)
            Text(incoming.phoneNumber, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = if (incoming.isCarrierCall) {
                        "Source: $cameraLabel • Native carrier call detected via Telecom CallScreeningService."
                    } else {
                        "Source: $cameraLabel • Preview incoming call sheet (enable Native Carrier Intercept in Calls tab for real phone calls)."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = onDecline,
                    contentPadding = PaddingValues(vertical = 14.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.CallEnd, contentDescription = null, tint = SignalCoral, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Decline", color = SignalCoral)
                }
                Button(
                    onClick = onAnswer360,
                    contentPadding = PaddingValues(vertical = 14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = VerifiedEmerald, contentColor = MaterialTheme.colorScheme.onTertiary),
                    modifier = Modifier.weight(1.3f).testTag("answer_360_call_button"),
                ) {
                    Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Answer 360°", fontWeight = FontWeight.Bold)
                }
            }
            TextButton(onClick = onOpenSystemDialer) {
                Icon(Icons.Default.PhoneCallback, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Call Back via System Dialer")
            }
        }
    }
}
