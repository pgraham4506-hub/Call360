package com.example.network

import android.graphics.Bitmap
import com.example.data.PinnedStickerEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

data class WebViewerSnapshot(
    val cameraLabel: String,
    val e2eeFingerprint: String,
    val e2eeEpoch: Int,
    val streamFps: Float,
    val bitrateMbps: Float,
    val hostYaw: Float,
    val hostPitch: Float,
    val pinnedStickers: List<PinnedStickerEntity>,
)

/**
 * Real embedded HTTP server (port 8088) serving a live interactive HTML5 360° Web Viewer
 * on the local Wi-Fi network so laptops, tablets, and phones can watch and react in real time
 * without needing any external cloud server.
 */
class LanWebViewerServer(
    private val port: Int = DEFAULT_PORT,
    private val onViewerReact: (stickerId: Long) -> Unit,
    private val onViewerDropEmoji: (label: String, emoji: String) -> Unit,
    private val onStateProvider: () -> WebViewerSnapshot,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverJob: Job? = null
    private var serverSocket: ServerSocket? = null

    private val latestJpeg = AtomicReference<ByteArray?>(null)
    private val activeClients = AtomicInteger(0)

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _viewerCount = MutableStateFlow(0)
    val viewerCount: StateFlow<Int> = _viewerCount.asStateFlow()

    private val _serverError = MutableStateFlow<String?>(null)
    val serverError: StateFlow<String?> = _serverError.asStateFlow()

    fun updateFrame(bitmap: Bitmap) {
        if (!_isRunning.value) return
        val out = ByteArrayOutputStream(64 * 1024)
        runCatching {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 76, out)
            latestJpeg.set(out.toByteArray())
        }
    }

    fun start(fallbackJpeg: ByteArray? = null) {
        if (_isRunning.value) return
        if (fallbackJpeg != null) latestJpeg.set(fallbackJpeg)
        _serverError.value = null

        serverJob = scope.launch {
            try {
                val socket = ServerSocket(port)
                serverSocket = socket
                _isRunning.value = true
                while (isActive && !socket.isClosed) {
                    val client = socket.accept()
                    launch { handleClient(client) }
                }
            } catch (e: Exception) {
                if (_isRunning.value) {
                    _serverError.value = e.message ?: "Server stopped"
                }
            } finally {
                _isRunning.value = false
                activeClients.set(0)
                _viewerCount.value = 0
            }
        }
    }

    fun stop() {
        _isRunning.value = false
        runCatching { serverSocket?.close() }
        serverSocket = null
        serverJob?.cancel()
        serverJob = null
        activeClients.set(0)
        _viewerCount.value = 0
    }

    private suspend fun handleClient(socket: Socket) {
        socket.use { s ->
            runCatching {
                s.soTimeout = 10_000
                val input = BufferedInputStream(s.getInputStream())
                val output = BufferedOutputStream(s.getOutputStream())

                val headerBuilder = StringBuilder()
                var contentLength = 0
                while (true) {
                    val line = readLine(input) ?: return
                    if (line.isEmpty()) break
                    headerBuilder.appendLine(line)
                    if (line.lowercase().startsWith("content-length:")) {
                        contentLength = line.substringAfter(":").trim().toIntOrNull() ?: 0
                    }
                }
                val requestLine = headerBuilder.lines().firstOrNull() ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) return
                val method = parts[0]
                val rawPath = parts[1].substringBefore("?")

                val body = if (contentLength in 1..8192) {
                    val buf = ByteArray(contentLength)
                    var read = 0
                    while (read < contentLength) {
                        val n = input.read(buf, read, contentLength - read)
                        if (n <= 0) break
                        read += n
                    }
                    String(buf, 0, read, Charsets.UTF_8)
                } else ""

                when {
                    method == "GET" && (rawPath == "/" || rawPath == "/index.html") -> {
                        val html = buildWebViewerHtml().toByteArray(Charsets.UTF_8)
                        writeResponse(output, "200 OK", "text/html; charset=utf-8", html)
                    }

                    method == "GET" && rawPath == "/api/state" -> {
                        val snap = onStateProvider()
                        val json = JSONObject().apply {
                            put("camera", snap.cameraLabel)
                            put("epoch", snap.e2eeEpoch)
                            put("fingerprint", snap.e2eeFingerprint)
                            put("fps", snap.streamFps)
                            put("bitrateMbps", snap.bitrateMbps)
                            put("hostYaw", snap.hostYaw)
                            put("hostPitch", snap.hostPitch)
                            put("viewers", activeClients.get())
                            put(
                                "stickers",
                                JSONArray().apply {
                                    snap.pinnedStickers.forEach { st ->
                                        put(
                                            JSONObject().apply {
                                                put("id", st.id)
                                                put("label", st.label)
                                                put("emoji", st.emoji)
                                                put("yaw", st.yawDeg)
                                                put("pitch", st.pitchDeg)
                                                put("reactions", st.reactionCount)
                                                put("accent", st.accentHex)
                                            },
                                        )
                                    }
                                },
                            )
                        }.toString().toByteArray(Charsets.UTF_8)
                        writeResponse(output, "200 OK", "application/json", json)
                    }

                    method == "POST" && rawPath == "/api/react" -> {
                        val id = runCatching { JSONObject(body).optLong("id", -1L) }.getOrDefault(-1L)
                        if (id > 0) onViewerReact(id)
                        writeResponse(output, "200 OK", "application/json", """{"ok":true}""".toByteArray())
                    }

                    method == "POST" && rawPath == "/api/sticker" -> {
                        val obj = runCatching { JSONObject(body) }.getOrNull()
                        val label = URLDecoder.decode(obj?.optString("label", "Web Viewer") ?: "Web Viewer", "UTF-8")
                        val emoji = obj?.optString("emoji", "🔥") ?: "🔥"
                        onViewerDropEmoji(label.take(20), emoji.take(4))
                        writeResponse(output, "200 OK", "application/json", """{"ok":true}""".toByteArray())
                    }

                    method == "GET" && rawPath == "/frame.jpg" -> {
                        val jpeg = latestJpeg.get()
                        if (jpeg != null) {
                            writeResponse(output, "200 OK", "image/jpeg", jpeg)
                        } else {
                            writeResponse(output, "404 Not Found", "text/plain", "No frame".toByteArray())
                        }
                    }

                    method == "GET" && rawPath == "/stream.mjpeg" -> {
                        activeClients.incrementAndGet()
                        _viewerCount.value = activeClients.get()
                        try {
                            output.write(
                                (
                                    "HTTP/1.1 200 OK\r\n" +
                                        "Cache-Control: no-cache, no-store\r\n" +
                                        "Connection: close\r\n" +
                                        "Content-Type: multipart/x-mixed-replace; boundary=frame\r\n\r\n"
                                    ).toByteArray(Charsets.US_ASCII),
                            )
                            output.flush()
                            while (!s.isClosed && _isRunning.value) {
                                val frame = latestJpeg.get()
                                if (frame != null) {
                                    output.write(
                                        (
                                            "--frame\r\n" +
                                                "Content-Type: image/jpeg\r\n" +
                                                "Content-Length: ${frame.size}\r\n\r\n"
                                            ).toByteArray(Charsets.US_ASCII),
                                    )
                                    output.write(frame)
                                    output.write("\r\n".toByteArray(Charsets.US_ASCII))
                                    output.flush()
                                }
                                delay(100)
                            }
                        } finally {
                            _viewerCount.value = activeClients.decrementAndGet().coerceAtLeast(0)
                        }
                    }

                    else -> {
                        writeResponse(output, "404 Not Found", "text/plain", "Not Found".toByteArray())
                    }
                }
            }
        }
    }

    private fun readLine(input: BufferedInputStream): String? {
        val sb = StringBuilder()
        var found = false
        while (true) {
            val b = input.read()
            if (b == -1) return if (found) sb.toString() else null
            found = true
            if (b == '\n'.code) break
            if (b != '\r'.code) sb.append(b.toChar())
        }
        return sb.toString()
    }

    private fun writeResponse(output: BufferedOutputStream, status: String, contentType: String, body: ByteArray) {
        val headers = "HTTP/1.1 $status\r\n" +
            "Content-Type: $contentType\r\n" +
            "Content-Length: ${body.size}\r\n" +
            "Access-Control-Allow-Origin: *\r\n" +
            "Cache-Control: no-cache\r\n" +
            "Connection: close\r\n\r\n"
        output.write(headers.toByteArray(Charsets.US_ASCII))
        output.write(body)
        output.flush()
    }

    private fun buildWebViewerHtml(): String = """
<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no" />
<title>SphereCast 360° Web Viewer</title>
<style>
  *{box-sizing:border-box;margin:0;padding:0}
  body{background:#090C11;color:#F1F5F9;font-family:system-ui,-apple-system,sans-serif;overflow:hidden;height:100vh;display:flex;flex-direction:column}
  header{display:flex;justify-content:space-between;align-items:center;padding:12px 16px;background:rgba(16,21,30,.9);border-bottom:1px solid #2A3649;z-index:20}
  .brand{display:flex;align-items:center;gap:8px;font-weight:700;color:#22D3EE}
  .dot{width:8px;height:8px;border-radius:50%;background:#22C58B;display:inline-block}
  .meta{font-size:12px;color:#94A3B8;font-family:monospace}
  #stage{position:relative;flex:1;overflow:hidden;cursor:grab;touch-action:none}
  #stage:active{cursor:grabbing}
  canvas{width:100%;height:100%;display:block}
  #stickers{position:absolute;inset:0;pointer-events:none}
  .sticker{position:absolute;transform:translate(-50%,-50%);pointer-events:auto;background:rgba(16,21,30,.88);border:2px solid #22D3EE;border-radius:18px;padding:6px 10px;display:flex;align-items:center;gap:6px;cursor:pointer;box-shadow:0 6px 20px rgba(0,0,0,.5)}
  .sticker:active{transform:translate(-50%,-50%) scale(.92)}
  .bar{display:flex;justify-content:space-between;align-items:center;padding:10px 14px;background:rgba(16,21,30,.92);border-top:1px solid #2A3649;gap:10px;flex-wrap:wrap}
  button{background:#18202D;color:#F1F5F9;border:1px solid #2A3649;border-radius:12px;padding:8px 12px;font-weight:600;cursor:pointer}
  button:hover{border-color:#22D3EE}
  .reacts{display:flex;gap:6px}
</style>
</head>
<body>
<header>
  <div class="brand"><span class="dot"></span> SphereCast 360° Live</div>
  <div class="meta" id="meta">Connecting...</div>
</header>
<div id="stage">
  <canvas id="cv"></canvas>
  <div id="stickers"></div>
</div>
<div class="bar">
  <div class="meta" id="hud">Drag to look 360° • Scroll to zoom</div>
  <div class="reacts">
    <button onclick="drop('🔥','Fire!')">🔥</button>
    <button onclick="drop('☕','Coffee!')">☕</button>
    <button onclick="drop('🤯','Whoa!')">🤯</button>
    <button onclick="drop('👋','Hi!')">👋</button>
    <button onclick="yaw=0;pitch=0;fov=78">Reset</button>
  </div>
</div>
<script>
const cv = document.getElementById('cv'), ctx = cv.getContext('2d');
const stage = document.getElementById('stage');
const stLayer = document.getElementById('stickers');
let yaw = 0, pitch = 0, fov = 78, dragging = false, lx = 0, ly = 0;
let stickers = [];
const img = new Image();
img.src = '/stream.mjpeg';

function resize(){ cv.width = stage.clientWidth; cv.height = stage.clientHeight; }
window.addEventListener('resize', resize); resize();

stage.addEventListener('pointerdown', e => { dragging=true; lx=e.clientX; ly=e.clientY; });
window.addEventListener('pointerup', () => dragging=false);
window.addEventListener('pointermove', e => {
  if(!dragging) return;
  yaw = ((yaw - (e.clientX - lx) * 0.25 + 180) % 360 + 360) % 360 - 180;
  pitch = Math.max(-42, Math.min(42, pitch + (e.clientY - ly) * 0.18));
  lx = e.clientX; ly = e.clientY;
});
stage.addEventListener('wheel', e => {
  fov = Math.max(45, Math.min(115, fov + e.deltaY * 0.04));
}, {passive:true});

function wrapYaw(a){ let r=(a+180)%360; if(r<0)r+=360; return r-180; }

function render(){
  const w = cv.width, h = cv.height;
  ctx.fillStyle = '#090C11'; ctx.fillRect(0,0,w,h);
  if(img.naturalWidth > 0){
    const iw = img.naturalWidth, ih = img.naturalHeight;
    const hFrac = Math.max(0.24, Math.min(0.72, fov / 205));
    const sw = iw * hFrac;
    const sh = Math.max(ih*0.42, Math.min(ih*0.96, sw / (w/h)));
    const pFrac = (-pitch + 40) / 80;
    const sy = pFrac * Math.max(0, ih - sh);
    let sx = (((yaw + 180)/360) * iw - sw/2) % iw;
    if(sx < 0) sx += iw;
    const firstW = Math.min(iw - sx, sw);
    const dstW = (firstW / sw) * w;
    ctx.drawImage(img, sx, sy, firstW, sh, 0, 0, dstW, h);
    if(sw - firstW > 1){
      ctx.drawImage(img, 0, sy, sw - firstW, sh, dstW, 0, w - dstW, h);
    }
  }
  stLayer.innerHTML = '';
  const halfH = fov * 0.55;
  const halfV = fov * (h/w) * 0.48;
  stickers.forEach(s => {
    const dy = wrapYaw(s.yaw - yaw);
    const dp = s.pitch - pitch;
    if(Math.abs(dy) <= halfH + 10 && Math.abs(dp) <= halfV + 10){
      const el = document.createElement('div');
      el.className = 'sticker';
      el.style.left = (w/2 + (dy/halfH)*(w/2)) + 'px';
      el.style.top = (h/2 - (dp/halfV)*(h/2)) + 'px';
      el.style.borderColor = s.accent || '#22D3EE';
      el.innerHTML = '<span style="font-size:20px">'+s.emoji+'</span><span style="font-size:12px">'+s.label+' <b>'+s.reactions+'</b></span>';
      el.onclick = () => fetch('/api/react', {method:'POST', body:JSON.stringify({id:s.id})});
      stLayer.appendChild(el);
    }
  });
  document.getElementById('hud').textContent = 'YAW '+Math.round(yaw)+'°  PITCH '+Math.round(pitch)+'°  FOV '+Math.round(fov)+'°';
  requestAnimationFrame(render);
}
render();

async function poll(){
  try {
    const r = await fetch('/api/state');
    const d = await r.json();
    stickers = d.stickers || [];
    document.getElementById('meta').textContent = d.camera + ' • ' + d.fps.toFixed(1) + ' fps • E2EE #' + d.epoch;
  } catch(e){}
  setTimeout(poll, 900);
}
poll();

function drop(emoji, label){
  fetch('/api/sticker', {method:'POST', body:JSON.stringify({emoji, label})});
}
</script>
</body>
</html>
""".trimIndent()

    companion object {
        const val DEFAULT_PORT = 8088
    }
}
