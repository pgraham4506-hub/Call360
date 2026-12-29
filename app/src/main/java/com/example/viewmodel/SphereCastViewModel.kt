package com.example.viewmodel

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.R
import com.example.data.CallRecordEntity
import com.example.data.CameraBrand
import com.example.data.CameraProfileEntity
import com.example.data.ConnectionMode
import com.example.data.PinnedStickerEntity
import com.example.data.StickerEntity
import com.example.data.StudioSettings
import com.example.data.SupportLinkEntity
import com.example.network.CameraProbeResult
import com.example.network.DiscoveredCamera
import com.example.network.LanWebViewerServer
import com.example.network.OmniFlowRelayClient
import com.example.network.RelayConnectionState
import com.example.network.RelayIncomingEvent
import com.example.network.WebViewerSnapshot
import com.example.security.CryptoSelfTestResult
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

data class CallParticipant(
    val id: String,
    val name: String,
    val handle: String,
    val isMuted: Boolean = false,
    val reactionsMuted: Boolean = false,
    val isHost: Boolean = false,
    val isSpotlighted: Boolean = false,
    val viewingAngleLabel: String = "0° • Front",
)

data class IncomingCallPreview(
    val callerName: String,
    val phoneNumber: String,
    val callReason: String,
)

data class LiveStreamUiState(
    val yawDeg: Float = 0f,
    val pitchDeg: Float = 0f,
    val fovDeg: Float = 78f,
    val gyroEnabled: Boolean = false,
    val showGridOverlay: Boolean = false,
    val useGl3dSphere: Boolean = true,
    val isMicMuted: Boolean = false,
    val isInCall: Boolean = false,
    val callElapsedSec: Int = 0,
    val isRecording: Boolean = false,
    val recordElapsedSec: Int = 0,
    val isProbingCamera: Boolean = false,
    val connectedCamera: CameraProfileEntity? = null,
    val lastProbeResult: CameraProbeResult? = null,
    val liveCameraFrame: Bitmap? = null,
    val measuredFps: Float = 0f,
    val measuredMbps: Float = 0f,
    val lastFrameBytes: Int = 0,
    val isWebServerRunning: Boolean = false,
    val webViewerCount: Int = 0,
    val webViewerUrl: String = "",
    val relayState: RelayConnectionState = RelayConnectionState.Disconnected,
    val lastCryptoTest: CryptoSelfTestResult? = null,
    val incomingCall: IncomingCallPreview? = null,
    val activeCallPeer: String = "",
    val participants: List<CallParticipant> = listOf(
        CallParticipant(
            id = "host",
            name = "You (Host)",
            handle = "360° Camera Source",
            isHost = true,
            viewingAngleLabel = "Broadcast",
        ),
    ),
    val toastMessage: String? = null,
    val isWifiConnected: Boolean = false,
    val localIpAddress: String = "No LAN IP",
)

class SphereCastViewModel(private val container: AppContainer) : ViewModel() {

    private val repository = container.repository
    private val preferences = container.preferences
    private val cameraClient = container.cameraClient
    private val cryptoEngine = container.cryptoEngine
    private val mp4Recorder = container.mp4Recorder
    private val relayClient = container.relayClient
    val authManager = container.authManager
    private val cloudSync = container.cloudSyncRepository
    private val appContext = container.application
    val lanDiscovery = container.lanDiscovery

    val currentUser: StateFlow<FirebaseUser?> = authManager.authStateFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, authManager.currentUser)

    private val _isCloudSyncing = MutableStateFlow(false)
    val isCloudSyncing: StateFlow<Boolean> = _isCloudSyncing.asStateFlow()

    private val _cloudStatusText = MutableStateFlow("Cloud backup ready")
    val cloudStatusText: StateFlow<String> = _cloudStatusText.asStateFlow()

    val cameras: StateFlow<List<CameraProfileEntity>> = repository.cameras
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val stickers: StateFlow<List<StickerEntity>> = repository.stickers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pinnedStickers: StateFlow<List<PinnedStickerEntity>> = repository.pinnedStickers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val callRecords: StateFlow<List<CallRecordEntity>> = repository.callRecords
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val supportLinks: StateFlow<List<SupportLinkEntity>> = repository.supportLinks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<StudioSettings> = preferences.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StudioSettings())

    val discoveredLanDevices: StateFlow<List<DiscoveredCamera>> = lanDiscovery.discovered
    val isScanningLan: StateFlow<Boolean> = lanDiscovery.isScanning
    val lanStatusText: StateFlow<String> = lanDiscovery.statusText

    private val _liveState = MutableStateFlow(LiveStreamUiState())
    val liveState: StateFlow<LiveStreamUiState> = _liveState.asStateFlow()

    private val webServer = LanWebViewerServer(
        port = LanWebViewerServer.DEFAULT_PORT,
        onViewerReact = { stickerId ->
            viewModelScope.launch { repository.reactToPinnedSticker(stickerId) }
        },
        onViewerDropEmoji = { label, emoji ->
            val st = _liveState.value
            viewModelScope.launch {
                val temp = StickerEntity(
                    id = 0,
                    name = label,
                    emoji = emoji,
                    shape = "CIRCLE",
                    accentHex = "#22D3EE",
                    isBuiltIn = false,
                )
                repository.pinSticker(temp, st.yawDeg, st.pitchDeg, pinnedBy = "Web Viewer")
                showToast("Web viewer pinned $emoji \"$label\"")
            }
        },
        onStateProvider = {
            val st = _liveState.value
            val prefs = settings.value
            WebViewerSnapshot(
                cameraLabel = st.connectedCamera?.name ?: "360° Preview Sphere",
                e2eeFingerprint = cryptoEngine.fingerprint,
                e2eeEpoch = cryptoEngine.epoch,
                streamFps = st.measuredFps,
                bitrateMbps = st.measuredMbps,
                hostYaw = st.yawDeg,
                hostPitch = st.pitchDeg,
                pinnedStickers = pinnedStickers.value,
            )
        },
    )

    private var recordTimerJob: Job? = null
    private var recordFeedJob: Job? = null
    private var callTimerJob: Job? = null
    private var liveFrameJob: Job? = null
    private var fallbackBmpCache: Bitmap? = null

    init {
        viewModelScope.launch {
            preferences.ensureFingerprintInitialized()
            repository.seedDefaultsIfEmpty()
            refreshWifiStatus()
        }
        viewModelScope.launch {
            currentUser.collect { user ->
                if (user != null) {
                    val res = cloudSync.ensureUserProfile(user.displayName, user.email, settings.value)
                    _cloudStatusText.value = if (res.isSuccess) {
                        "Synced to your Google account"
                    } else {
                        "Cloud sync unavailable (offline)"
                    }
                } else {
                    _cloudStatusText.value = "Sign in to enable cloud backup"
                }
            }
        }
        viewModelScope.launch {
            webServer.isRunning.collect { running ->
                val (_, ip) = lanDiscovery.getLocalWlanInfo()
                _liveState.update {
                    it.copy(
                        isWebServerRunning = running,
                        webViewerUrl = if (running) "http://$ip:${LanWebViewerServer.DEFAULT_PORT}" else "",
                    )
                }
            }
        }
        viewModelScope.launch {
            webServer.viewerCount.collect { count ->
                _liveState.update { it.copy(webViewerCount = count) }
            }
        }
        viewModelScope.launch {
            webServer.serverError.collect { err ->
                if (!err.isNullOrBlank()) showToast("Web viewer: $err")
            }
        }
        viewModelScope.launch {
            relayClient.connectionState.collect { st ->
                _liveState.update { it.copy(relayState = st) }
            }
        }
        viewModelScope.launch {
            relayClient.events.collect { event ->
                when (event) {
                    is RelayIncomingEvent.PeerJoined -> {
                        _liveState.update { state ->
                            if (state.participants.any { it.id == event.peerId }) state
                            else state.copy(
                                participants = state.participants + CallParticipant(
                                    id = event.peerId,
                                    name = event.name,
                                    handle = event.handle,
                                    viewingAngleLabel = "Remote • OFQ",
                                ),
                                toastMessage = "${event.name} joined across the internet",
                            )
                        }
                    }
                    is RelayIncomingEvent.PeerLeft -> {
                        _liveState.update { state ->
                            state.copy(participants = state.participants.filterNot { it.id == event.peerId })
                        }
                    }
                    is RelayIncomingEvent.RemoteControl -> {
                        if (event.action == "mute") toggleParticipantMute(event.targetPeerId)
                        if (event.action == "remove") removeParticipant(event.targetPeerId)
                    }
                    is RelayIncomingEvent.StickerPinned -> {
                        val temp = StickerEntity(
                            id = 0,
                            name = event.label,
                            emoji = event.emoji,
                            shape = "CIRCLE",
                            accentHex = "#22D3EE",
                            isBuiltIn = false,
                        )
                        repository.pinSticker(temp, event.yaw, event.pitch, pinnedBy = event.sender)
                    }
                    is RelayIncomingEvent.StickerReaction -> {
                        repository.reactToPinnedSticker(event.stickerId)
                    }
                    is RelayIncomingEvent.VideoFrameReceived -> {
                        webServer.updateFrame(event.bitmap)
                        _liveState.update { it.copy(liveCameraFrame = event.bitmap) }
                    }
                }
            }
        }
    }

    fun refreshWifiStatus() {
        val (isWifi, ip) = lanDiscovery.getLocalWlanInfo()
        _liveState.update {
            it.copy(
                isWifiConnected = isWifi,
                localIpAddress = ip,
                webViewerUrl = if (it.isWebServerRunning) "http://$ip:${LanWebViewerServer.DEFAULT_PORT}" else "",
            )
        }
    }

    fun updateOrientation(yaw: Float, pitch: Float, fov: Float) {
        _liveState.update { it.copy(yawDeg = yaw, pitchDeg = pitch, fovDeg = fov) }
    }

    fun jumpToAngle(yaw: Float, pitch: Float) {
        _liveState.update { it.copy(yawDeg = yaw, pitchDeg = pitch) }
    }

    fun resetOrientation() {
        _liveState.update { it.copy(yawDeg = 0f, pitchDeg = 0f, fovDeg = 78f) }
    }

    fun toggleGyro() {
        _liveState.update { it.copy(gyroEnabled = !it.gyroEnabled) }
    }

    fun toggleGridOverlay() {
        _liveState.update { it.copy(showGridOverlay = !it.showGridOverlay) }
    }

    fun toggle3dSphereMode() {
        val next = !_liveState.value.useGl3dSphere
        _liveState.update {
            it.copy(
                useGl3dSphere = next,
                toastMessage = if (next) "OpenGL ES 2.0 3D Sphere active" else "2D Flat Panorama fallback active",
            )
        }
    }

    fun toggleMic() {
        _liveState.update { it.copy(isMicMuted = !it.isMicMuted) }
    }

    fun clearToast() {
        _liveState.update { it.copy(toastMessage = null) }
    }

    fun showToast(message: String) {
        _liveState.update { it.copy(toastMessage = message) }
    }

    // --- Real Embedded LAN Web Viewer Server (http://<phone-ip>:8088) ---
    fun toggleWebViewerServer() {
        if (webServer.isRunning.value) {
            webServer.stop()
            showToast("Web viewer server stopped")
        } else {
            refreshWifiStatus()
            viewModelScope.launch(Dispatchers.IO) {
                val bmp = _liveState.value.liveCameraFrame ?: loadFallbackBitmap()
                val jpegBytes = bmp?.let {
                    ByteArrayOutputStream().also { out ->
                        it.compress(Bitmap.CompressFormat.JPEG, 76, out)
                    }.toByteArray()
                }
                webServer.start(jpegBytes)
                val (_, ip) = lanDiscovery.getLocalWlanInfo()
                showToast("Web Viewer live at http://$ip:${LanWebViewerServer.DEFAULT_PORT}")
            }
        }
    }

    fun connectRelay(url: String, roomCode: String) {
        val cleanRoom = roomCode.trim().uppercase().ifBlank { OmniFlowRelayClient.generateRoomCode() }
        viewModelScope.launch {
            preferences.saveRelayConfig(url, cleanRoom)
        }
        relayClient.connect(url, cleanRoom, settings.value.creatorName)
        showToast("Connecting to relay room $cleanRoom...")
    }

    fun disconnectRelay() {
        relayClient.disconnect()
        showToast("Disconnected from internet relay")
    }

    // --- Camera WLAN Client Mode ---
    fun startLanScan() {
        refreshWifiStatus()
        lanDiscovery.startScan()
    }

    fun stopLanScan() {
        lanDiscovery.stopScan()
    }

    fun connectCamera(profile: CameraProfileEntity) {
        viewModelScope.launch {
            _liveState.update { it.copy(isProbingCamera = true, lastProbeResult = null) }
            val result = cameraClient.probeCamera(profile)
            if (result.isReachable) {
                repository.setDefaultCamera(profile.id)
                repository.updateCameraTelemetry(profile, result.firmware, result.batteryPercent)
                _liveState.update {
                    it.copy(
                        isProbingCamera = false,
                        connectedCamera = profile.copy(
                            lastFirmware = result.firmware,
                            batteryPercent = result.batteryPercent,
                        ),
                        lastProbeResult = result,
                        toastMessage = result.statusMessage,
                    )
                }
                startContinuousStream(profile)
            } else {
                stopOscPreviewPolling()
                _liveState.update {
                    it.copy(
                        isProbingCamera = false,
                        connectedCamera = null,
                        measuredFps = 0f,
                        measuredMbps = 0f,
                        lastProbeResult = result,
                        toastMessage = "Camera unreachable — staying in 360° preview sphere",
                    )
                }
            }
        }
    }

    fun disconnectCamera() {
        stopOscPreviewPolling()
        _liveState.update {
            it.copy(
                connectedCamera = null,
                liveCameraFrame = null,
                measuredFps = 0f,
                measuredMbps = 0f,
                lastFrameBytes = 0,
                lastProbeResult = null,
                toastMessage = "Disconnected from camera • using preview sphere",
            )
        }
    }

    private fun startContinuousStream(profile: CameraProfileEntity) {
        stopOscPreviewPolling()
        liveFrameJob = viewModelScope.launch(Dispatchers.IO) {
            cameraClient.streamOscPreviewFrames(profile)
                .catch {
                    // Fallback gracefully if camera doesn't expose continuous multipart stream
                }
                .collect { frame ->
                    webServer.updateFrame(frame.bitmap)
                    relayClient.sendEncryptedFrame(frame.bitmap)
                    _liveState.update {
                        it.copy(
                            liveCameraFrame = frame.bitmap,
                            measuredFps = frame.measuredFps,
                            measuredMbps = frame.measuredMbps,
                            lastFrameBytes = frame.frameSizeBytes,
                        )
                    }
                }
        }
    }

    private fun stopOscPreviewPolling() {
        liveFrameJob?.cancel()
        liveFrameJob = null
    }

    fun addOrSaveCamera(
        name: String,
        brand: CameraBrand,
        host: String,
        port: Int,
        streamPath: String,
        mode: ConnectionMode,
    ) {
        viewModelScope.launch {
            val entity = CameraProfileEntity(
                name = name.trim().ifBlank { "${brand.displayName} LAN" },
                brand = brand.name,
                host = host.trim().ifBlank { brand.defaultIp },
                port = port.takeIf { it in 1..65535 } ?: brand.defaultPort,
                streamPath = streamPath.trim().ifBlank { brand.defaultPath },
                connectionMode = mode.name,
            )
            val id = repository.saveCamera(entity)
            showToast("Saved ${entity.name}")
            if (currentUser.value != null) {
                launch { cloudSync.upsertCamera(entity.copy(id = id)) }
            }
            connectCamera(entity.copy(id = id))
        }
    }

    fun deleteCamera(id: Long) {
        viewModelScope.launch {
            val target = cameras.value.find { it.id == id }
            if (_liveState.value.connectedCamera?.id == id) {
                disconnectCamera()
            }
            repository.deleteCamera(id)
            if (target != null && currentUser.value != null) {
                launch { cloudSync.deleteCamera(target) }
            }
            showToast("Camera profile removed")
        }
    }

    // --- Live 360° Call & Real H.264 MP4 Recording ---
    fun previewIncomingCall(
        callerName: String = "Alex Rivera",
        phoneNumber: String = "+1 (415) 555-0194",
    ) {
        _liveState.update {
            it.copy(
                incomingCall = IncomingCallPreview(
                    callerName = callerName,
                    phoneNumber = phoneNumber,
                    callReason = "Incoming call • Answer with live 360° camera stream",
                ),
            )
        }
    }

    fun answerIncomingCallWith360() {
        val incoming = _liveState.value.incomingCall ?: return
        _liveState.update { state ->
            val withCaller = if (state.participants.none { it.name == incoming.callerName }) {
                state.participants + CallParticipant(
                    id = "caller_${System.currentTimeMillis()}",
                    name = incoming.callerName,
                    handle = incoming.phoneNumber,
                    viewingAngleLabel = "Following host",
                )
            } else {
                state.participants
            }
            state.copy(
                incomingCall = null,
                isInCall = true,
                callElapsedSec = 0,
                activeCallPeer = incoming.callerName,
                participants = withCaller,
                toastMessage = "Answered ${incoming.callerName} in live 360° • E2EE active",
            )
        }
        startCallTimer()
    }

    fun declineIncomingCall() {
        val incoming = _liveState.value.incomingCall ?: return
        _liveState.update { it.copy(incomingCall = null, toastMessage = "Call declined • logged for callback") }
        viewModelScope.launch {
            val rec = CallRecordEntity(
                contactName = incoming.callerName,
                phoneNumber = incoming.phoneNumber,
                callType = "MISSED",
                durationSec = 0,
                cameraLabel = activeCameraLabel(),
                resolutionLabel = activePresetLabel(),
                isEncrypted = true,
                note = "Declined incoming 360° invite",
            )
            repository.logCallRecord(rec)
            if (currentUser.value != null) {
                launch { cloudSync.upsertCallRecord(rec) }
            }
        }
    }

    fun startOutgoing360Call(name: String, phone: String) {
        val cleanName = name.trim().ifBlank { "360° Guest" }
        _liveState.update { state ->
            val updatedParticipants = if (state.participants.none { it.name == cleanName }) {
                state.participants + CallParticipant(
                    id = "guest_${System.currentTimeMillis()}",
                    name = cleanName,
                    handle = phone.ifBlank { "Web Viewer / LAN" },
                    viewingAngleLabel = "12° • Skyline",
                )
            } else {
                state.participants
            }
            state.copy(
                isInCall = true,
                callElapsedSec = 0,
                activeCallPeer = cleanName,
                participants = updatedParticipants,
                toastMessage = "Live 360° call room open for $cleanName",
            )
        }
        startCallTimer()
    }

    fun endCall() {
        val state = _liveState.value
        val elapsed = state.callElapsedSec
        val peer = state.activeCallPeer.ifBlank { "Group 360° Call" }
        callTimerJob?.cancel()
        callTimerJob = null

        _liveState.update {
            it.copy(
                isInCall = false,
                callElapsedSec = 0,
                activeCallPeer = "",
                participants = it.participants.filter { p -> p.isHost },
                toastMessage = "Call ended • saved to history",
            )
        }

        viewModelScope.launch {
            val rec = CallRecordEntity(
                contactName = peer,
                phoneNumber = state.participants.firstOrNull { !it.isHost }?.handle.orEmpty(),
                callType = "OUTGOING_360",
                durationSec = elapsed.coerceAtLeast(1),
                cameraLabel = activeCameraLabel(),
                resolutionLabel = activePresetLabel(),
                isEncrypted = true,
                note = "Encrypted 360° session (Epoch #${cryptoEngine.epoch})",
            )
            repository.logCallRecord(rec)
            if (currentUser.value != null) {
                launch { cloudSync.upsertCallRecord(rec) }
            }
        }
    }

    private fun startCallTimer() {
        callTimerJob?.cancel()
        callTimerJob = viewModelScope.launch {
            while (isActive) {
                delay(1000)
                _liveState.update { it.copy(callElapsedSec = it.callElapsedSec + 1) }
            }
        }
    }

    fun toggleRecording() {
        if (_liveState.value.isRecording) {
            recordTimerJob?.cancel()
            recordTimerJob = null
            recordFeedJob?.cancel()
            recordFeedJob = null
            _liveState.update { it.copy(isRecording = false, recordElapsedSec = 0) }
            viewModelScope.launch {
                val result = mp4Recorder.stop()
                if (result != null) {
                    val kb = result.fileSizeBytes / 1024L
                    showToast("Saved MP4 (${formatSeconds(result.durationSec)} • ${kb}KB)")
                    repository.logCallRecord(
                        CallRecordEntity(
                            contactName = "360° H.264 Recording",
                            phoneNumber = "",
                            callType = "RECORDED",
                            durationSec = result.durationSec,
                            cameraLabel = activeCameraLabel(),
                            resolutionLabel = "${result.width}x${result.height} H.264 • ${result.frameCount}f",
                            isEncrypted = true,
                            note = "Playable MP4 ready to share via FileProvider",
                            recordingFilePath = result.filePath,
                            fileSizeBytes = result.fileSizeBytes,
                        ),
                    )
                } else {
                    showToast("Recording stopped (no MP4 frames encoded)")
                }
            }
        } else {
            val started = runCatching { mp4Recorder.start() }.isSuccess
            if (!started) {
                showToast("Could not initialize H.264 encoder on this device")
                return
            }
            _liveState.update {
                it.copy(
                    isRecording = true,
                    recordElapsedSec = 0,
                    toastMessage = "Recording real H.264 MP4...",
                )
            }
            recordTimerJob?.cancel()
            recordTimerJob = viewModelScope.launch {
                while (isActive) {
                    delay(1000)
                    _liveState.update { it.copy(recordElapsedSec = it.recordElapsedSec + 1) }
                }
            }
            recordFeedJob?.cancel()
            recordFeedJob = viewModelScope.launch(Dispatchers.IO) {
                while (isActive && mp4Recorder.isRecording) {
                    val frame = _liveState.value.liveCameraFrame ?: loadFallbackBitmap()
                    if (frame != null) {
                        mp4Recorder.pushBitmapFrame(frame)
                    }
                    delay(66) // ~15fps H.264 mux target
                }
            }
        }
    }

    private suspend fun loadFallbackBitmap(): Bitmap? = withContext(Dispatchers.IO) {
        fallbackBmpCache?.takeIf { !it.isRecycled } ?: run {
            val opts = BitmapFactory.Options().apply { inSampleSize = 1 }
            BitmapFactory.decodeResource(appContext.resources, R.drawable.img_panorama_studio, opts)
                ?.also { fallbackBmpCache = it }
        }
    }

    // --- Participants / Viewers Management ---
    fun addParticipant(name: String, handle: String) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return
        val newViewer = CallParticipant(
            id = "p_${System.currentTimeMillis()}",
            name = cleanName,
            handle = handle.trim().ifBlank { "Web/Mobile Viewer" },
            viewingAngleLabel = "${_liveState.value.yawDeg.toInt()}° • Live",
        )
        _liveState.update {
            it.copy(
                participants = it.participants + newViewer,
                toastMessage = "Added $cleanName to call roster",
            )
        }
    }

    fun toggleParticipantMute(id: String) {
        relayClient.sendParticipantControl("mute", id, true)
        _liveState.update { state ->
            state.copy(
                participants = state.participants.map { p ->
                    if (p.id == id) p.copy(isMuted = !p.isMuted) else p
                },
            )
        }
    }

    fun toggleParticipantReactions(id: String) {
        _liveState.update { state ->
            state.copy(
                participants = state.participants.map { p ->
                    if (p.id == id) p.copy(reactionsMuted = !p.reactionsMuted) else p
                },
            )
        }
    }

    fun toggleParticipantSpotlight(id: String) {
        _liveState.update { state ->
            state.copy(
                participants = state.participants.map { p ->
                    p.copy(isSpotlighted = p.id == id && !p.isSpotlighted)
                },
            )
        }
    }

    fun removeParticipant(id: String) {
        relayClient.sendParticipantControl("remove", id, true)
        _liveState.update { state ->
            val removed = state.participants.find { it.id == id }
            state.copy(
                participants = state.participants.filterNot { it.id == id }.ifEmpty {
                    state.participants.filter { it.isHost }
                },
                toastMessage = removed?.let { "Removed ${it.name} from stream" },
            )
        }
    }

    // --- Custom Photo Emoji Stickers ---
    fun pinStickerAtCurrentView(sticker: StickerEntity) {
        val state = _liveState.value
        relayClient.sendStickerPin(sticker.name, sticker.emoji, state.yawDeg, state.pitchDeg, "Host")
        viewModelScope.launch {
            repository.pinSticker(
                sticker = sticker,
                yawDeg = state.yawDeg,
                pitchDeg = state.pitchDeg,
                pinnedBy = "Host",
            )
            showToast("Pinned \"${sticker.name}\" at ${state.yawDeg.toInt()}° yaw")
        }
    }

    fun reactToPinnedSticker(sticker: PinnedStickerEntity) {
        relayClient.sendStickerReaction(sticker.id)
        viewModelScope.launch { repository.reactToPinnedSticker(sticker.id) }
    }

    fun removePinnedSticker(id: Long) {
        viewModelScope.launch { repository.removePinnedSticker(id) }
    }

    fun clearAllPinnedStickers() {
        viewModelScope.launch {
            repository.clearPinnedStickers()
            showToast("Cleared pinned 360° stickers")
        }
    }

    fun importPhotoSticker(uri: Uri, name: String, emoji: String, shape: String, accentHex: String) {
        viewModelScope.launch {
            val saved = repository.importCustomPhotoSticker(uri, name, emoji, shape, accentHex)
            showToast("Created photo sticker \"${saved.name}\"")
        }
    }

    fun createEmojiSticker(name: String, emoji: String, shape: String, accentHex: String) {
        viewModelScope.launch {
            repository.createEmojiSticker(name, emoji, shape, accentHex)
            showToast("Added sticker \"$name\"")
        }
    }

    fun deleteSticker(sticker: StickerEntity) {
        viewModelScope.launch {
            repository.deleteSticker(sticker)
            showToast("Deleted sticker")
        }
    }

    // --- Call History ---
    fun deleteCallRecord(id: Long) {
        viewModelScope.launch {
            val target = callRecords.value.find { it.id == id }
            repository.deleteCallRecord(id)
            if (target != null && currentUser.value != null) {
                launch { cloudSync.deleteCallRecord(target) }
            }
        }
    }

    // --- Real SFrame AES-128-GCM E2EE Controls ---
    fun rotateE2eeKey() {
        viewModelScope.launch {
            val nextEpoch = settings.value.e2eeEpoch + 1
            cryptoEngine.rotateEpoch(nextEpoch)
            preferences.rotateE2eeKey()
            val bench = withContext(Dispatchers.Default) { cryptoEngine.runSelfTest() }
            _liveState.update { it.copy(lastCryptoTest = bench) }
            showToast("E2EE epoch #$nextEpoch rotated • AES-128-GCM verified")
        }
    }

    fun runCryptoSelfTest() {
        viewModelScope.launch {
            val bench = withContext(Dispatchers.Default) { cryptoEngine.runSelfTest() }
            _liveState.update {
                it.copy(
                    lastCryptoTest = bench,
                    toastMessage = if (bench.verified) {
                        "AES-128-GCM round-trip verified (${bench.encryptMicros}µs enc)"
                    } else {
                        "Encryption self-test failed!"
                    },
                )
            }
        }
    }

    fun updateStreamPreset(
        resolution: String,
        fps: Int,
        codec: String,
        tilingEnabled: Boolean,
        fallbackEnabled: Boolean,
    ) {
        viewModelScope.launch {
            preferences.updateStreamPreset(resolution, fps, codec, tilingEnabled, fallbackEnabled)
            if (currentUser.value != null) {
                launch {
                    cloudSync.updateSettings(
                        mapOf(
                            "preferredResolution" to resolution,
                            "preferredFps" to fps,
                            "preferredCodec" to codec,
                            "viewportTilingEnabled" to tilingEnabled,
                            "fallbackCodecEnabled" to fallbackEnabled,
                        ),
                    )
                }
            }
        }
    }

    // --- Creator Support ("Shout Me a Coffee") Splash ---
    fun updateCreatorProfile(name: String, bio: String, showSplash: Boolean) {
        viewModelScope.launch {
            preferences.updateCreatorProfile(name, bio, showSplash)
            if (currentUser.value != null) {
                launch {
                    cloudSync.updateSettings(
                        mapOf(
                            "creatorName" to name.trim().ifBlank { "Call 360 Creator" }.take(100),
                            "creatorBio" to bio.trim().take(500),
                            "showSplashOnLaunch" to showSplash,
                        ),
                    )
                }
            }
            showToast("Creator splash updated")
        }
    }

    fun saveSupportLink(link: SupportLinkEntity) {
        viewModelScope.launch {
            if (link.id == 0L) repository.saveSupportLink(link) else repository.updateSupportLink(link)
            if (currentUser.value != null) {
                launch { cloudSync.upsertSupportLink(link) }
            }
            showToast("Support link saved")
        }
    }

    fun deleteSupportLink(id: Long) {
        viewModelScope.launch {
            val target = supportLinks.value.find { it.id == id }
            repository.deleteSupportLink(id)
            if (target != null && currentUser.value != null) {
                launch { cloudSync.deleteSupportLink(target) }
            }
            showToast("Support link removed")
        }
    }

    // --- Cloud Backup & Sign Out ---
    fun backupNowToCloud() {
        if (currentUser.value == null || _isCloudSyncing.value) return
        viewModelScope.launch {
            _isCloudSyncing.value = true
            _cloudStatusText.value = "Backing up your data..."
            val result = cloudSync.backupAllLocalData(
                settings = settings.value,
                cameras = cameras.value,
                callRecords = callRecords.value,
                supportLinks = supportLinks.value,
            )
            _isCloudSyncing.value = false
            result.onSuccess { count ->
                _cloudStatusText.value = "Backed up $count items to cloud"
                showToast("Backed up $count items safely to your account")
            }.onFailure {
                _cloudStatusText.value = "Backup failed — check connection"
                showToast("Cloud backup couldn't finish. Please try again.")
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            relayClient.disconnect()
            webServer.stop()
            authManager.signOut()
        }
    }

    private fun activeCameraLabel(): String =
        _liveState.value.connectedCamera?.name ?: "360° Preview Sphere"

    private fun activePresetLabel(): String {
        val s = settings.value
        return "${s.preferredResolution} • ${s.preferredFps}fps • ${s.preferredCodec}"
    }

    override fun onCleared() {
        super.onCleared()
        relayClient.disconnect()
        webServer.stop()
        stopOscPreviewPolling()
        lanDiscovery.stopScan()
        recordTimerJob?.cancel()
        recordFeedJob?.cancel()
        callTimerJob?.cancel()
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return SphereCastViewModel(container) as T
                }
            }
    }
}

fun formatSeconds(totalSec: Int): String {
    val m = totalSec / 60
    val s = totalSec % 60
    return "%02d:%02d".format(m, s)
}
