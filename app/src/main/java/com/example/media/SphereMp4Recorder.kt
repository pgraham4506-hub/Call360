package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class RecordedVideoResult(
    val filePath: String,
    val fileSizeBytes: Long,
    val durationSec: Int,
    val frameCount: Int,
    val width: Int,
    val height: Int,
)

/**
 * Real hardware/software H.264 MP4 video recorder using Android MediaCodec + MediaMuxer.
 * Writes playable .mp4 files directly to app-specific external movies dir (zero storage permissions).
 */
class SphereMp4Recorder(
    private val context: Context,
    private val width: Int = 1280,
    private val height: Int = 720,
    private val fps: Int = 15,
    private val bitrateBps: Int = 4_000_000,
) {
    private var codec: MediaCodec? = null
    private var muxer: MediaMuxer? = null
    private var trackIndex = -1
    private var muxerStarted = false
    private var outputFile: File? = null
    private var frameIndex = 0L
    private var startedAtMs = 0L
    private var colorFormat: Int = MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar

    @Volatile
    var isRecording: Boolean = false
        private set

    fun start(): File {
        stopInternal(discard = true)
        val moviesDir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "SphereCast").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val file = File(moviesDir, "spherecast_360_$stamp.mp4")

        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, selectColorFormat())
            setInteger(MediaFormat.KEY_BIT_RATE, bitrateBps)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        encoder.start()

        val mediaMuxer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

        codec = encoder
        muxer = mediaMuxer
        outputFile = file
        trackIndex = -1
        muxerStarted = false
        frameIndex = 0L
        startedAtMs = System.currentTimeMillis()
        isRecording = true
        return file
    }

    @Synchronized
    fun pushBitmapFrame(source: Bitmap) {
        val encoder = codec ?: return
        if (!isRecording) return

        val scaled = if (source.width == width && source.height == height) {
            source
        } else {
            val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            canvas.drawBitmap(source, null, Rect(0, 0, width, height), null)
            out
        }

        val argb = IntArray(width * height)
        scaled.getPixels(argb, 0, width, 0, 0, width, height)
        if (scaled !== source) {
            scaled.recycle()
        }

        val yuv = when (colorFormat) {
            MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar -> encodeI420(argb, width, height)
            else -> encodeNV12(argb, width, height)
        }

        runCatching {
            val inputIndex = encoder.dequeueInputBuffer(10_000L)
            if (inputIndex >= 0) {
                val inputBuffer = encoder.getInputBuffer(inputIndex) ?: return@runCatching
                inputBuffer.clear()
                val copyLen = yuv.size.coerceAtMost(inputBuffer.remaining())
                inputBuffer.put(yuv, 0, copyLen)
                val ptsUs = (frameIndex * 1_000_000L) / fps
                encoder.queueInputBuffer(inputIndex, 0, copyLen, ptsUs, 0)
                frameIndex++
            }
            drainEncoder(encoder, endOfStream = false)
        }
    }

    suspend fun stop(): RecordedVideoResult? = withContext(Dispatchers.IO) {
        synchronized(this@SphereMp4Recorder) {
            val file = outputFile
            val elapsedSec = ((System.currentTimeMillis() - startedAtMs) / 1000L).toInt().coerceAtLeast(1)
            val totalFrames = frameIndex.toInt()
            stopInternal(discard = false)
            if (file != null && file.exists() && file.length() > 0L) {
                RecordedVideoResult(
                    filePath = file.absolutePath,
                    fileSizeBytes = file.length(),
                    durationSec = elapsedSec,
                    frameCount = totalFrames,
                    width = width,
                    height = height,
                )
            } else {
                null
            }
        }
    }

    private fun stopInternal(discard: Boolean) {
        isRecording = false
        val encoder = codec
        val mediaMuxer = muxer
        codec = null
        muxer = null

        if (encoder != null) {
            runCatching {
                if (!discard) {
                    val inputIndex = encoder.dequeueInputBuffer(10_000L)
                    if (inputIndex >= 0) {
                        val ptsUs = (frameIndex * 1_000_000L) / fps
                        encoder.queueInputBuffer(inputIndex, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    }
                    drainEncoder(encoder, endOfStream = true)
                }
            }
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
        }

        if (mediaMuxer != null) {
            if (muxerStarted) {
                runCatching { mediaMuxer.stop() }
            }
            runCatching { mediaMuxer.release() }
        }
        muxerStarted = false
        trackIndex = -1
        if (discard) {
            runCatching { outputFile?.delete() }
            outputFile = null
        }
    }

    private fun drainEncoder(encoder: MediaCodec, endOfStream: Boolean) {
        val mediaMuxer = muxer ?: return
        val info = MediaCodec.BufferInfo()
        var attempts = 0
        while (attempts < 40) {
            val outIndex = encoder.dequeueOutputBuffer(info, if (endOfStream) 15_000L else 0L)
            when {
                outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) break
                    attempts++
                }
                outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (!muxerStarted) {
                        trackIndex = mediaMuxer.addTrack(encoder.outputFormat)
                        mediaMuxer.start()
                        muxerStarted = true
                    }
                }
                outIndex >= 0 -> {
                    val encoded = encoder.getOutputBuffer(outIndex)
                    if (encoded != null && info.size > 0 && muxerStarted && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        encoded.position(info.offset)
                        encoded.limit(info.offset + info.size)
                        mediaMuxer.writeSampleData(trackIndex, encoded, info)
                    }
                    encoder.releaseOutputBuffer(outIndex, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
                else -> break
            }
        }
    }

    private fun selectColorFormat(): Int {
        runCatching {
            val info = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC).also { it.release() }
            val caps = info.codecInfo.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC)
            val preferred = listOf(
                MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar,
            )
            for (fmt in preferred) {
                if (caps.colorFormats.contains(fmt)) {
                    colorFormat = fmt
                    return fmt
                }
            }
        }
        return colorFormat
    }

    private fun encodeNV12(argb: IntArray, w: Int, h: Int): ByteArray {
        val frameSize = w * h
        val yuv = ByteArray(frameSize * 3 / 2)
        var yIndex = 0
        var uvIndex = frameSize
        var index = 0
        for (j in 0 until h) {
            for (i in 0 until w) {
                val pixel = argb[index++]
                val r = (pixel shr 16) and 0xFF
                val g = (pixel shr 8) and 0xFF
                val b = pixel and 0xFF
                val y = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                yuv[yIndex++] = y.coerceIn(0, 255).toByte()
                if (j % 2 == 0 && i % 2 == 0 && uvIndex + 1 < yuv.size) {
                    val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    yuv[uvIndex++] = u.coerceIn(0, 255).toByte()
                    yuv[uvIndex++] = v.coerceIn(0, 255).toByte()
                }
            }
        }
        return yuv
    }

    private fun encodeI420(argb: IntArray, w: Int, h: Int): ByteArray {
        val frameSize = w * h
        val yuv = ByteArray(frameSize * 3 / 2)
        var yIndex = 0
        var uIndex = frameSize
        var vIndex = frameSize + frameSize / 4
        var index = 0
        for (j in 0 until h) {
            for (i in 0 until w) {
                val pixel = argb[index++]
                val r = (pixel shr 16) and 0xFF
                val g = (pixel shr 8) and 0xFF
                val b = pixel and 0xFF
                val y = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                yuv[yIndex++] = y.coerceIn(0, 255).toByte()
                if (j % 2 == 0 && i % 2 == 0 && vIndex < yuv.size) {
                    val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    yuv[uIndex++] = u.coerceIn(0, 255).toByte()
                    yuv[vIndex++] = v.coerceIn(0, 255).toByte()
                }
            }
        }
        return yuv
    }
}
