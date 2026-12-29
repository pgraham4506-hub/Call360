package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddReaction
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.PhoneCallback
import androidx.compose.material.icons.filled.PhoneMissed
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.CallRecordEntity
import com.example.data.StudioSettings
import com.example.network.OmniFlowRelayClient
import com.example.network.RelayConnectionState
import com.example.ui.theme.CoffeeAmber
import com.example.ui.theme.SignalCoral
import com.example.ui.theme.VerifiedEmerald
import com.example.viewmodel.CallParticipant
import com.example.viewmodel.LiveStreamUiState
import com.example.viewmodel.formatSeconds
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallsScreen(
    liveState: LiveStreamUiState,
    settings: StudioSettings,
    callRecords: List<CallRecordEntity>,
    onAddParticipant: (name: String, handle: String) -> Unit,
    onToggleMute: (String) -> Unit,
    onToggleReactions: (String) -> Unit,
    onToggleSpotlight: (String) -> Unit,
    onRemoveParticipant: (String) -> Unit,
    onStart360Call: (name: String, phone: String) -> Unit,
    onPreviewIncomingCall: () -> Unit,
    onToggleWebServer: () -> Unit,
    onConnectRelay: (url: String, roomCode: String) -> Unit,
    onDisconnectRelay: () -> Unit,
    onDeleteRecord: (Long) -> Unit,
    onGoLive: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var showAddSheet by remember { mutableStateOf(false) }
    var selectedFilter by remember { mutableStateOf("ALL") }
    var relayUrl by remember(settings.relayServerUrl) { mutableStateOf(settings.relayServerUrl) }
    var roomCode by remember(settings.relayRoomCode) {
        mutableStateOf(settings.relayRoomCode.ifBlank { OmniFlowRelayClient.generateRoomCode() })
    }

    val filteredRecords = remember(callRecords, selectedFilter) {
        when (selectedFilter) {
            "MISSED" -> callRecords.filter { it.callType == "MISSED" }
            "RECORDED" -> callRecords.filter { it.callType == "RECORDED" }
            "CALLS" -> callRecords.filter { it.callType == "OUTGOING_360" || it.callType == "INCOMING_360" }
            else -> callRecords
        }
    }

    val shareInvite: () -> Unit = {
        val text = buildString {
            appendLine("You're invited to watch my live 360° Call 360 video call!")
            appendLine("Stream: ${settings.preferredResolution} • ${settings.preferredFps}fps • OFQ/1.0")
            appendLine("Encrypted (E2EE Fingerprint): ${settings.e2eeFingerprint}")
        }
        runCatching {
            context.startActivity(
                Intent.createChooser(
                    Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                    },
                    "Invite Viewer to 360° Call",
                ),
            )
        }
    }

    val shareRecord: (CallRecordEntity) -> Unit = { record ->
        val file = record.recordingFilePath.takeIf { it.isNotBlank() }?.let { File(it) }
        if (file != null && file.exists()) {
            runCatching {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "video/mp4"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, "Share Recorded 360° MP4"))
            }
        } else {
            val text = buildString {
                appendLine("Call 360 360° Session Summary")
                appendLine("Title: ${record.contactName}")
                appendLine("Duration: ${formatSeconds(record.durationSec)}")
                appendLine("Camera: ${record.cameraLabel}")
                appendLine("Quality: ${record.resolutionLabel} (E2EE: ${if (record.isEncrypted) "Verified" else "Off"})")
            }
            runCatching {
                context.startActivity(
                    Intent.createChooser(
                        Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, text)
                        },
                        "Share 360° Clip Summary",
                    ),
                )
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("CALLS & VIEWERS", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text("Call People & History", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Invite friends, manage viewers, call back, and share saved videos.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Action row
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { showAddSheet = true },
                    modifier = Modifier.weight(1f).testTag("add_viewer_button"),
                ) {
                    Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add Viewer")
                }
                OutlinedButton(
                    onClick = shareInvite,
                    modifier = Modifier.weight(1f).testTag("invite_link_button"),
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Invite Link")
                }
            }
        }

        // Cross-Internet Encrypted Relay (WebRTC/QUIC WSS Bridge) Card
        item {
            val relayConnected = liveState.relayState is RelayConnectionState.Connected
            val relayConnecting = liveState.relayState is RelayConnectionState.Connecting
            val relayError = (liveState.relayState as? RelayConnectionState.Error)?.message
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    1.dp,
                    when {
                        relayConnected -> VerifiedEmerald.copy(alpha = 0.7f)
                        relayError != null -> SignalCoral.copy(alpha = 0.6f)
                        else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    },
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = when (val s = liveState.relayState) {
                                        is RelayConnectionState.Connected -> "Online Room Live • ${s.roomCode} (${s.rttMs}ms)"
                                        is RelayConnectionState.Connecting -> "Joining Room..."
                                        is RelayConnectionState.Error -> "Could Not Connect"
                                        RelayConnectionState.Disconnected -> "Online Video Room"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = when {
                                        relayConnected -> VerifiedEmerald
                                        relayError != null -> SignalCoral
                                        else -> MaterialTheme.colorScheme.primary
                                    },
                                )
                                Text(
                                    text = relayError ?: "Share a room code so friends can join your encrypted 360° call from anywhere.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        OutlinedTextField(
                            value = relayUrl,
                            onValueChange = { relayUrl = it },
                            label = { Text("Server link") },
                            placeholder = { Text("wss://your-server.example.com") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("relay_url_input"),
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = roomCode,
                                onValueChange = { roomCode = it.uppercase().take(8) },
                                label = { Text("Room Code") },
                                trailingIcon = {
                                    Row {
                                        IconButton(
                                            onClick = { clipboard.setText(AnnotatedString(roomCode)) },
                                        ) {
                                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy room code", modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(
                                            onClick = { roomCode = OmniFlowRelayClient.generateRoomCode() },
                                        ) {
                                            Icon(Icons.Default.Refresh, contentDescription = "New room code", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("relay_room_input"),
                            )
                            Button(
                                onClick = {
                                    if (relayConnected || relayConnecting) onDisconnectRelay()
                                    else onConnectRelay(relayUrl, roomCode)
                                },
                                modifier = Modifier.testTag("relay_connect_button"),
                            ) {
                                Text(if (relayConnected || relayConnecting) "Leave" else "Join")
                            }
                        }

                        if (roomCode.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent.createChooser(
                                                Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(
                                                        Intent.EXTRA_TEXT,
                                                        "Join my private Call 360 room!\nRoom Code: $roomCode" +
                                                            if (relayUrl.isNotBlank()) "\nServer: $relayUrl" else "",
                                                    )
                                                },
                                                "Share Room Code",
                                            ),
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().testTag("share_room_code_button"),
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Share Room Code ($roomCode)")
                            }
                        }
                    }
                }
            }

        // Real Embedded LAN Web Viewer Server Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    1.dp,
                    if (liveState.isWebServerRunning) VerifiedEmerald.copy(alpha = 0.65f)
                    else MaterialTheme.colorScheme.outline,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (liveState.isWebServerRunning) "Browser Link Live" else "Watch in Any Browser",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (liveState.isWebServerRunning) VerifiedEmerald else MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (liveState.isWebServerRunning) {
                                    "${liveState.webViewerUrl} • ${liveState.webViewerCount} watching"
                                } else {
                                    "Let anyone on your Wi-Fi watch in a web browser — no app needed."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = onToggleWebServer) {
                            Text(if (liveState.isWebServerRunning) "Stop" else "Start")
                        }
                    }
                    if (liveState.isWebServerRunning) {
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent.createChooser(
                                            Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_TEXT, "Join my live 360° Call 360 browser stream: ${liveState.webViewerUrl}")
                                            },
                                            "Share Web Viewer URL",
                                        ),
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share ${liveState.webViewerUrl}")
                        }
                    }
                }
            }
        }

        // Incoming 360° call preview button
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Try an Incoming 360° Call", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Preview how answering a call with your live 360° camera looks.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Button(
                        onClick = {
                            onPreviewIncomingCall()
                            onGoLive()
                        },
                    ) {
                        Text("Preview")
                    }
                }
            }
        }

        // Active Participants List
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Active Call Viewers (${liveState.participants.size})", style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = VerifiedEmerald, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("E2EE Room", style = MaterialTheme.typography.labelSmall, color = VerifiedEmerald)
                }
            }
        }

        items(liveState.participants, key = { it.id }) { participant ->
            ParticipantControlCard(
                participant = participant,
                onToggleMute = { onToggleMute(participant.id) },
                onToggleReactions = { onToggleReactions(participant.id) },
                onToggleSpotlight = { onToggleSpotlight(participant.id) },
                onRemove = { onRemoveParticipant(participant.id) },
            )
        }

        // Call & Recording History
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                Text("Call Back & Recordings", style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("ALL" to "All", "CALLS" to "Calls", "RECORDED" to "Recorded", "MISSED" to "Missed").forEach { (key, label) ->
                        FilterChip(
                            selected = selectedFilter == key,
                            onClick = { selectedFilter = key },
                            label = { Text(label) },
                        )
                    }
                }
            }
        }

        if (filteredRecords.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            Icons.Default.Videocam,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(32.dp),
                        )
                        Text("No sessions logged yet", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Start a 360° call or tap Rec in the Live tab to save recordings and callback history here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(filteredRecords, key = { it.id }) { record ->
                CallHistoryCard(
                    record = record,
                    onCallBack360 = {
                        onStart360Call(record.contactName, record.phoneNumber)
                        onGoLive()
                    },
                    onDialSystem = {
                        if (record.phoneNumber.isNotBlank()) {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${record.phoneNumber}")))
                            }
                        }
                    },
                    onShare = { shareRecord(record) },
                    onDelete = { onDeleteRecord(record.id) },
                )
            }
        }

        item { Spacer(Modifier.height(18.dp)) }
    }

    if (showAddSheet) {
        AddViewerSheet(
            onDismiss = { showAddSheet = false },
            onAdd = { name, handle ->
                onAddParticipant(name, handle)
                showAddSheet = false
            },
        )
    }
}

@Composable
private fun ParticipantControlCard(
    participant: CallParticipant,
    onToggleMute: () -> Unit,
    onToggleReactions: () -> Unit,
    onToggleSpotlight: () -> Unit,
    onRemove: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            when {
                participant.isSpotlighted -> CoffeeAmber.copy(alpha = 0.7f)
                participant.isHost -> MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
            },
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Surface(
                    shape = CircleShape,
                    color = if (participant.isHost) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.size(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = participant.name.take(1).uppercase(),
                            style = MaterialTheme.typography.titleMedium,
                            color = if (participant.isHost) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(participant.name, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "${participant.handle} • ${participant.viewingAngleLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (!participant.isHost) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onToggleMute) {
                        Icon(
                            imageVector = if (participant.isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                            contentDescription = if (participant.isMuted) "Unmute ${participant.name}" else "Mute ${participant.name}",
                            tint = if (participant.isMuted) SignalCoral else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(onClick = onToggleReactions) {
                        Icon(
                            imageVector = Icons.Default.AddReaction,
                            contentDescription = "Toggle sticker reactions for ${participant.name}",
                            tint = if (participant.reactionsMuted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(onClick = onToggleSpotlight) {
                        Icon(
                            imageVector = if (participant.isSpotlighted) Icons.Default.Star else Icons.Default.StarOutline,
                            contentDescription = "Spotlight ${participant.name}",
                            tint = if (participant.isSpotlighted) CoffeeAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(onClick = onRemove) {
                        Icon(
                            imageVector = Icons.Default.PersonRemove,
                            contentDescription = "Remove ${participant.name}",
                            tint = SignalCoral,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        "HOST",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun CallHistoryCard(
    record: CallRecordEntity,
    onCallBack360: () -> Unit,
    onDialSystem: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    val dateText = remember(record.timestampMs) {
        SimpleDateFormat("MMM d • HH:mm", Locale.getDefault()).format(Date(record.timestampMs))
    }
    val typeIcon = when (record.callType) {
        "MISSED" -> Icons.Default.PhoneMissed
        "RECORDED" -> Icons.Default.FiberManualRecord
        else -> Icons.Default.Videocam
    }
    val typeColor: Color = when (record.callType) {
        "MISSED" -> SignalCoral
        "RECORDED" -> CoffeeAmber
        else -> VerifiedEmerald
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(typeIcon, contentDescription = null, tint = typeColor, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(record.contactName, style = MaterialTheme.typography.titleSmall)
                        val sizeSuffix = if (record.fileSizeBytes > 0L) " • ${record.fileSizeBytes / 1024L}KB MP4" else ""
                        Text(
                            "$dateText • ${formatSeconds(record.durationSec)}$sizeSuffix • ${record.resolutionLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete log entry", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (record.callType != "RECORDED") {
                    OutlinedButton(onClick = onCallBack360) {
                        Icon(Icons.Default.PhoneCallback, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Call 360°")
                    }
                }
                if (record.phoneNumber.isNotBlank()) {
                    OutlinedButton(onClick = onDialSystem) {
                        Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Dial")
                    }
                }
                OutlinedButton(onClick = onShare) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(if (record.fileSizeBytes > 0L) "Share MP4" else "Share")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddViewerSheet(
    onDismiss: () -> Unit,
    onAdd: (String, String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var handle by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
            Text("Add Participant to Call", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Add someone to your active roster to test mute, spotlight, reaction permissions, and kick controls.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Viewer Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = handle,
                onValueChange = { handle = it },
                label = { Text("Phone or Email / Handle") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { if (name.isNotBlank()) onAdd(name, handle) },
                enabled = name.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Add to Live Call")
            }
        }
    }
}
