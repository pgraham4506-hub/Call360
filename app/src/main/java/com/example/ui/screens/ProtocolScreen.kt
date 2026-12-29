package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SyncAlt
import androidx.compose.material.icons.filled.Web
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.StudioSettings
import com.example.ui.theme.CoffeeAmber
import com.example.ui.theme.VerifiedEmerald

@Composable
fun ProtocolScreen(
    settings: StudioSettings,
    accountDisplayName: String?,
    accountEmail: String?,
    isCloudSyncing: Boolean,
    cloudStatusText: String,
    onBackupNow: () -> Unit,
    onSignOut: () -> Unit,
    onUpdateStreamPreset: (resolution: String, fps: Int, codec: String, tiling: Boolean, fallback: Boolean) -> Unit,
    onRotateE2eeKey: () -> Unit,
) {
    val context = LocalContext.current
    var showTechnicalDetails by remember { mutableStateOf(false) }

    // Estimate bitrate & latency budget using realistic 360° viewport-adaptive tiled encoding math
    val baseMbps = when (settings.preferredResolution) {
        "8K" -> if (settings.preferredFps == 60) 68f else 42f
        "5.7K" -> if (settings.preferredFps == 60) 40f else 26f
        else -> if (settings.preferredFps == 60) 24f else 15f
    }
    val codecFactor = when (settings.preferredCodec) {
        "AV1" -> 0.70f
        "HEVC" -> 0.85f
        else -> 1.15f
    }
    val tilingFactor = if (settings.viewportTilingEnabled) 0.42f else 1.0f
    val effectiveMbps = (baseMbps * codecFactor * tilingFactor).coerceAtLeast(4.5f)
    val savedPercent = ((1f - tilingFactor) * 100).toInt()
    val estimatedLatencyMs = when (settings.preferredCodec) {
        "AV1" -> if (settings.viewportTilingEnabled) 140 else 195
        "HEVC" -> if (settings.viewportTilingEnabled) 125 else 170
        else -> if (settings.viewportTilingEnabled) 155 else 210
    }

    val shareSpec: () -> Unit = {
        val spec = buildString {
            appendLine("Call 360 Technical Architecture — OmniFlow-QUIC (OFQ/1.0)")
            appendLine("======================================================")
            appendLine("Target Stream: ${settings.preferredResolution} @ ${settings.preferredFps}fps (${settings.preferredCodec})")
            appendLine("Viewport-Adaptive Tiling: ${if (settings.viewportTilingEnabled) "4x6 HEVC/AV1 Grid (saves ~58% bitrate)" else "Full Equirectangular"}")
            appendLine("Estimated Bitrate: ${"%.1f".format(effectiveMbps)} Mbps | Glass-to-Glass: ~${estimatedLatencyMs}ms")
            appendLine("Codec Fallback Ladder: AV1 HW -> HEVC Main10 HW -> H.264 High SW -> Adaptive MJPEG")
            appendLine("E2EE: X25519 Key Agreement + SFrame AES-128-GCM per-tile (Epoch #${settings.e2eeEpoch})")
            appendLine("Web + Mobile: WebTransport/WebCodecs/WebGPU + Android MediaCodec/GLES + iOS VideoToolbox")
        }
        runCatching {
            context.startActivity(
                Intent.createChooser(
                    Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "OmniFlow-QUIC 360° Architecture Spec")
                        putExtra(Intent.EXTRA_TEXT, spec)
                    },
                    "Share Architecture Spec",
                ),
            )
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("QUALITY & PRIVACY", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text("Stream Settings", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Pick a video quality preset and manage your private encryption key.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Account & Cloud Backup Card
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, VerifiedEmerald.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.CloudDone,
                            contentDescription = null,
                            tint = VerifiedEmerald,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Account & Cloud Backup", style = MaterialTheme.typography.titleSmall, color = VerifiedEmerald)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = accountDisplayName?.takeIf { it.isNotBlank() } ?: "Google Account",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        if (!accountEmail.isNullOrBlank()) {
                            Text(
                                text = accountEmail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = cloudStatusText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onBackupNow,
                            enabled = !isCloudSyncing,
                            modifier = Modifier.weight(1f).testTag("backup_now_button"),
                        ) {
                            if (isCloudSyncing) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(16.dp),
                                )
                            } else {
                                Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(if (isCloudSyncing) "Backing up..." else "Back Up Now")
                        }
                        OutlinedButton(
                            onClick = onSignOut,
                            modifier = Modifier.testTag("sign_out_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sign Out")
                        }
                    }
                }
            }
        }

        // One-tap friendly quality presets
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Quick Quality Presets", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val isSmooth = settings.preferredResolution == "4K" && settings.preferredFps == 30
                        val isBalanced = settings.preferredResolution == "4K" && settings.preferredFps == 60
                        val isUltra = settings.preferredResolution == "8K"
                        FilterChip(
                            selected = isSmooth,
                            onClick = { onUpdateStreamPreset("4K", 30, "H.264", true, true) },
                            label = { Text("Smooth") },
                            modifier = Modifier.weight(1f),
                        )
                        FilterChip(
                            selected = isBalanced,
                            onClick = { onUpdateStreamPreset("4K", 60, "HEVC", true, true) },
                            label = { Text("Balanced 4K") },
                            modifier = Modifier.weight(1f),
                        )
                        FilterChip(
                            selected = isUltra,
                            onClick = { onUpdateStreamPreset("8K", 60, "AV1", true, true) },
                            label = { Text("Ultra 8K") },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Text(
                        text = "Est. data: ${"%.1f".format(effectiveMbps)} Mbps • Delay: ~${estimatedLatencyMs}ms • Smart focus saves $savedPercent%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Visual Protocol Pipeline Diagram
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("End-to-End Streaming Pipeline", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    ProtocolPipelineDiagram(
                        primaryColor = MaterialTheme.colorScheme.primary,
                        emerald = VerifiedEmerald,
                        amber = CoffeeAmber,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        StageLabel("360° CAM", "OSC / RTSP")
                        StageLabel("4×6 TILE", settings.preferredCodec)
                        StageLabel("SFRAME", "E2EE Seal")
                        StageLabel("OFQ/QUIC", "~${estimatedLatencyMs}ms")
                        StageLabel("VIEWER", "Web / App")
                    }
                }
            }
        }

        // Interactive Bitrate & Latency Configurator
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Custom Video Options", style = MaterialTheme.typography.titleMedium)
                    }

                    // Live readout KPIs
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SpecMetricCard(
                            label = "EST. BITRATE",
                            value = "${"%.1f".format(effectiveMbps)} Mbps",
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                        SpecMetricCard(
                            label = "LATENCY",
                            value = "~${estimatedLatencyMs} ms",
                            accent = VerifiedEmerald,
                            modifier = Modifier.weight(1f),
                        )
                        SpecMetricCard(
                            label = "TILE SAVED",
                            value = "$savedPercent%",
                            accent = CoffeeAmber,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Text("Resolution", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("4K", "5.7K", "8K").forEach { res ->
                            FilterChip(
                                selected = settings.preferredResolution == res,
                                onClick = {
                                    onUpdateStreamPreset(res, settings.preferredFps, settings.preferredCodec, settings.viewportTilingEnabled, settings.fallbackCodecEnabled)
                                },
                                label = { Text(res) },
                            )
                        }
                    }

                    Text("Frame Rate & Primary Codec", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(30, 60).forEach { fps ->
                            FilterChip(
                                selected = settings.preferredFps == fps,
                                onClick = {
                                    onUpdateStreamPreset(settings.preferredResolution, fps, settings.preferredCodec, settings.viewportTilingEnabled, settings.fallbackCodecEnabled)
                                },
                                label = { Text("${fps}fps") },
                            )
                        }
                        listOf("AV1", "HEVC", "H.264").forEach { codec ->
                            FilterChip(
                                selected = settings.preferredCodec == codec,
                                onClick = {
                                    onUpdateStreamPreset(settings.preferredResolution, settings.preferredFps, codec, settings.viewportTilingEnabled, settings.fallbackCodecEnabled)
                                },
                                label = { Text(codec) },
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Viewport-Adaptive 4×6 Tiling", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Sends full 4K+ tiles only where viewer looks; low-res peripheral fallback eliminates buffering.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.viewportTilingEnabled,
                            onCheckedChange = {
                                onUpdateStreamPreset(settings.preferredResolution, settings.preferredFps, settings.preferredCodec, it, settings.fallbackCodecEnabled)
                            },
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto Codec Failover Ladder", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Automatically drops to backup codec or MJPEG relay if hardware encoder fails.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.fallbackCodecEnabled,
                            onCheckedChange = {
                                onUpdateStreamPreset(settings.preferredResolution, settings.preferredFps, settings.preferredCodec, settings.viewportTilingEnabled, it)
                            },
                        )
                    }
                }
            }
        }

        // Expandable Developer / Architecture Details
        item {
            TextButton(
                onClick = { showTechnicalDetails = !showTechnicalDetails },
                modifier = Modifier.fillMaxWidth().testTag("toggle_technical_details_button"),
            ) {
                Icon(
                    imageVector = if (showTechnicalDetails) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(if (showTechnicalDetails) "Hide Developer & Protocol Details" else "Show Developer & Protocol Details")
            }
            AnimatedVisibility(visible = showTechnicalDetails) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SpecSectionCard(
                        icon = Icons.Default.SyncAlt,
                        title = "Auto Backup Video Quality",
                        accent = CoffeeAmber,
                        items = listOf(
                            "Tier 1 (Preferred)" to "AV1 Main10 Hardware Encoder (lowest bitrate for 4K60 / 8K)",
                            "Tier 2 (Auto-fallback)" to "HEVC / H.265 Main10 Hardware — supported across modern phones & Apple Silicon",
                            "Tier 3 (Compatibility)" to "H.264 High Profile Software / Low-latency WebRTC SFU fallback",
                            "Tier 4 (Emergency)" to "Adaptive Motion-JPEG + Opus audio direct LAN/QUIC relay (works even when codecs crash)",
                        ),
                    )
                    SpecSectionCard(
                        icon = Icons.Default.Web,
                        title = "Web & Mobile Architecture",
                        accent = MaterialTheme.colorScheme.primary,
                        items = listOf(
                            "Transport" to "QUIC + WebTransport (sub-200ms head-of-line free multiplexing) with WebRTC ICE/TURN fallback",
                            "Web Viewer" to "WebCodecs API decoder + WebGPU/WebGL2 equirectangular sphere shader + WebXR VR headset support",
                            "Android Client" to "MediaCodec low-latency surface decode + OpenGL ES / Compose spherical viewport + SensorManager gyro",
                            "iOS Client" to "VideoToolbox decode + Metal 360° sphere shader + CallKit self-managed VoIP signaling",
                            "Stickers Sync" to "Lightweight CRDT JSON data channel over QUIC streams broadcasting (yaw, pitch, stickerId, reactions)",
                        ),
                    )
                }
            }
        }

        // Security / E2EE Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, VerifiedEmerald.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = VerifiedEmerald, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("End-to-End Encryption (SFrame)", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        "Frames are encrypted per-tile on the sender with AES-128-GCM before leaving your phone. Edge SFUs route encrypted tile IDs without holding decryption keys. Epoch #${settings.e2eeEpoch}:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = settings.e2eeFingerprint,
                        style = MaterialTheme.typography.labelMedium,
                        color = VerifiedEmerald,
                    )
                    OutlinedButton(
                        onClick = onRotateE2eeKey,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Rotate Session Key")
                    }
                }
            }
        }

        // Export spec button
        item {
            AnimatedVisibility(visible = showTechnicalDetails) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = shareSpec,
                        modifier = Modifier.fillMaxWidth().testTag("share_architecture_spec_button"),
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Share Technical Spec")
                    }
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent.createChooser(
                                        Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, "Call 360 Relay Server (Node.js)")
                                            putExtra(Intent.EXTRA_TEXT, com.example.network.OmniFlowRelayClient.RELAY_SERVER_SNIPPET.trim())
                                        },
                                        "Share Relay Server Code",
                                    ),
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("share_relay_server_button"),
                    ) {
                        Text("Export Room Server (Node.js)")
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun ProtocolPipelineDiagram(
    primaryColor: Color,
    emerald: Color,
    amber: Color,
    trackColor: Color,
) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp),
    ) {
        val nodeCount = 5
        val nodeW = (size.width - 32.dp.toPx()) / nodeCount
        val gap = (32.dp.toPx()) / (nodeCount - 1)
        val barH = 28.dp.toPx()
        val topY = (size.height - barH) / 2f

        val colors = listOf(primaryColor, amber, emerald, primaryColor, emerald)
        for (i in 0 until nodeCount) {
            val x = i * (nodeW + gap)
            drawRoundRect(
                color = trackColor,
                topLeft = Offset(x, topY),
                size = Size(nodeW, barH),
                cornerRadius = CornerRadius(10f, 10f),
            )
            drawRoundRect(
                color = colors[i].copy(alpha = 0.85f),
                topLeft = Offset(x + 4f, topY + 10f),
                size = Size(nodeW - 8f, 8f),
                cornerRadius = CornerRadius(4f, 4f),
            )
            if (i < nodeCount - 1) {
                val startX = x + nodeW
                val endX = startX + gap
                drawLine(
                    color = primaryColor.copy(alpha = 0.7f),
                    start = Offset(startX, size.height / 2f),
                    end = Offset(endX, size.height / 2f),
                    strokeWidth = 3f,
                )
            }
        }
    }
}

@Composable
private fun StageLabel(title: String, subtitle: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SpecMetricCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(2.dp))
            Text(value, style = MaterialTheme.typography.titleSmall, color = accent, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SpecSectionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    accent: Color,
    items: List<Pair<String, String>>,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            items.forEach { (heading, detail) ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(heading, style = MaterialTheme.typography.labelLarge, color = accent)
                    Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
