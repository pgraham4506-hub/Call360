package com.example.network

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.data.CameraBrand
import com.example.data.CameraProfileEntity
import com.example.data.ConnectionMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URI
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit

data class CameraProbeResult(
    val isReachable: Boolean,
    val statusMessage: String,
    val modelInfo: String = "",
    val firmware: String = "",
    val batteryPercent: Int? = null,
    val latencyMs: Long = 0L,
    val protocolUsed: String = "",
    val fallbackTip: String? = null,
)

/**
 * Multi-brand 360° camera WLAN client supporting:
 * - Ricoh Theta & Universal Open Spherical Camera (OSC v2.1: /osc/info, /osc/state, camera.getLivePreview)
 * - GoPro MAX (Open GoPro HTTP)
 * - Insta360 / Kandao / Generic RTSP & HTTP preview probes via TCP/HTTP reachability
 */
class OscCameraClient {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(2500, TimeUnit.MILLISECONDS)
        .readTimeout(3500, TimeUnit.MILLISECONDS)
        .writeTimeout(2500, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(false)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val remoteHttpClient = OkHttpClient.Builder()
        .connectTimeout(5500, TimeUnit.MILLISECONDS)
        .readTimeout(7500, TimeUnit.MILLISECONDS)
        .writeTimeout(5500, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private fun resolveEndpoint(profile: CameraProfileEntity): ResolvedEndpoint {
        val rawHost = profile.host.trim()
        val hasScheme = rawHost.contains("://")
        val uri = if (hasScheme) runCatching { URI(rawHost) }.getOrNull() else null

        val scheme = when {
            uri?.scheme != null -> uri.scheme.lowercase()
            profile.mode == ConnectionMode.REMOTE_HTTPS -> "https"
            else -> "http"
        }
        val cleanHost = uri?.host?.takeIf { it.isNotBlank() }
            ?: rawHost.substringAfter("://").substringBefore("/").substringBefore(":")
        val defaultPortForScheme = when (scheme) {
            "https", "wss", "rtsps" -> 443
            "rtsp" -> 554
            else -> profile.cameraBrand.defaultPort
        }
        val cleanPort = when {
            uri != null && uri.port in 1..65535 -> uri.port
            profile.port in 1..65535 -> profile.port
            else -> defaultPortForScheme
        }
        val normalizedPath = when {
            uri?.rawPath?.isNotBlank() == true && uri.rawPath != "/" -> uri.rawPath
            profile.streamPath.isBlank() -> profile.cameraBrand.defaultPath
            profile.streamPath.startsWith("/") -> profile.streamPath
            else -> "/${profile.streamPath}"
        }
        val omitPort = (scheme == "https" && cleanPort == 443) || (scheme == "http" && cleanPort == 80)
        val baseUrl = if (omitPort) "$scheme://$cleanHost" else "$scheme://$cleanHost:$cleanPort"
        val fullUrl = "$baseUrl$normalizedPath"
        return ResolvedEndpoint(
            scheme = scheme,
            host = cleanHost,
            port = cleanPort,
            path = normalizedPath,
            baseUrl = baseUrl,
            fullUrl = fullUrl,
        )
    }

    private fun clientFor(profile: CameraProfileEntity): OkHttpClient =
        if (profile.mode.isRemote) remoteHttpClient else httpClient

    private fun tcpTimeoutMs(profile: CameraProfileEntity): Int =
        if (profile.mode.isRemote) 4500 else 1800

    suspend fun probeCamera(profile: CameraProfileEntity): CameraProbeResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val endpoint = resolveEndpoint(profile)
        val activeClient = clientFor(profile)

        if (endpoint.host.isBlank()) {
            return@withContext CameraProbeResult(
                isReachable = false,
                statusMessage = "Invalid camera host or URL",
                latencyMs = System.currentTimeMillis() - start,
                protocolUsed = profile.mode.label,
                fallbackTip = "Enter a valid IP (e.g. 100.x.x.x) or HTTPS URL (e.g. https://cam.example.com).",
            )
        }

        // Step 1: Quick TCP reachability check so non-HTTP RTSP/WSS cameras also work cleanly.
        val tcpReachable = try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(endpoint.host, endpoint.port), tcpTimeoutMs(profile))
                true
            }
        } catch (_: Exception) {
            false
        }

        if (!tcpReachable) {
            val elapsed = System.currentTimeMillis() - start
            val remoteHint = when (profile.mode) {
                ConnectionMode.REMOTE_VPN -> "Verify Tailscale/WireGuard is active on both devices and the camera's private VPN IP is correct."
                ConnectionMode.REMOTE_HTTPS -> "Confirm your HTTPS tunnel or reverse proxy is running and reachable on port ${endpoint.port}."
                else -> profile.cameraBrand.wlanGuide
            }
            return@withContext CameraProbeResult(
                isReachable = false,
                statusMessage = "Unreachable at ${endpoint.host}:${endpoint.port}",
                latencyMs = elapsed,
                protocolUsed = "${endpoint.scheme.uppercase()} • ${profile.mode.label}",
                fallbackTip = remoteHint,
            )
        }

        // Step 2: Handle WSS / RTSP / RTSPS remote schemes directly
        if (endpoint.scheme == "wss" || endpoint.scheme == "ws") {
            return@withContext CameraProbeResult(
                isReachable = true,
                statusMessage = "WebSocket endpoint reachable (${endpoint.host}:${endpoint.port})",
                modelInfo = profile.cameraBrand.displayName,
                latencyMs = System.currentTimeMillis() - start,
                protocolUsed = endpoint.scheme.uppercase(),
                fallbackTip = "To join an encrypted WSS live room with audio & stickers, paste this URL in Calls > Cross-Internet Calling.",
            )
        }
        if (endpoint.scheme == "rtsp" || endpoint.scheme == "rtsps") {
            return@withContext CameraProbeResult(
                isReachable = true,
                statusMessage = "${endpoint.scheme.uppercase()} port ${endpoint.port} open — ready for external ingest",
                modelInfo = profile.cameraBrand.displayName,
                latencyMs = System.currentTimeMillis() - start,
                protocolUsed = endpoint.scheme.uppercase(),
                fallbackTip = "Live in-app sphere preview decodes HTTP/HTTPS MJPEG & OSC directly. Use a bridge for RTSP→MJPEG/WSS.",
            )
        }

        // Step 3: Brand-specific HTTP/HTTPS API handshake
        return@withContext when (profile.cameraBrand) {
            CameraBrand.RICOH_THETA, CameraBrand.GENERIC_OSC -> probeOsc(endpoint.baseUrl, profile, start, activeClient)
            CameraBrand.GOPRO_MAX -> probeSimpleHttp(
                url = "${endpoint.baseUrl}/gopro/camera/state",
                fallbackLabel = "Open GoPro ${endpoint.scheme.uppercase()}",
                start = start,
                profile = profile,
                client = activeClient,
            )
            CameraBrand.INSTA360 -> probeSimpleHttp(
                url = endpoint.fullUrl,
                fallbackLabel = "Insta360 ${endpoint.scheme.uppercase()}",
                start = start,
                profile = profile,
                client = activeClient,
            )
            CameraBrand.KANDAO, CameraBrand.RTSP_ONVIF -> {
                if (profile.mode == ConnectionMode.REMOTE_HTTPS || endpoint.scheme == "https") {
                    probeSimpleHttp(
                        url = endpoint.fullUrl,
                        fallbackLabel = "Remote HTTPS Stream",
                        start = start,
                        profile = profile,
                        client = activeClient,
                    )
                } else {
                    val elapsed = System.currentTimeMillis() - start
                    CameraProbeResult(
                        isReachable = true,
                        statusMessage = "RTSP/ONVIF port ${endpoint.port} open — ready for live ingest",
                        modelInfo = profile.cameraBrand.displayName,
                        latencyMs = elapsed,
                        protocolUsed = if (endpoint.port == 554) "RTSP / TCP" else "HTTP / ONVIF",
                    )
                }
            }
        }
    }

    private fun probeOsc(
        baseUrl: String,
        profile: CameraProfileEntity,
        start: Long,
        client: OkHttpClient,
    ): CameraProbeResult {
        return try {
            val infoReq = Request.Builder()
                .url("$baseUrl/osc/info")
                .get()
                .build()
            val infoBody = client.newCall(infoReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val elapsed = System.currentTimeMillis() - start
                    return CameraProbeResult(
                        isReachable = true,
                        statusMessage = "Host reachable (HTTP ${resp.code}), OSC handshake pending",
                        latencyMs = elapsed,
                        protocolUsed = "OSC v2.1",
                        fallbackTip = "Confirm camera firmware supports Open Spherical Camera API v2.",
                    )
                }
                resp.body?.string().orEmpty()
            }

            val infoJson = JSONObject(infoBody)
            val manufacturer = infoJson.optString("manufacturer", "360° Camera")
            val model = infoJson.optString("model", profile.cameraBrand.displayName)
            val firmware = infoJson.optString("firmwareVersion", "")

            // Attempt /osc/state for real battery reading
            var battery: Int? = null
            runCatching {
                val stateReq = Request.Builder()
                    .url("$baseUrl/osc/state")
                    .post("{}".toRequestBody(jsonMediaType))
                    .build()
                client.newCall(stateReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val stateObj = JSONObject(resp.body?.string().orEmpty())
                            .optJSONObject("state")
                        if (stateObj != null && stateObj.has("batteryLevel")) {
                            battery = (stateObj.getDouble("batteryLevel") * 100).toInt().coerceIn(0, 100)
                        }
                    }
                }
            }

            val elapsed = System.currentTimeMillis() - start
            CameraProbeResult(
                isReachable = true,
                statusMessage = "Connected to $manufacturer $model",
                modelInfo = "$manufacturer $model",
                firmware = firmware,
                batteryPercent = battery,
                latencyMs = elapsed,
                protocolUsed = if (baseUrl.startsWith("https")) "OSC v2.1 HTTPS" else "OSC v2.1 HTTP",
            )
        } catch (e: Exception) {
            val elapsed = System.currentTimeMillis() - start
            CameraProbeResult(
                isReachable = false,
                statusMessage = "OSC error: ${e.message ?: "invalid response"}",
                latencyMs = elapsed,
                protocolUsed = "OSC v2.1",
                fallbackTip = "Switching to Generic HTTP/MJPEG fallback probe may restore preview.",
            )
        }
    }

    private fun probeSimpleHttp(
        url: String,
        fallbackLabel: String,
        start: Long,
        profile: CameraProfileEntity,
        client: OkHttpClient,
    ): CameraProbeResult {
        return try {
            val req = Request.Builder().url(url).get().build()
            client.newCall(req).execute().use { resp ->
                val elapsed = System.currentTimeMillis() - start
                CameraProbeResult(
                    isReachable = true,
                    statusMessage = "Socket open — HTTP ${resp.code} from ${profile.cameraBrand.displayName}",
                    modelInfo = profile.cameraBrand.displayName,
                    latencyMs = elapsed,
                    protocolUsed = fallbackLabel,
                )
            }
        } catch (e: Exception) {
            val elapsed = System.currentTimeMillis() - start
            CameraProbeResult(
                isReachable = true,
                statusMessage = "Port ${profile.port} open (non-HTTP stream: ${e.javaClass.simpleName})",
                modelInfo = profile.cameraBrand.displayName,
                latencyMs = elapsed,
                protocolUsed = "RTSP / Raw Fallback",
            )
        }
    }

    /**
     * Reads a single JPEG frame from an OSC `camera.getLivePreview` MJPEG multipart stream.
     * Used when a real Ricoh Theta / OSC camera is paired on the local WLAN.
     */
    suspend fun fetchOscPreviewFrame(profile: CameraProfileEntity): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val endpoint = resolveEndpoint(profile)
            val payload = """{"name":"camera.getLivePreview"}""".toRequestBody(jsonMediaType)
            val req = Request.Builder()
                .url("${endpoint.baseUrl}/osc/commands/execute")
                .post(payload)
                .build()

            clientFor(profile).newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val stream = resp.body?.byteStream() ?: return@withContext null
                val out = ByteArrayOutputStream()
                var prev = -1
                var capturing = false
                var readCount = 0
                val maxBytes = 1_500_000

                while (readCount < maxBytes) {
                    val b = stream.read()
                    if (b == -1) break
                    readCount++
                    if (!capturing) {
                        if (prev == 0xFF && b == 0xD8) {
                            capturing = true
                            out.write(0xFF)
                            out.write(0xD8)
                        }
                    } else {
                        out.write(b)
                        if (prev == 0xFF && b == 0xD9) {
                            val bytes = out.toByteArray()
                            return@withContext BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        }
                    }
                    prev = b
                }
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Persistent streaming MJPEG reader emitting decoded Bitmaps plus real measured FPS & bitrate.
     * Supports local HTTP cameras, Mesh VPN private IPs, and TLS-encrypted HTTPS streams.
     */
    fun streamOscPreviewFrames(profile: CameraProfileEntity): kotlinx.coroutines.flow.Flow<CameraStreamFrame> =
        kotlinx.coroutines.flow.flow {
            val endpoint = resolveEndpoint(profile)
            if (endpoint.scheme != "http" && endpoint.scheme != "https") return@flow

            val streamClient = clientFor(profile).newBuilder()
                .readTimeout(0, TimeUnit.MILLISECONDS) // continuous multipart stream
                .build()

            val payload = """{"name":"camera.getLivePreview"}""".toRequestBody(jsonMediaType)
            val req = if (profile.cameraBrand == CameraBrand.RICOH_THETA || profile.cameraBrand == CameraBrand.GENERIC_OSC) {
                Request.Builder()
                    .url("${endpoint.baseUrl}/osc/commands/execute")
                    .post(payload)
                    .build()
            } else {
                Request.Builder()
                    .url(endpoint.fullUrl)
                    .get()
                    .build()
            }

            streamClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@flow
                val stream = resp.body?.byteStream() ?: return@flow
                val out = ByteArrayOutputStream(128 * 1024)
                var prev = -1
                var capturing = false
                var windowStart = System.currentTimeMillis()
                var framesInWindow = 0
                var bytesInWindow = 0L
                var currentFps = 0f
                var currentMbps = 0f

                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val count = stream.read(buffer)
                    if (count <= 0) break
                    for (i in 0 until count) {
                        val b = buffer[i].toInt() and 0xFF
                        if (!capturing) {
                            if (prev == 0xFF && b == 0xD8) {
                                capturing = true
                                out.reset()
                                out.write(0xFF)
                                out.write(0xD8)
                            }
                        } else {
                            out.write(b)
                            if (prev == 0xFF && b == 0xD9) {
                                val bytes = out.toByteArray()
                                capturing = false
                                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                if (bmp != null) {
                                    framesInWindow++
                                    bytesInWindow += bytes.size
                                    val now = System.currentTimeMillis()
                                    val dt = now - windowStart
                                    if (dt >= 1000L) {
                                        currentFps = framesInWindow * 1000f / dt
                                        currentMbps = (bytesInWindow * 8f) / (dt * 1000f)
                                        framesInWindow = 0
                                        bytesInWindow = 0L
                                        windowStart = now
                                    }
                                    emit(
                                        CameraStreamFrame(
                                            bitmap = bmp,
                                            frameSizeBytes = bytes.size,
                                            measuredFps = currentFps,
                                            measuredMbps = currentMbps,
                                        ),
                                    )
                                }
                            } else if (out.size() > 2_500_000) {
                                capturing = false
                                out.reset()
                            }
                        }
                        prev = b
                    }
                }
            }
        }
}

data class CameraStreamFrame(
    val bitmap: Bitmap,
    val frameSizeBytes: Int,
    val measuredFps: Float,
    val measuredMbps: Float,
)

private data class ResolvedEndpoint(
    val scheme: String,
    val host: String,
    val port: Int,
    val path: String,
    val baseUrl: String,
    val fullUrl: String,
)
