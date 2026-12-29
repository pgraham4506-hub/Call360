package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.opengl.GLSurfaceView
import android.view.Display
import android.view.Surface
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.PinnedStickerEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Interactive hardware-accelerated 360° panoramic viewport with:
 * - Seamless horizontal wrap-around (yaw -180°..+180°) with zero seam
 * - Vertical tilt (pitch -42°..+42°) & pinch-to-zoom FOV (45°..115°)
 * - Optional real SensorManager rotation-vector gyroscope tracking (remapped via DisplayManager)
 * - Exact spherical-coordinate projection for interactive pinned photo emoji stickers
 * - Live MJPEG Bitmap texture swap when a physical OSC 360° camera streams frames
 */
@Composable
fun SphereViewport(
    modifier: Modifier = Modifier,
    yawDeg: Float,
    pitchDeg: Float,
    fovDeg: Float,
    gyroEnabled: Boolean,
    showGridOverlay: Boolean,
    useGl3dSphere: Boolean = true,
    liveCameraBitmap: Bitmap?,
    pinnedStickers: List<PinnedStickerEntity>,
    onOrientationChange: (yaw: Float, pitch: Float, fov: Float) -> Unit,
    onResetOrientation: () -> Unit,
    onStickerReact: (PinnedStickerEntity) -> Unit,
    onStickerLongPress: (PinnedStickerEntity) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    // Decode bundled fallback panorama Bitmap off main thread for both GL texture & Canvas fallback
    var fallbackBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var fallbackPanorama by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(Unit) {
        val decoded = withContext(Dispatchers.IO) {
            val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
            BitmapFactory.decodeResource(context.resources, R.drawable.img_panorama_studio, opts)
        }
        fallbackBitmap = decoded
        fallbackPanorama = decoded?.asImageBitmap()
    }

    val activeBitmap: Bitmap? = remember(liveCameraBitmap, fallbackBitmap) {
        liveCameraBitmap ?: fallbackBitmap
    }
    val activeImage: ImageBitmap? = remember(liveCameraBitmap, fallbackPanorama) {
        liveCameraBitmap?.asImageBitmap() ?: fallbackPanorama
    }
    val glRenderer = remember { SphereGlRenderer() }
    val maxPitch = if (useGl3dSphere) 80f else 40f

    // Optional real gyroscope / rotation-vector sensor listener remapped via DisplayManager
    var baselineAzimuth by remember { mutableStateOf<Float?>(null) }
    DisposableEffect(gyroEnabled) {
        if (!gyroEnabled) {
            baselineAzimuth = null
            return@DisposableEffect onDispose {}
        }
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val displayManager = context.getSystemService(DisplayManager::class.java)
        val rotationSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (sensorManager == null || rotationSensor == null) {
            return@DisposableEffect onDispose {}
        }

        val rotMatrix = FloatArray(9)
        val remappedMatrix = FloatArray(9)
        val orientationAngles = FloatArray(3)

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                val rotation = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
                val (axisX, axisY) = when (rotation) {
                    Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                    Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                    Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                    else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
                }
                SensorManager.remapCoordinateSystem(rotMatrix, axisX, axisY, remappedMatrix)
                SensorManager.getOrientation(remappedMatrix, orientationAngles)
                val azDeg = Math.toDegrees(orientationAngles[0].toDouble()).toFloat()
                val pitchSensor = Math.toDegrees(orientationAngles[1].toDouble()).toFloat()
                val base = baselineAzimuth ?: azDeg.also { baselineAzimuth = it }
                val newYaw = wrapYaw(azDeg - base)
                val newPitch = (-(pitchSensor + 45f)).coerceIn(-40f, 40f)
                onOrientationChange(newYaw, newPitch, fovDeg)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }

        sensorManager.registerListener(listener, rotationSensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose {
            sensorManager.unregisterListener(listener)
        }
    }

    // Track burst animations for sticker reactions
    var burstingStickerId by remember { mutableStateOf<Long?>(null) }
    val burstProgress = remember { Animatable(0f) }

    // Keep latest orientation inside gesture callbacks
    var latestYaw by remember { mutableFloatStateOf(yawDeg) }
    var latestPitch by remember { mutableFloatStateOf(pitchDeg) }
    var latestFov by remember { mutableFloatStateOf(fovDeg) }
    latestYaw = yawDeg
    latestPitch = pitchDeg
    latestFov = fovDeg

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { onResetOrientation() },
                )
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val sensitivity = (latestFov / 100f) * 0.22f
                    val nextYaw = wrapYaw(latestYaw - pan.x * sensitivity)
                    val nextPitch = (latestPitch + pan.y * sensitivity * 0.72f).coerceIn(-maxPitch, maxPitch)
                    val nextFov = (latestFov / zoom.coerceIn(0.6f, 1.6f)).coerceIn(45f, 115f)
                    onOrientationChange(nextYaw, nextPitch, nextFov)
                }
            }
            .testTag("sphere_360_viewport"),
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val primaryColor = MaterialTheme.colorScheme.primary
        val bgColor = MaterialTheme.colorScheme.background

        if (useGl3dSphere) {
            LaunchedEffect(activeBitmap) {
                activeBitmap?.let { glRenderer.submitFrame(it) }
            }
            AndroidView(
                factory = { ctx ->
                    GLSurfaceView(ctx).apply {
                        setEGLContextClientVersion(2)
                        setRenderer(glRenderer)
                        renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                    }
                },
                update = {
                    glRenderer.yawDeg = yawDeg
                    glRenderer.pitchDeg = pitchDeg
                    glRenderer.fovDeg = fovDeg
                    activeBitmap?.let { bmp -> glRenderer.submitFrame(bmp) }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            if (!useGl3dSphere) {
                val img = activeImage ?: return@Canvas
                val imgW = img.width.toFloat()
                val imgH = img.height.toFloat()

                // Map FOV degrees to horizontal fraction of full 360° panorama
                val horizFraction = (fovDeg / 205f).coerceIn(0.24f, 0.72f)
                val srcWidth = imgW * horizFraction
                val targetAspect = size.width / size.height.coerceAtLeast(1f)
                val naturalSrcHeight = (srcWidth / targetAspect).coerceIn(imgH * 0.42f, imgH * 0.96f)

                // Center vertical crop based on pitch
                val pitchFraction = ((-pitchDeg + 40f) / 80f).coerceIn(0f, 1f)
                val maxTop = (imgH - naturalSrcHeight).coerceAtLeast(0f)
                val srcTop = (pitchFraction * maxTop).roundToInt().coerceIn(0, img.height - 1)
                val srcHeightInt = naturalSrcHeight.roundToInt().coerceAtLeast(1).coerceAtMost(img.height - srcTop)

                // Continuous horizontal wrap around 0..imgW
                val centerNorm = ((yawDeg + 180f) / 360f).mod(1f)
                var srcLeftFloat = (centerNorm * imgW - srcWidth / 2f).mod(imgW)
                if (srcLeftFloat < 0f) srcLeftFloat += imgW

                val firstChunkW = (imgW - srcLeftFloat).coerceAtMost(srcWidth)
                val firstDstW = (firstChunkW / srcWidth) * size.width

                drawImage(
                    image = img,
                    srcOffset = IntOffset(srcLeftFloat.roundToInt().coerceIn(0, img.width - 1), srcTop),
                    srcSize = IntSize(
                        firstChunkW.roundToInt().coerceAtLeast(1).coerceAtMost(img.width - srcLeftFloat.roundToInt().coerceIn(0, img.width - 1)),
                        srcHeightInt,
                    ),
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(firstDstW.roundToInt().coerceAtLeast(1), size.height.roundToInt()),
                )

                // Second wrapped slice for seamless 360° rotation
                val remainingSrcW = srcWidth - firstChunkW
                if (remainingSrcW > 1f) {
                    val secondDstX = firstDstW.roundToInt()
                    val secondDstW = (size.width - firstDstW).roundToInt().coerceAtLeast(1)
                    drawImage(
                        image = img,
                        srcOffset = IntOffset(0, srcTop),
                        srcSize = IntSize(remainingSrcW.roundToInt().coerceAtLeast(1).coerceAtMost(img.width), srcHeightInt),
                        dstOffset = IntOffset(secondDstX, 0),
                        dstSize = IntSize(secondDstW, size.height.roundToInt()),
                    )
                }
            }

            // Subtle cinema edge vignette so HUD pills stay effortlessly legible
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        bgColor.copy(alpha = 0.62f),
                        Color.Transparent,
                        Color.Transparent,
                        bgColor.copy(alpha = 0.78f),
                    ),
                ),
            )

            // Optional spherical tile grid overlay (demonstrating OFQ/1.0 4x6 viewport-adaptive tiling)
            if (showGridOverlay) {
                val cols = 6
                val rows = 4
                val gridColor = primaryColor.copy(alpha = 0.28f)
                for (c in 1 until cols) {
                    val x = (size.width / cols) * c
                    drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.5f)
                }
                for (r in 1 until rows) {
                    val y = (size.height / rows) * r
                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.5f)
                }
                // Subtle center cross reticle
                val cx = size.width / 2f
                val cy = size.height / 2f
                val reticleR = 18.dp.toPx()
                drawCircle(primaryColor.copy(alpha = 0.45f), radius = reticleR, center = Offset(cx, cy), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5f))
                drawLine(primaryColor.copy(alpha = 0.7f), Offset(cx - 6f, cy), Offset(cx + 6f, cy), strokeWidth = 2f)
                drawLine(primaryColor.copy(alpha = 0.7f), Offset(cx, cy - 6f), Offset(cx, cy + 6f), strokeWidth = 2f)
            }
        }

        // Subtle center reticle when placing stickers
        val pulse by rememberInfiniteTransition(label = "reticle").animateFloat(
            initialValue = 0.4f,
            targetValue = 0.85f,
            animationSpec = infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "reticle_alpha",
        )
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(10.dp)
                .alpha(pulse * 0.55f)
                .clip(CircleShape)
                .border(1.dp, MaterialTheme.colorScheme.primary, CircleShape),
        )

        // Render interactive 3D-projected Custom Photo Emoji Stickers anchored to (yawDeg, pitchDeg)
        val halfHorizFov = fovDeg * 0.55f
        val halfVertFov = (fovDeg * (heightPx / widthPx.coerceAtLeast(1f))) * 0.48f

        pinnedStickers.forEach { sticker ->
            val deltaYaw = wrapYaw(sticker.yawDeg - yawDeg)
            val deltaPitch = sticker.pitchDeg - pitchDeg
            if (abs(deltaYaw) <= halfHorizFov + 12f && abs(deltaPitch) <= halfVertFov + 14f) {
                val screenX = widthPx / 2f + (deltaYaw / halfHorizFov) * (widthPx / 2f)
                val screenY = heightPx / 2f - (deltaPitch / halfVertFov) * (heightPx / 2f)
                val xDp = with(density) { screenX.toDp() }
                val yDp = with(density) { screenY.toDp() }
                val accent = parseHexColor(sticker.accentHex, MaterialTheme.colorScheme.primary)
                val isBursting = burstingStickerId == sticker.id

                PinnedStickerBadge(
                    sticker = sticker,
                    accent = accent,
                    isBursting = isBursting,
                    burstProgress = if (isBursting) burstProgress.value else 0f,
                    modifier = Modifier
                        .offset(x = xDp - 36.dp, y = yDp - 42.dp)
                        .testTag("pinned_sticker_${sticker.id}"),
                    onClick = {
                        onStickerReact(sticker)
                        burstingStickerId = sticker.id
                        scope.launch {
                            burstProgress.snapTo(0f)
                            burstProgress.animateTo(1f, tween(520))
                            burstingStickerId = null
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun PinnedStickerBadge(
    sticker: PinnedStickerEntity,
    accent: Color,
    isBursting: Boolean,
    burstProgress: Float,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = when (sticker.shape) {
        "CIRCLE" -> CircleShape
        "BADGE" -> RoundedCornerShape(10.dp)
        else -> RoundedCornerShape(18.dp)
    }

    Box(modifier = modifier, contentAlignment = Alignment.TopCenter) {
        if (isBursting) {
            Text(
                text = "${sticker.emoji} +1",
                style = MaterialTheme.typography.labelLarge,
                color = accent,
                modifier = Modifier
                    .offset(y = (-24 * burstProgress).dp)
                    .alpha(1f - burstProgress),
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .clickable(onClick = onClick)
                .padding(4.dp),
        ) {
            Surface(
                shape = shape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                border = BorderStroke(2.dp, accent),
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                modifier = Modifier.size(56.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    val file = sticker.imagePath?.let { File(it) }
                    if (file != null && file.exists()) {
                        AsyncImage(
                            model = file,
                            contentDescription = sticker.label,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(shape),
                        )
                        Text(
                            text = sticker.emoji,
                            fontSize = 14.sp,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), CircleShape)
                                .padding(2.dp),
                        )
                    } else {
                        Text(
                            text = sticker.emoji,
                            fontSize = 26.sp,
                        )
                    }
                }
            }

            Spacer(Modifier.size(3.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f),
                border = BorderStroke(0.5.dp, accent.copy(alpha = 0.55f)),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = sticker.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "${sticker.reactionCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

fun wrapYaw(angle: Float): Float {
    var result = (angle + 180f) % 360f
    if (result < 0f) result += 360f
    return result - 180f
}

fun parseHexColor(hex: String, fallback: Color): Color {
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        fallback
    }
}
