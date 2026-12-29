package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.CameraBrand
import com.example.data.CameraProfileEntity
import com.example.data.ConnectionMode
import com.example.network.DiscoveredCamera
import com.example.ui.theme.CoffeeAmber
import com.example.ui.theme.SignalCoral
import com.example.ui.theme.VerifiedEmerald
import com.example.viewmodel.LiveStreamUiState
import java.net.URI

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CamerasScreen(
    liveState: LiveStreamUiState,
    cameras: List<CameraProfileEntity>,
    discoveredDevices: List<DiscoveredCamera>,
    isScanning: Boolean,
    lanStatusText: String,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onConnectCamera: (CameraProfileEntity) -> Unit,
    onDisconnectCamera: () -> Unit,
    onAddCamera: (String, CameraBrand, String, Int, String, ConnectionMode) -> Unit,
    onDeleteCamera: (Long) -> Unit,
    onRefreshWifi: () -> Unit,
) {
    var showAddSheet by remember { mutableStateOf(false) }
    var showVpnGuide by remember { mutableStateOf(false) }
    var prefillName by remember { mutableStateOf("") }
    var prefillHost by remember { mutableStateOf("") }
    var prefillPort by remember { mutableStateOf("") }
    var prefillMode by remember { mutableStateOf(ConnectionMode.WLAN_CLIENT) }

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_camera_hub_banner)
    } else null

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Editorial Hardware Banner
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 7.5f),
                ) {
                    AsyncImage(
                        model = R.drawable.img_camera_hub_banner,
                        contentDescription = "360 camera optical lens banner",
                        placeholder = previewPainter,
                        error = previewPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    0f to MaterialTheme.colorScheme.background.copy(alpha = 0.94f),
                                    0.6f to MaterialTheme.colorScheme.background.copy(alpha = 0.52f),
                                    1f to Color.Transparent,
                                ),
                            ),
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "360° CAMERAS",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "Connect Your Camera",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "Works with Ricoh Theta, Insta360, GoPro MAX, Kandao & more",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Local Wi-Fi status + mDNS discovery controls
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.8f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (liveState.isWifiConnected) Icons.Default.Wifi else Icons.Default.WifiOff,
                                contentDescription = null,
                                tint = if (liveState.isWifiConnected) VerifiedEmerald else CoffeeAmber,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = if (liveState.isWifiConnected) "Wi-Fi Connected" else "Turn On Wi-Fi First",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = if (liveState.isWifiConnected) {
                                        "Ready to find cameras nearby"
                                    } else {
                                        "Join the same Wi-Fi as your camera"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        TextButton(onClick = onRefreshWifi) {
                            Text("Refresh")
                        }
                    }

                    Text(
                        text = if (liveState.connectedCamera == null && !isScanning && discoveredDevices.isEmpty()) {
                            "1. Turn on your camera's Wi-Fi  •  2. Tap Find Cameras  •  3. Press Connect"
                        } else {
                            lanStatusText
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { if (isScanning) onStopScan() else onStartScan() },
                            modifier = Modifier.weight(1f).testTag("scan_wlan_button"),
                        ) {
                            Icon(
                                imageVector = if (isScanning) Icons.Default.Stop else Icons.Default.Radar,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (isScanning) "Stop Search" else "Find Cameras")
                        }
                        OutlinedButton(
                            onClick = {
                                prefillName = ""
                                prefillHost = ""
                                prefillPort = ""
                                prefillMode = ConnectionMode.WLAN_CLIENT
                                showAddSheet = true
                            },
                            modifier = Modifier.weight(1f).testTag("add_camera_button"),
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add Manually")
                        }
                    }
                }
            }
        }

        // Cross-network Remote Access (Mesh VPN & HTTPS/WSS/RTSP URL) card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Default.Public,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Connect From Anywhere",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = "Reach a camera on another Wi-Fi or mobile network",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                prefillName = "Remote 360° Camera"
                                prefillHost = ""
                                prefillPort = "443"
                                prefillMode = ConnectionMode.REMOTE_HTTPS
                                showAddSheet = true
                            },
                            modifier = Modifier.weight(1f).testTag("add_remote_camera_button"),
                        ) {
                            Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Paste Link")
                        }
                        OutlinedButton(
                            onClick = { showVpnGuide = !showVpnGuide },
                            modifier = Modifier.weight(1f).testTag("remote_vpn_guide_button"),
                        ) {
                            Icon(Icons.Default.VpnKey, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("VPN Guide")
                            Icon(
                                imageVector = if (showVpnGuide) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    AnimatedVisibility(visible = showVpnGuide) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Easy 3-Step Remote Setup",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                VpnGuideStep(
                                    step = "1",
                                    text = "Leave your camera connected to home Wi-Fi or a hotspot.",
                                )
                                VpnGuideStep(
                                    step = "2",
                                    text = "Install a free private VPN (like Tailscale) on both devices so they act like they're on the same Wi-Fi.",
                                )
                                VpnGuideStep(
                                    step = "3",
                                    text = "Tap the button below and paste your camera's private address.",
                                )
                                Text(
                                    text = "Tip: Just want friends to watch? Share a room code from the Calls tab instead — no VPN needed.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CoffeeAmber,
                                )
                                OutlinedButton(
                                    onClick = {
                                        prefillName = "VPN 360° Camera"
                                        prefillHost = ""
                                        prefillPort = ""
                                        prefillMode = ConnectionMode.REMOTE_VPN
                                        showAddSheet = true
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("add_vpn_camera_button"),
                                ) {
                                    Text("Add Mesh VPN Camera")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Last probe diagnostics card
        liveState.lastProbeResult?.let { probe ->
            item {
                val accent = if (probe.isReachable) VerifiedEmerald else CoffeeAmber
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (probe.isReachable) Icons.Default.CheckCircle else Icons.Default.Info,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(probe.statusMessage, style = MaterialTheme.typography.titleSmall, color = accent)
                        }
                        Text(
                            text = "Protocol: ${probe.protocolUsed} • Probe latency: ${probe.latencyMs}ms",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        probe.fallbackTip?.let { tip ->
                            Text(tip, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // Discovered mDNS LAN devices
        if (discoveredDevices.isNotEmpty()) {
            item {
                Text(
                    text = "Discovered on Local Wi-Fi",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            items(discoveredDevices, key = { "${it.host}:${it.port}" }) { device ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            prefillName = device.serviceName
                            prefillHost = device.host
                            prefillPort = device.port.toString()
                            prefillMode = ConnectionMode.WLAN_CLIENT
                            showAddSheet = true
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Router, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(device.serviceName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${device.host}:${device.port} • ${device.serviceType}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Text("Pair", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        // Saved camera profiles
        item {
            Text(
                text = "Saved Camera Profiles",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        items(cameras, key = { it.id }) { camera ->
            val isConnected = liveState.connectedCamera?.id == camera.id
            CameraProfileCard(
                camera = camera,
                isConnected = isConnected,
                isProbing = liveState.isProbingCamera,
                onConnect = { onConnectCamera(camera) },
                onDisconnect = onDisconnectCamera,
                onDelete = { onDeleteCamera(camera.id) },
            )
        }

        // Supported brand quick matrix
        item {
            Text(
                text = "Supported 360° Brands & Guides",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        items(CameraBrand.entries) { brand ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(brand.displayName, style = MaterialTheme.typography.titleSmall)
                        Text(brand.protocolLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Text(brand.wlanGuide, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        item { Spacer(Modifier.height(18.dp)) }
    }

    if (showAddSheet) {
        AddCameraSheet(
            initialName = prefillName,
            initialHost = prefillHost,
            initialPort = prefillPort,
            initialMode = prefillMode,
            onDismiss = { showAddSheet = false },
            onSave = { name, brand, host, port, path, mode ->
                onAddCamera(name, brand, host, port, path, mode)
                showAddSheet = false
            },
        )
    }
}

@Composable
private fun CameraProfileCard(
    camera: CameraProfileEntity,
    isConnected: Boolean,
    isProbing: Boolean,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (isConnected) VerifiedEmerald.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isConnected) VerifiedEmerald.copy(alpha = 0.16f) else MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(42.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = null,
                                tint = if (isConnected) VerifiedEmerald else MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(camera.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "${camera.cameraBrand.displayName} • ${friendlyModeLabel(camera.mode)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "Remove ${camera.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val displayScheme = when {
                    camera.host.contains("://") -> ""
                    camera.mode == ConnectionMode.REMOTE_HTTPS -> "https://"
                    else -> ""
                }
                Text(
                    text = "$displayScheme${camera.host}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                camera.batteryPercent?.let { pct ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.BatteryStd, contentDescription = null, tint = VerifiedEmerald, modifier = Modifier.size(14.dp))
                        Text("$pct%", style = MaterialTheme.typography.labelSmall, color = VerifiedEmerald)
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (isConnected) {
                    OutlinedButton(onClick = onDisconnect) {
                        Text("Disconnect", color = SignalCoral)
                    }
                } else {
                    Button(
                        onClick = onConnect,
                        enabled = !isProbing,
                        modifier = Modifier.testTag("connect_camera_${camera.id}"),
                    ) {
                        if (isProbing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(if (isProbing) "Connecting..." else "Connect")
                    }
                }
            }
        }
    }
}

@Composable
private fun VpnGuideStep(step: String, text: String) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(20.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = step,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun friendlyModeLabel(mode: ConnectionMode): String = when (mode) {
    ConnectionMode.WLAN_CLIENT -> "Same Wi-Fi"
    ConnectionMode.DIRECT_AP -> "Camera Hotspot"
    ConnectionMode.REMOTE_VPN -> "Private VPN"
    ConnectionMode.REMOTE_HTTPS -> "Web Link"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddCameraSheet(
    initialName: String,
    initialHost: String,
    initialPort: String,
    initialMode: ConnectionMode,
    onDismiss: () -> Unit,
    onSave: (String, CameraBrand, String, Int, String, ConnectionMode) -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    var selectedBrand by remember { mutableStateOf(CameraBrand.RICOH_THETA) }
    var selectedMode by remember { mutableStateOf(initialMode) }
    var showAdvanced by remember { mutableStateOf(false) }
    var name by remember {
        mutableStateOf(
            initialName.ifBlank {
                if (initialMode.isRemote) "${selectedBrand.displayName} Remote" else selectedBrand.displayName
            },
        )
    }
    var host by remember {
        mutableStateOf(
            when {
                initialHost.isNotBlank() -> initialHost
                initialMode.isRemote -> ""
                else -> selectedBrand.defaultIp
            },
        )
    }
    var port by remember {
        mutableStateOf(
            when {
                initialPort.isNotBlank() -> initialPort
                initialMode == ConnectionMode.REMOTE_HTTPS -> "443"
                else -> selectedBrand.defaultPort.toString()
            },
        )
    }
    var path by remember { mutableStateOf(selectedBrand.defaultPath) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = if (selectedMode.isRemote) "Connect a Remote Camera" else "Add a 360° Camera",
                style = MaterialTheme.typography.headlineSmall,
            )

            Text("Where is your camera?", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ConnectionMode.entries.forEach { mode ->
                    FilterChip(
                        selected = selectedMode == mode,
                        onClick = {
                            selectedMode = mode
                            when (mode) {
                                ConnectionMode.REMOTE_HTTPS -> {
                                    if (port == selectedBrand.defaultPort.toString() || port == "80") port = "443"
                                    if (host == selectedBrand.defaultIp) host = ""
                                }
                                ConnectionMode.REMOTE_VPN -> {
                                    if (port == "443") port = selectedBrand.defaultPort.toString()
                                    if (host == selectedBrand.defaultIp) host = ""
                                }
                                else -> {
                                    if (port == "443") port = selectedBrand.defaultPort.toString()
                                    if (host.isBlank()) host = selectedBrand.defaultIp
                                }
                            }
                        },
                        label = { Text(friendlyModeLabel(mode)) },
                    )
                }
            }

            Text("Camera brand", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CameraBrand.entries.forEach { brand ->
                    FilterChip(
                        selected = selectedBrand == brand,
                        onClick = {
                            selectedBrand = brand
                            if (initialName.isBlank()) {
                                name = if (selectedMode.isRemote) "${brand.displayName} Remote" else brand.displayName
                            }
                            if (!selectedMode.isRemote && initialHost.isBlank()) host = brand.defaultIp
                            if (selectedMode != ConnectionMode.REMOTE_HTTPS && initialPort.isBlank()) port = brand.defaultPort.toString()
                            path = brand.defaultPath
                        },
                        label = { Text(brand.displayName) },
                    )
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nickname") },
                placeholder = { Text("e.g. Living Room Camera") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = host,
                onValueChange = { host = it },
                label = {
                    Text(
                        when (selectedMode) {
                            ConnectionMode.REMOTE_HTTPS -> "Camera Web Link"
                            ConnectionMode.REMOTE_VPN -> "VPN Camera Address"
                            else -> "Camera Wi-Fi Address"
                        },
                    )
                },
                placeholder = {
                    Text(
                        when (selectedMode) {
                            ConnectionMode.REMOTE_HTTPS -> "https://my-camera.example.com"
                            ConnectionMode.REMOTE_VPN -> "100.64.0.12"
                            else -> selectedBrand.defaultIp
                        },
                    )
                },
                trailingIcon = {
                    IconButton(
                        onClick = {
                            val pasted = clipboard.getText()?.text?.trim().orEmpty()
                            if (pasted.isNotBlank()) {
                                host = pasted
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentPaste,
                            contentDescription = "Paste camera link or address",
                        )
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("camera_host_input"),
            )

            TextButton(
                onClick = { showAdvanced = !showAdvanced },
                modifier = Modifier.align(Alignment.Start),
            ) {
                Icon(
                    imageVector = if (showAdvanced) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(if (showAdvanced) "Hide advanced settings" else "Advanced settings (port & path)")
            }

            AnimatedVisibility(visible = showAdvanced) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = port,
                            onValueChange = { port = it.filter(Char::isDigit) },
                            label = { Text("Port (auto)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = path,
                            onValueChange = { path = it },
                            label = { Text("Stream Path (auto)") },
                            singleLine = true,
                            modifier = Modifier.weight(2f),
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                val guideText = when (selectedMode) {
                    ConnectionMode.REMOTE_HTTPS -> "Just paste your camera's https:// link above — we handle the port and path automatically."
                    ConnectionMode.REMOTE_VPN -> "Make sure your private VPN (like Tailscale) is turned on, then paste the camera's private address."
                    else -> selectedBrand.wlanGuide
                }
                Text(
                    text = guideText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp),
                )
            }

            Button(
                onClick = {
                    val trimmedHost = host.trim()
                    val parsedUri = if (trimmedHost.contains("://")) runCatching { URI(trimmedHost) }.getOrNull() else null
                    val finalPort = when {
                        parsedUri != null && parsedUri.port in 1..65535 -> parsedUri.port
                        port.toIntOrNull() != null -> port.toInt()
                        selectedMode == ConnectionMode.REMOTE_HTTPS -> 443
                        else -> selectedBrand.defaultPort
                    }
                    val finalPath = if (parsedUri?.rawPath?.isNotBlank() == true && parsedUri.rawPath != "/") {
                        parsedUri.rawPath
                    } else {
                        path
                    }
                    val finalHost = if (parsedUri?.scheme != null && parsedUri.host != null) {
                        val scheme = parsedUri.scheme.lowercase()
                        if (scheme == "http" || scheme == "https") {
                            if (scheme == "https") "https://${parsedUri.host}" else parsedUri.host
                        } else {
                            "$scheme://${parsedUri.host}"
                        }
                    } else {
                        trimmedHost
                    }
                    onSave(name, selectedBrand, finalHost, finalPort, finalPath, selectedMode)
                },
                enabled = host.isNotBlank(),
                modifier = Modifier.fillMaxWidth().testTag("save_and_connect_camera_button"),
            ) {
                Text("Save & Connect")
            }
        }
    }
}
