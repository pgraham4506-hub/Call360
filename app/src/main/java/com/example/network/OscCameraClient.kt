package com.example.network

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.data.CameraBrand
import com.example.data.CameraProfileEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

    suspend fun probeCamera(profile: CameraProfileEntity): CameraProbeResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val baseUrl = "http://${profile.host}:${profile.port}"

        // Step 1: Quick TCP reachability check so non-HTTP RTSP cameras (port 554) also work cleanly.
        val tcpReachable = try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(profile.host, profile.port), 1800)
                true
            }
        } catch (_: Exception) {
            false
        }

        if (!tcpReachable) {
            val elapsed = System.currentTimeMillis() - start
            return@withContext CameraProbeResult(
                isReachable = false,
                statusMessage = "Unreachable at ${profile.host}:${profile.port}",
                latencyMs = elapsed,
                protocolUsed = profile.cameraBrand.protocolLabel,
                fallbackTip = profile.cameraBrand.wlanGuide,
            )
        }

        // Step 2: Brand-specific API handshake
        return@withContext when (profile.cameraBrand) {
            CameraBrand.RICOH_THETA, CameraBrand.GENERIC_OSC -> probeOsc(baseUrl, profile, start)
            CameraBrand.GOPRO_MAX -> probeSimpleHttp(
                url = "$baseUrl/gopro/camera/state",
                fallbackLabel = "Open GoPro HTTP",
                start = start,
                profile = profile,
            )
            CameraBrand.INSTA360 -> probeSimpleHttp(
                url = "$baseUrl${profile.streamPath}",
                fallbackLabel = "Insta360 WLAN HTTP/RTSP",
                start = start,
                profile = profile,
            )
            CameraBrand.KANDAO, CameraBrand.RTSP_ONVIF -> {
                val elapsed = System.currentTimeMillis() - start
                CameraProbeResult(
                    isReachable = true,
                    statusMessage = "RTSP/ONVIF port ${profile.port} open — ready for live ingest",
                    modelInfo = profile.cameraBrand.displayName,
                    latencyMs = elapsed,
                    protocolUsed = if (profile.port == 554) "RTSP / TCP" else "HTTP / ONVIF",
                )
            }
        }
    }

    private fun probeOsc(baseUrl: String, profile: CameraProfileEntity, start: Long): CameraProbeResult {
        return try {
            val infoReq = Request.Builder()
                .url("$baseUrl/osc/info")
                .get()
                .build()
            val infoBody = httpClient.newCall(infoReq).execute().use { resp ->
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
                httpClient.newCall(stateReq).execute().use { resp ->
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
                protocolUsed = "OSC v2.1 HTTP",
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
    ): CameraProbeResult {
        return try {
            val req = Request.Builder().url(url).get().build()
            httpClient.newCall(req).execute().use { resp ->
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
            val payload = """{"name":"camera.getLivePreview"}""".toRequestBody(jsonMediaType)
            val req = Request.Builder()
                .url("http://${profile.host}:${profile.port}/osc/commands/execute")
                .post(payload)
                .build()

            httpClient.newCall(req).execute().use { resp ->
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
     */
    fun streamOscPreviewFrames(profile: CameraProfileEntity): kotlinx.coroutines.flow.Flow<CameraStreamFrame> =
        kotlinx.coroutines.flow.flow {
            val streamClient = httpClient.newBuilder()
                .readTimeout(0, TimeUnit.MILLISECONDS) // continuous multipart stream
                .build()

            val payload = """{"name":"camera.getLivePreview"}""".toRequestBody(jsonMediaType)
            val req = if (profile.cameraBrand == CameraBrand.RICOH_THETA || profile.cameraBrand == CameraBrand.GENERIC_OSC) {
                Request.Builder()
                    .url("http://${profile.host}:${profile.port}/osc/commands/execute")
                    .post(payload)
                    .build()
            } else {
                Request.Builder()
                    .url("http://${profile.host}:${profile.port}${profile.streamPath}")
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
