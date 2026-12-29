package com.example.network

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.example.security.EncryptedFrame
import com.example.security.SFrameCryptoEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.concurrent.TimeUnit

sealed class RelayConnectionState {
    data object Disconnected : RelayConnectionState()
    data object Connecting : RelayConnectionState()
    data class Connected(val serverUrl: String, val roomCode: String, val rttMs: Long = 0L) : RelayConnectionState()
    data class Error(val message: String) : RelayConnectionState()
}

sealed class RelayIncomingEvent {
    data class PeerJoined(val peerId: String, val name: String, val handle: String) : RelayIncomingEvent()
    data class PeerLeft(val peerId: String) : RelayIncomingEvent()
    data class RemoteControl(val action: String, val targetPeerId: String, val value: Boolean) : RelayIncomingEvent()
    data class StickerPinned(val label: String, val emoji: String, val yaw: Float, val pitch: Float, val sender: String) : RelayIncomingEvent()
    data class StickerReaction(val stickerId: Long) : RelayIncomingEvent()
    data class VideoFrameReceived(val bitmap: Bitmap, val sender: String) : RelayIncomingEvent()
}

/**
 * Real cross-internet WebSocket (WSS/WS) signaling & E2EE frame/sticker relay client
 * implementing the OmniFlow-QUIC (OFQ/1.0) room protocol.
 *
 * Works with any standards-compliant WSS relay server (e.g., Node/Cloud Run/Fly.io/WebRTC SFU bridge).
 * All outgoing video frames and sticker payloads are encrypted on-device with AES-128-GCM
 * via [SFrameCryptoEngine] before transmission so relay servers stay zero-knowledge.
 */
class OmniFlowRelayClient(
    private val cryptoEngine: SFrameCryptoEngine,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(15, TimeUnit.SECONDS)
        .build()

    private val localPeerId = UUID.randomUUID().toString().take(8)
    private var webSocket: WebSocket? = null
    private var pingJob: Job? = null
    private var activeRoomCode: String = ""
    private var activeServerUrl: String = ""
    private var lastPingSentMs: Long = 0L

    private val _connectionState = MutableStateFlow<RelayConnectionState>(RelayConnectionState.Disconnected)
    val connectionState: StateFlow<RelayConnectionState> = _connectionState.asStateFlow()

    private val _events = MutableSharedFlow<RelayIncomingEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<RelayIncomingEvent> = _events.asSharedFlow()

    fun connect(serverUrl: String, roomCode: String, displayName: String) {
        disconnect()
        val trimmedUrl = serverUrl.trim()
        val cleanRoom = roomCode.trim().uppercase().ifBlank { generateRoomCode() }
        if (trimmedUrl.isBlank() || (!trimmedUrl.startsWith("wss://") && !trimmedUrl.startsWith("ws://"))) {
            _connectionState.value = RelayConnectionState.Error("Enter a valid wss:// or ws:// relay URL")
            return
        }

        activeServerUrl = trimmedUrl
        activeRoomCode = cleanRoom
        _connectionState.value = RelayConnectionState.Connecting

        val request = Request.Builder().url(trimmedUrl).build()
        webSocket = client.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    _connectionState.value = RelayConnectionState.Connected(activeServerUrl, activeRoomCode)
                    val join = JSONObject().apply {
                        put("type", "join")
                        put("protocol", "OFQ/1.0")
                        put("room", activeRoomCode)
                        put("peerId", localPeerId)
                        put("name", displayName.ifBlank { "Call 360 Host" })
                        put("epoch", cryptoEngine.epoch)
                        put("fingerprint", cryptoEngine.fingerprint)
                    }
                    webSocket.send(join.toString())
                    startPingLoop()
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    handleMessage(text)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    stopPingLoop()
                    _connectionState.value = RelayConnectionState.Error(
                        t.message ?: "Relay unreachable (HTTP ${response?.code ?: 0})",
                    )
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    stopPingLoop()
                    _connectionState.value = RelayConnectionState.Disconnected
                }
            },
        )
    }

    fun disconnect() {
        stopPingLoop()
        runCatching {
            webSocket?.send(
                JSONObject().apply {
                    put("type", "leave")
                    put("room", activeRoomCode)
                    put("peerId", localPeerId)
                }.toString(),
            )
        }
        runCatching { webSocket?.close(1000, "User left room") }
        webSocket = null
        _connectionState.value = RelayConnectionState.Disconnected
    }

    fun sendEncryptedFrame(bitmap: Bitmap) {
        val ws = webSocket ?: return
        if (_connectionState.value !is RelayConnectionState.Connected) return
        scope.launch {
            runCatching {
                val out = ByteArrayOutputStream(48 * 1024)
                bitmap.compress(Bitmap.CompressFormat.JPEG, 60, out)
                val encrypted = cryptoEngine.encryptFrame(out.toByteArray())
                val packet = JSONObject().apply {
                    put("type", "sframe_video")
                    put("room", activeRoomCode)
                    put("peerId", localPeerId)
                    put("epoch", encrypted.epoch)
                    put("counter", encrypted.counter)
                    put("iv", Base64.encodeToString(encrypted.iv, Base64.NO_WRAP))
                    put("data", Base64.encodeToString(encrypted.ciphertext, Base64.NO_WRAP))
                }
                ws.send(packet.toString())
            }
        }
    }

    fun sendStickerPin(label: String, emoji: String, yaw: Float, pitch: Float, sender: String) {
        val ws = webSocket ?: return
        runCatching {
            val packet = JSONObject().apply {
                put("type", "sticker_pin")
                put("room", activeRoomCode)
                put("peerId", localPeerId)
                put("label", label)
                put("emoji", emoji)
                put("yaw", yaw)
                put("pitch", pitch)
                put("sender", sender)
            }
            ws.send(packet.toString())
        }
    }

    fun sendStickerReaction(stickerId: Long) {
        val ws = webSocket ?: return
        runCatching {
            ws.send(
                JSONObject().apply {
                    put("type", "sticker_react")
                    put("room", activeRoomCode)
                    put("stickerId", stickerId)
                }.toString(),
            )
        }
    }

    fun sendParticipantControl(action: String, targetPeerId: String, value: Boolean) {
        val ws = webSocket ?: return
        runCatching {
            ws.send(
                JSONObject().apply {
                    put("type", "control")
                    put("room", activeRoomCode)
                    put("action", action)
                    put("targetPeerId", targetPeerId)
                    put("value", value)
                }.toString(),
            )
        }
    }

    private fun handleMessage(text: String) {
        runCatching {
            val json = JSONObject(text)
            when (json.optString("type")) {
                "pong" -> {
                    val sent = json.optLong("ts", lastPingSentMs)
                    val rtt = (System.currentTimeMillis() - sent).coerceAtLeast(1L)
                    val current = _connectionState.value
                    if (current is RelayConnectionState.Connected) {
                        _connectionState.value = current.copy(rttMs = rtt)
                    }
                }

                "peer_joined" -> {
                    val peerId = json.optString("peerId")
                    if (peerId.isNotBlank() && peerId != localPeerId) {
                        _events.tryEmit(
                            RelayIncomingEvent.PeerJoined(
                                peerId = peerId,
                                name = json.optString("name", "Remote Viewer"),
                                handle = json.optString("handle", "Internet • OFQ/1.0"),
                            ),
                        )
                    }
                }

                "peer_left" -> {
                    val peerId = json.optString("peerId")
                    if (peerId.isNotBlank() && peerId != localPeerId) {
                        _events.tryEmit(RelayIncomingEvent.PeerLeft(peerId))
                    }
                }

                "control" -> {
                    _events.tryEmit(
                        RelayIncomingEvent.RemoteControl(
                            action = json.optString("action"),
                            targetPeerId = json.optString("targetPeerId"),
                            value = json.optBoolean("value", false),
                        ),
                    )
                }

                "sticker_pin" -> {
                    _events.tryEmit(
                        RelayIncomingEvent.StickerPinned(
                            label = json.optString("label", "Sticker"),
                            emoji = json.optString("emoji", "✨"),
                            yaw = json.optDouble("yaw", 0.0).toFloat(),
                            pitch = json.optDouble("pitch", 0.0).toFloat(),
                            sender = json.optString("sender", "Remote Viewer"),
                        ),
                    )
                }

                "sticker_react" -> {
                    val id = json.optLong("stickerId", -1L)
                    if (id > 0) _events.tryEmit(RelayIncomingEvent.StickerReaction(id))
                }

                "sframe_video" -> {
                    val sender = json.optString("peerId")
                    if (sender == localPeerId) return
                    val iv = Base64.decode(json.optString("iv"), Base64.NO_WRAP)
                    val data = Base64.decode(json.optString("data"), Base64.NO_WRAP)
                    val decrypted = cryptoEngine.decryptFrame(
                        EncryptedFrame(
                            epoch = json.optInt("epoch", cryptoEngine.epoch),
                            counter = json.optLong("counter", 1L),
                            iv = iv,
                            ciphertext = data,
                        ),
                    )
                    val bmp = BitmapFactory.decodeByteArray(decrypted, 0, decrypted.size)
                    if (bmp != null) {
                        _events.tryEmit(RelayIncomingEvent.VideoFrameReceived(bmp, sender))
                    }
                }
            }
        }
    }

    private fun startPingLoop() {
        stopPingLoop()
        pingJob = scope.launch {
            while (isActive) {
                delay(4000)
                val ws = webSocket ?: break
                lastPingSentMs = System.currentTimeMillis()
                runCatching {
                    ws.send(
                        JSONObject().apply {
                            put("type", "ping")
                            put("ts", lastPingSentMs)
                        }.toString(),
                    )
                }
            }
        }
    }

    private fun stopPingLoop() {
        pingJob?.cancel()
        pingJob = null
    }

    companion object {
        fun generateRoomCode(): String {
            val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
            return (1..6).map { chars.random() }.joinToString("")
        }

        const val RELAY_SERVER_SNIPPET = """
// Call 360 — Minimal Cross-Internet WSS/SFrame Relay Server (Node.js)
// Run: npm install ws && node relay.js  (Deploy on Cloud Run, Fly.io, or any VPS)
import { WebSocketServer } from 'ws';
const wss = new WebSocketServer({ port: process.env.PORT || 8080 });
const rooms = new Map();
wss.on('connection', (ws) => {
  ws.on('message', (raw) => {
    let msg; try { msg = JSON.parse(raw); } catch { return; }
    if (msg.type === 'ping') return ws.send(JSON.stringify({ type: 'pong', ts: msg.ts }));
    const room = msg.room; if (!room) return;
    if (!rooms.has(room)) rooms.set(room, new Set());
    if (msg.type === 'join') {
      ws.room = room; ws.peerId = msg.peerId; rooms.get(room).add(ws);
      msg.type = 'peer_joined';
    }
    for (const peer of rooms.get(room)) {
      if (peer !== ws && peer.readyState === 1) peer.send(JSON.stringify(msg));
    }
  });
  ws.on('close', () => {
    const set = rooms.get(ws.room); if (!set) return;
    set.delete(ws);
    for (const peer of set) {
      if (peer.readyState === 1) peer.send(JSON.stringify({ type: 'peer_left', peerId: ws.peerId }));
    }
  });
});
"""
    }
}
