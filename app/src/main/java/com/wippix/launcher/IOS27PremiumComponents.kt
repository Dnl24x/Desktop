package com.wippix.launcher

import android.content.Context
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Global Crash Guard for Wippix Launcher 0.9.18.2+.
 * Captures uncaught exceptions synchronously into wippix_settings so Daniel can inspect
 * the exact stack trace inside Settings -> Diagnostics instead of guessing why a crash happened.
 */
internal object WippixCrashGuard {
    private const val PREFS_NAME = "wippix_settings"
    private const val KEY_CRASH_LOG = "last_crash_log"
    private const val KEY_CRASH_TIME = "last_crash_time"
    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val appCtx = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                val summary = buildString {
                    append("Time: ").append(timestamp).append('\n')
                    append("Thread: ").append(thread.name).append('\n')
                    append("Error: ").append(throwable.javaClass.simpleName)
                    if (!throwable.message.isNullOrBlank()) {
                        append(" — ").append(throwable.message)
                    }
                    append("\n\n")
                    append(sw.toString().take(5500))
                }
                appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_CRASH_LOG, summary)
                    .putString(KEY_CRASH_TIME, timestamp)
                    .commit()
            } catch (_: Throwable) {
                // Never throw inside the crash handler
            } finally {
                previous?.uncaughtException(thread, throwable)
            }
        }
    }

    fun getLastCrash(context: Context): String =
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_CRASH_LOG, "").orEmpty()
        }.getOrDefault("")

    fun getLastCrashTime(context: Context): String =
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_CRASH_TIME, "").orEmpty()
        }.getOrDefault("")

    fun clearLastCrash(context: Context) {
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_CRASH_LOG)
                .remove(KEY_CRASH_TIME)
                .apply()
        }
    }
}

/**
 * Builds a clean, uniform-stroke geometric vector Path for a single tall iOS 26/27 digit (0-9).
 * Unlike canvas.scale(1f, stretchY) which distorts and fattens horizontal bars, every horizontal
 * and vertical stroke stays perfectly uniform at ANY stretch height (1.0x to 2.6x)!
 */
private fun buildIOS27TallDigitPath(
    digit: Char,
    l: Float,
    t: Float,
    r: Float,
    b: Float,
    rounded: Boolean,
    serif: Boolean
): Path {
    val path = Path()
    val w = (r - l).coerceAtLeast(1f)
    val h = (b - t).coerceAtLeast(1f)
    val cx = (l + r) * 0.5f
    val cy = (t + b) * 0.5f
    val rad = (w * if (rounded) 0.48f else 0.44f).coerceAtMost(h * 0.24f)

    when (digit) {
        '0' -> {
            path.addRoundRect(RectF(l, t, r, b), rad, rad, Path.Direction.CW)
        }
        '1' -> {
            val stemX = l + w * 0.62f
            path.moveTo(l + w * 0.14f, t + h * 0.14f)
            path.lineTo(stemX, t)
            path.lineTo(stemX, b)
            if (serif) {
                path.moveTo(l + w * 0.18f, b)
                path.lineTo(r - w * 0.04f, b)
            }
        }
        '2' -> {
            val topArcH = (rad * 2.05f).coerceAtMost(h * 0.44f)
            val topOval = RectF(l, t, r, t + topArcH)
            path.moveTo(l, t + topArcH * 0.52f)
            path.arcTo(topOval, 180f, 180f, false)
            path.cubicTo(
                r, t + topArcH * 0.95f,
                l + w * 0.06f, b - h * 0.18f,
                l, b
            )
            path.lineTo(r, b)
        }
        '3' -> {
            val upperH = h * 0.48f
            val topOval = RectF(l, t, r, t + upperH)
            val botOval = RectF(l, t + upperH, r, b)
            path.arcTo(topOval, 200f, 250f, true)
            path.arcTo(botOval, 270f, 250f, false)
        }
        '4' -> {
            val stemX = l + w * 0.76f
            val barY = t + h * 0.72f
            path.moveTo(stemX, b)
            path.lineTo(stemX, t)
            path.lineTo(l, barY)
            path.lineTo(r, barY)
        }
        '5' -> {
            val midY = t + h * 0.43f
            val botOval = RectF(l, midY, r, b)
            path.moveTo(r - w * 0.04f, t)
            path.lineTo(l + w * 0.06f, t)
            path.lineTo(l + w * 0.02f, midY + (b - midY) * 0.14f)
            path.arcTo(botOval, 215f, 305f, false)
        }
        '6' -> {
            val botOval = RectF(l, t + h * 0.44f, r, b)
            path.moveTo(r - w * 0.06f, t + h * 0.10f)
            path.cubicTo(
                r - w * 0.18f, t - h * 0.02f,
                l, t + h * 0.02f,
                l, t + h * 0.36f
            )
            path.lineTo(l, b - (b - (t + h * 0.44f)) * 0.5f)
            path.addOval(botOval, Path.Direction.CW)
        }
        '7' -> {
            path.moveTo(l, t)
            path.lineTo(r, t)
            path.cubicTo(
                r - w * 0.08f, t + h * 0.25f,
                l + w * 0.36f, t + h * 0.62f,
                l + w * 0.22f, b
            )
        }
        '8' -> {
            val splitY = t + h * 0.46f
            val topOval = RectF(l + w * 0.04f, t, r - w * 0.04f, splitY)
            val botOval = RectF(l, splitY, r, b)
            path.addRoundRect(topOval, rad * 0.92f, rad * 0.92f, Path.Direction.CW)
            path.addRoundRect(botOval, rad, rad, Path.Direction.CW)
        }
        '9' -> {
            val topOval = RectF(l, t, r, t + h * 0.54f)
            path.addOval(topOval, Path.Direction.CW)
            path.moveTo(r, t + h * 0.27f)
            path.lineTo(r, b - h * 0.22f)
            path.cubicTo(
                r, b + h * 0.02f,
                l + w * 0.12f, b + h * 0.02f,
                l + w * 0.06f, b - h * 0.10f
            )
        }
        else -> {
            path.addRoundRect(RectF(l, t, r, b), rad, rad, Path.Direction.CW)
        }
    }
    return path
}

/**
 * Authentic iOS 26 / iOS 27 Uniform-Stroke Liquid Glass Stretched Lock Screen Clock.
 * Draws razor-sharp tall geometric vector digits (0-9) whose horizontal and vertical strokes
 * NEVER distort or fatten when stretched from 1.0x up to 2.55x — matching iOS 26/27 1:1!
 */
/**
 * iOS 27-style lock screen clock. Solid fill by default (like iOS), optional
 * Liquid Glass style, and optical weight compensation so stretching doesn't
 * fatten horizontal bars (weight is reduced as stretch grows).
 */
@Composable
internal fun IOS27LiquidGlassClock(
    timeText: String,
    stretchY: Float = 1.0f,
    weightFraction: Float = 0.55f,
    fontStyle: String = "Classic",
    tintColor: Color = Color(0xFFFFFFFF),
    opacity: Float = 0.96f,
    isGlass: Boolean = false,
    modifier: Modifier = Modifier
) {
    val clampedStretch = stretchY.coerceIn(1.0f, 2.55f)
    val clampedWeight = weightFraction.coerceIn(0f, 1f)
    val clampedOpacity = opacity.coerceIn(0.18f, 1.0f)
    val clockHeightDp = (112f * clampedStretch).dp

    Canvas(modifier = modifier.fillMaxWidth().height(clockHeightDp)) {
        val parts = timeText.split(":")
        val leftText = parts.getOrNull(0).orEmpty().ifBlank { "9" }
        val rightText = parts.getOrNull(1).orEmpty().ifBlank { "41" }
        val w = size.width
        val h = size.height

        val baseFamily = when (fontStyle) {
            "Serif", "Editorial" -> android.graphics.Typeface.SERIF
            "Stencil" -> android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD)
            "Condensed", "Tall" -> android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.NORMAL)
            else -> android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL)
        }
        val nominalWeight = 240 + (clampedWeight * 580f).roundToInt()
        val compensated = (nominalWeight / kotlin.math.sqrt(clampedStretch)).roundToInt().coerceIn(180, 900)
        val finalTypeface = if (android.os.Build.VERSION.SDK_INT >= 28) {
            android.graphics.Typeface.create(baseFamily, compensated, false)
        } else {
            if (clampedWeight > 0.55f) android.graphics.Typeface.create(baseFamily, android.graphics.Typeface.BOLD)
            else baseFamily
        }

        val probe = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = finalTypeface; textSize = 100f; letterSpacing = -0.02f
        }
        val colonRatio = 0.24f
        val totalW100 = (probe.measureText(leftText) + probe.measureText(rightText) + 100f * colonRatio).coerceAtLeast(1f)
        val targetUnstretchedH = (h / clampedStretch) * 0.90f
        val textSizePx = minOf((w * 0.86f / totalW100) * 100f, targetUnstretchedH * 1.24f).coerceAtLeast(44f)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = finalTypeface; textSize = textSizePx; letterSpacing = -0.02f
        }
        val leftW = textPaint.measureText(leftText)
        val rightW = textPaint.measureText(rightText)
        val colonGap = textSizePx * colonRatio
        val startX = (w - (leftW + colonGap + rightW)) * 0.5f
        val fm = textPaint.fontMetrics
        val glyphH = (-fm.ascent).coerceAtLeast(1f)
        val centerY = h * 0.5f
        val topY = centerY - (glyphH * clampedStretch) * 0.5f
        val botY = centerY + (glyphH * clampedStretch) * 0.5f

        val leftPath = Path(); val rightPath = Path()
        textPaint.getTextPath(leftText, 0, leftText.length, startX, 0f, leftPath)
        textPaint.getTextPath(rightText, 0, rightText.length, startX + leftW + colonGap, 0f, rightPath)
        val matrix = android.graphics.Matrix().apply {
            postScale(1f, clampedStretch)
            postTranslate(0f, centerY + glyphH * clampedStretch * 0.44f)
        }
        val fullPath = Path().apply { addPath(leftPath, matrix); addPath(rightPath, matrix) }

        val baseArgb = tintColor.toArgb()
        val r = android.graphics.Color.red(baseArgb)
        val g = android.graphics.Color.green(baseArgb)
        val b = android.graphics.Color.blue(baseArgb)
        fun argb(a: Float, rr: Int = r, gg: Int = g, bb: Int = b): Int =
            android.graphics.Color.argb((a.coerceIn(0f, 1f) * 255f).roundToInt(), rr, gg, bb)

        drawIntoCanvas { canvas ->
            val nc = canvas.nativeCanvas
            if (isGlass) {
                nc.save(); nc.translate(0f, 6f)
                nc.drawPath(fullPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL; color = argb(0.28f, 0, 0, 0)
                })
                nc.restore()
                nc.drawPath(fullPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    shader = LinearGradient(0f, topY, 0f, botY,
                        intArrayOf(
                            argb(0.68f * clampedOpacity + 0.14f, (r + 255) / 2, (g + 255) / 2, (b + 255) / 2),
                            argb(0.22f * clampedOpacity + 0.08f),
                            argb(0.46f * clampedOpacity + 0.12f, (r + 220) / 2, (g + 220) / 2, (b + 220) / 2),
                            argb(0.28f * clampedOpacity + 0.08f),
                            argb(0.62f * clampedOpacity + 0.14f, 255, 255, 255)
                        ),
                        floatArrayOf(0f, 0.30f, 0.56f, 0.78f, 1f), Shader.TileMode.CLAMP)
                })
                nc.drawPath(fullPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = (w * 0.0042f).coerceIn(2.0f, 4.2f)
                    strokeJoin = Paint.Join.ROUND
                    shader = LinearGradient(0f, topY, 0f, botY,
                        intArrayOf(
                            argb(0.95f * clampedOpacity + 0.05f, 255, 255, 255),
                            argb(0.48f * clampedOpacity + 0.12f, (r + 255) / 2, (g + 255) / 2, (b + 255) / 2),
                            argb(0.32f * clampedOpacity + 0.10f),
                            argb(0.86f * clampedOpacity + 0.10f, 255, 255, 255)
                        ),
                        floatArrayOf(0f, 0.35f, 0.72f, 1f), Shader.TileMode.CLAMP)
                })
            } else {
                nc.save(); nc.translate(0f, 3f)
                nc.drawPath(fullPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL; color = argb(0.16f, 0, 0, 0)
                })
                nc.restore()
                nc.drawPath(fullPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL; color = argb(clampedOpacity)
                })
            }
            val colonCx = startX + leftW + colonGap * 0.5f
            val dotR = (textSizePx * (0.050f + clampedWeight * 0.018f)).coerceIn(5.5f, 13f)
            val dotSpread = (glyphH * clampedStretch * 0.21f).coerceIn(dotR * 2.5f, h * 0.25f)
            val dotFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = if (isGlass) argb(0.42f * clampedOpacity + 0.16f, (r + 255) / 2, (g + 255) / 2, (b + 255) / 2)
                else argb(clampedOpacity)
            }
            listOf(centerY - dotSpread, centerY + dotSpread).forEach { dy -> nc.drawCircle(colonCx, dy, dotR, dotFill) }
        }
    }
}

/**
 * iOS 27 compact lock screen clock: time shrinks into the top row
 * alongside the date instead of dominating the wallpaper.
 */
@Composable
internal fun IOS27CompactLockClock(
    timeText: String,
    dateText: String,
    modifier: Modifier = Modifier,
    tint: Color = Color(0xFFFFFFFF)
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(dateText, color = tint.copy(alpha = 0.92f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text(timeText, color = tint.copy(alpha = 0.92f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun IOS27LiquidSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChangeFinished: (() -> Unit)? = null,
    accentColor: Color = Color(0xFF0A84FF),
    darkTrack: Boolean = LocalWippixSettingsDark.current
) {
    val view = LocalView.current
    val density = LocalDensity.current
    var isDragging by remember { mutableStateOf(false) }
    var trackWidthPx by remember { mutableFloatStateOf(1f) }
    var lastHapticBucket by remember { mutableIntStateOf(-1) }

    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    val thumbWidth by animateDpAsState(
        targetValue = if (isDragging) 42.dp else 28.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "ios27-slider-w"
    )
    val thumbHeight by animateDpAsState(
        targetValue = if (isDragging) 28.dp else 20.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "ios27-slider-h"
    )
    val trackHeight by animateDpAsState(
        targetValue = if (isDragging) 9.dp else 6.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "ios27-slider-track-h"
    )
    val glassMorph by animateFloatAsState(
        targetValue = if (isDragging) 1f else 0f,
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "ios27-slider-morph"
    )

    fun updateFromPx(xPx: Float) {
        val w = trackWidthPx.coerceAtLeast(1f)
        val newFrac = (xPx / w).coerceIn(0f, 1f)
        val newVal = valueRange.start + newFrac * span
        val bucket = (newFrac * 14f).roundToInt()
        if (bucket != lastHapticBucket) {
            lastHapticBucket = bucket
            WippixHaptics.tick(view)
        }
        onValueChange(newVal)
    }

    val inactiveTrackColor = if (darkTrack) Color(0x38FFFFFF) else Color(0x28000000)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(38.dp)
            .onSizeChanged { trackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(valueRange) {
                detectTapGestures(
                    onPress = { offset ->
                        isDragging = true
                        updateFromPx(offset.x)
                        tryAwaitRelease()
                        isDragging = false
                        onValueChangeFinished?.invoke()
                    }
                )
            }
            .pointerInput(valueRange) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        updateFromPx(offset.x)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        updateFromPx(change.position.x)
                    },
                    onDragEnd = {
                        isDragging = false
                        onValueChangeFinished?.invoke()
                    },
                    onDragCancel = {
                        isDragging = false
                        onValueChangeFinished?.invoke()
                    }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight)
        ) {
            val r = size.height / 2f
            drawRoundRect(
                color = inactiveTrackColor,
                cornerRadius = CornerRadius(r, r)
            )
            val activeW = (size.width * fraction).coerceAtLeast(size.height.coerceAtMost(size.width))
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.85f),
                        accentColor,
                        Color.White.copy(alpha = 0.35f * glassMorph + 0.10f)
                    ),
                    endX = activeW.coerceAtLeast(1f)
                ),
                size = Size(activeW, size.height),
                cornerRadius = CornerRadius(r, r)
            )
            if (glassMorph > 0.05f) {
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.30f * glassMorph),
                    topLeft = Offset(2f, 1f),
                    size = Size((activeW - 4f).coerceAtLeast(0f), (size.height * 0.32f).coerceAtLeast(1f)),
                    cornerRadius = CornerRadius(r, r)
                )
            }
        }

        val thumbWPx = with(density) { thumbWidth.toPx() }
        val usableW = (trackWidthPx - thumbWPx).coerceAtLeast(0f)
        val thumbOffsetX = (usableW * fraction).roundToInt()

        Box(
            modifier = Modifier
                .offset { IntOffset(thumbOffsetX, 0) }
                .width(thumbWidth)
                .height(thumbHeight)
                .shadow(
                    elevation = if (isDragging) 12.dp else 4.dp,
                    shape = CircleShape,
                    ambientColor = accentColor.copy(alpha = 0.45f),
                    spotColor = Color.Black.copy(alpha = 0.40f)
                )
                .clip(CircleShape)
                .background(
                    if (glassMorph > 0.15f) {
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = 0.82f - 0.32f * glassMorph),
                            0.45f to Color.White.copy(alpha = 0.24f),
                            0.85f to accentColor.copy(alpha = 0.22f * glassMorph),
                            1f to Color.White.copy(alpha = 0.58f)
                        )
                    } else {
                        Brush.verticalGradient(
                            0f to Color.White,
                            1f to Color(0xFFF0F4FA)
                        )
                    }
                )
                .border(
                    width = if (isDragging) 1.35.dp else 0.75.dp,
                    brush = Brush.verticalGradient(
                        0f to Color.White.copy(alpha = 0.95f),
                        0.5f to Color.White.copy(alpha = if (isDragging) 0.42f else 0.22f),
                        1f to if (isDragging) Color(0xCCFFFFFF) else Color(0x30000000)
                    ),
                    shape = CircleShape
                )
        ) {
            if (glassMorph > 0.1f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 3.dp)
                        .width(thumbWidth * 0.54f)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.78f * glassMorph),
                                    Color.Transparent
                                )
                            )
                        )
                )
            }
        }
    }
}

/**
 * iOS MagSafe-style Liquid Glass Charging Ring Burst Animation.
 */
@Composable
internal fun WippixChargingBurstOverlay(
    visible: Boolean,
    batteryPct: Int,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ringSweep by animateFloatAsState(
        targetValue = if (visible) (batteryPct.coerceIn(2, 100) / 100f) * 360f else 0f,
        animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing),
        label = "charging-burst-sweep"
    )
    val pulse = rememberInfiniteTransition(label = "charging-burst-pulse")
    val glowScale by pulse.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "charging-glow-scale"
    )

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.72f, animationSpec = spring(dampingRatio = 0.72f, stiffness = 360f)),
        exit = fadeOut(tween(280)) + scaleOut(targetScale = 0.88f, animationSpec = tween(260)),
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x96000000))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Box(
                    modifier = Modifier.size(196.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(196.dp)
                            .graphicsLayer {
                                scaleX = glowScale
                                scaleY = glowScale
                            }
                            .background(
                                Brush.radialGradient(
                                    0f to Color(0x5234C759),
                                    0.65f to Color(0x1E34C759),
                                    1f to Color.Transparent
                                ),
                                CircleShape
                            )
                    )
                    Box(
                        modifier = Modifier
                            .size(152.dp)
                            .clip(CircleShape)
                            .background(Color(0xD80A0F0D))
                            .border(1.dp, Color(0x38FFFFFF), CircleShape)
                    )
                    Canvas(modifier = Modifier.size(156.dp)) {
                        val strokeW = 10.dp.toPx()
                        val inset = strokeW / 2f
                        val arcSize = Size(size.width - strokeW, size.height - strokeW)
                        drawArc(
                            color = Color(0x2E34C759),
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokeW, cap = StrokeCap.Round)
                        )
                        drawArc(
                            brush = Brush.sweepGradient(
                                0f to Color(0xFF30D158),
                                0.5f to Color(0xFF6BFF95),
                                1f to Color(0xFF34C759)
                            ),
                            startAngle = -90f,
                            sweepAngle = ringSweep,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokeW, cap = StrokeCap.Round)
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = "Charging",
                            tint = Color(0xFF30D158),
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = "$batteryPct%",
                            color = Color.White,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-1).sp
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0x3030D158))
                        .border(1.dp, Color(0x6630D158), CircleShape)
                        .padding(horizontal = 18.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = if (batteryPct >= 100) "Fully Charged" else "Charging · $batteryPct%",
                        color = Color(0xFF7BFF9E),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

/**
 * Pure OLED Black iOS StandBy / CometOS Charging Screen featuring the Uniform-Stroke Stretched Liquid Glass Clock.
 */
@Composable
internal fun WippixStandByChargingScreen(
    timeLine: String,
    dateLine: String,
    batteryPct: Int,
    clockStretchY: Float = 2.0f,
    clockFontFamily: FontFamily = FontFamily.SansSerif,
    clockFontStyle: String = "Classic",
    onWake: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ambientAlpha = 0.22f

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(onWake) {
                detectTapGestures(onTap = { onWake() })
            }
            .pointerInput(onWake) {
                var drag = 0f
                detectVerticalDragGestures(
                    onVerticalDrag = { change, amount -> drag += amount; change.consume() },
                    onDragEnd = { if (drag < -42.dp.toPx()) onWake(); drag = 0f },
                    onDragCancel = { drag = 0f }
                )
            }
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .offset(y = 60.dp)
                .size(280.dp)
                .background(
                    Brush.radialGradient(
                        0f to Color(0xFF30D158).copy(alpha = ambientAlpha),
                        0.6f to Color(0xFF0A84FF).copy(alpha = ambientAlpha * 0.35f),
                        1f to Color.Transparent
                    ),
                    CircleShape
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 18.dp)
            ) {
                Text(
                    text = dateLine.uppercase(Locale.getDefault()),
                    color = Color(0xBBFFFFFF),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 2.sp
                )
                Spacer(Modifier.height(6.dp))
                IOS27LiquidGlassClock(
                    timeText = timeLine,
                    stretchY = clockStretchY.coerceIn(1.25f, 2.35f),
                    weightFraction = 0.42f,
                    fontStyle = clockFontStyle,
                    tintColor = Color(0xFFE0FFE8),
                    opacity = 0.82f,
                    isGlass = true
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier.size(118.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = 7.dp.toPx()
                        val inset = stroke / 2f
                        val sz = Size(size.width - stroke, size.height - stroke)
                        drawArc(
                            color = Color(0x2830D158),
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = sz,
                            style = Stroke(stroke, cap = StrokeCap.Round)
                        )
                        drawArc(
                            brush = Brush.sweepGradient(
                                0f to Color(0xFF30D158),
                                0.6f to Color(0xFF7BFF9E),
                                1f to Color(0xFF34C759)
                            ),
                            startAngle = -90f,
                            sweepAngle = 360f * (batteryPct.coerceIn(1, 100) / 100f),
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = sz,
                            style = Stroke(stroke, cap = StrokeCap.Round)
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = null,
                            tint = Color(0xFF30D158),
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "$batteryPct%",
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0x1EFFFFFF))
                        .border(0.8.dp, Color(0x38FFFFFF), CircleShape)
                        .padding(horizontal = 16.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = if (batteryPct >= 100) "Charged · Tap to wake" else "StandBy Charging · Tap to wake",
                        color = Color(0xCCFFFFFF),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
