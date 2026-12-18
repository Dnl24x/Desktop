package com.wippix.launcher

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/**
 * Lightweight zero-dependency glass bell synthesizer powered by Android AudioTrack.
 * Plays warm pentatonic chimes directly from the Home Screen.
 */
private object GlassSynthEngine {
    private const val SAMPLE_RATE = 24000

    fun playNote(frequencyHz: Double, durationMs: Int = 260) {
        val sampleCount = (SAMPLE_RATE * durationMs) / 1000
        val pcm = ShortArray(sampleCount)
        val twoPiF = 2.0 * PI * frequencyHz
        val harmonicF = 2.0 * PI * (frequencyHz * 2.0)
        val shimmerF = 2.0 * PI * (frequencyHz * 3.0)

        for (i in 0 until sampleCount) {
            val t = i.toDouble() / SAMPLE_RATE
            val attack = (t / 0.008).coerceIn(0.0, 1.0)
            val decay = exp(-t * 9.5)
            val env = attack * decay
            val wave = sin(twoPiF * t) * 0.70 +
                sin(harmonicF * t) * 0.22 * exp(-t * 14.0) +
                sin(shimmerF * t) * 0.08 * exp(-t * 20.0)
            pcm[i] = (wave * env * 14000.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }

        runCatching {
            val bufferBytes = pcm.size * 2
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bufferBytes)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(pcm, 0, pcm.size)
            track.play()
            Thread.sleep(durationMs.toLong() + 40L)
            track.stop()
            track.release()
        }
    }
}

/**
 * Swipeable Living Glass Widget Deck for the Wippix Home Screen:
 * - Page 0: Live Weather + Interactive Calendar
 * - Page 1: Pulse Keys (playable glass synth) + Lumina Orb (touch-reactive living orb)
 * - Page 2: Hydra Glass (animated liquid hydration tracker) + Focus Ring (Pomodoro timer)
 */
@Composable
internal fun WippixInteractiveWidgetDeck(
    weatherSlot: @Composable (Modifier) -> Unit,
    calendarSlot: @Composable (Modifier) -> Unit
) {
    val deckPagerState = rememberPagerState(pageCount = { 3 })
    val view = LocalView.current
    var lastSettled by remember { mutableIntStateOf(0) }

    LaunchedEffect(deckPagerState.settledPage) {
        if (deckPagerState.settledPage != lastSettled) {
            lastSettled = deckPagerState.settledPage
            WippixHaptics.tick(view)
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        HorizontalPager(
            state = deckPagerState,
            modifier = Modifier.fillMaxWidth(),
            beyondViewportPageCount = 1,
            pageSpacing = 12.dp
        ) { deckPage ->
            when (deckPage) {
                0 -> {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        WidgetLabeledSlot("Weather", Modifier.weight(1f)) {
                            weatherSlot(Modifier.fillMaxWidth())
                        }
                        WidgetLabeledSlot("Calendar", Modifier.weight(1f)) {
                            calendarSlot(Modifier.fillMaxWidth())
                        }
                    }
                }
                1 -> {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        WidgetLabeledSlot("Pulse Keys", Modifier.weight(1f)) {
                            PulseKeysWidgetCard(Modifier.fillMaxWidth())
                        }
                        WidgetLabeledSlot("Lumina Orb", Modifier.weight(1f)) {
                            LuminaOrbWidgetCard(Modifier.fillMaxWidth())
                        }
                    }
                }
                else -> {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        WidgetLabeledSlot("Hydra Glass", Modifier.weight(1f)) {
                            HydraGlassWidgetCard(Modifier.fillMaxWidth())
                        }
                        WidgetLabeledSlot("Focus Ring", Modifier.weight(1f)) {
                            FocusRingWidgetCard(Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }

        // Subtle deck indicator pills
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(3) { idx ->
                val active = deckPagerState.currentPage == idx
                val pillWidth by animateDpAsState(
                    targetValue = if (active) 14.dp else 5.dp,
                    animationSpec = WippixSprings.bouncyPop(),
                    label = "widget-deck-dot-w"
                )
                Box(
                    Modifier
                        .width(pillWidth)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = if (active) 0.88f else 0.32f))
                )
            }
        }
    }
}

@Composable
private fun WidgetLabeledSlot(
    label: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        content()
        Text(
            label,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            style = TextStyle(shadow = Shadow(Color(0x99000000), Offset(0f, 1f), 4f))
        )
    }
}

/**
 * Playable 8-pad Liquid Glass pentatonic synth right on the Home Screen.
 */
@Composable
private fun PulseKeysWidgetCard(modifier: Modifier = Modifier) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val notes = remember {
        listOf(
            "C5" to 523.25, "D5" to 587.33, "E5" to 659.25, "G5" to 783.99,
            "A5" to 880.00, "C6" to 1046.50, "D6" to 1174.66, "E6" to 1318.51
        )
    }
    val padColors = remember {
        listOf(
            Color(0xFF4CC9F0), Color(0xFF4895EF), Color(0xFF7B61FF), Color(0xFFB5179E),
            Color(0xFF06D6A0), Color(0xFF38BDF8), Color(0xFFA78BFA), Color(0xFFF472B6)
        )
    }
    var activePad by remember { mutableIntStateOf(-1) }
    var lastNoteName by remember { mutableStateOf("Tap to play") }

    LiquidGlassPanel(
        modifier = modifier.height(152.dp),
        shape = RoundedCornerShape(24.dp),
        dockStyle = true,
        cornerRadiusDp = 24f,
        tintOverride = Color(0xFF101828),
        tintAlphaOverride = 0.28f
    ) {
        Column(
            Modifier.fillMaxSize().padding(11.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "PULSE",
                    color = Color(0xCCEEF4FF),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.6.sp
                )
                Text(
                    lastNoteName,
                    color = Color(0xFF8BE9FD),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                repeat(2) { rowIdx ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        repeat(4) { colIdx ->
                            val idx = rowIdx * 4 + colIdx
                            val (name, freq) = notes[idx]
                            val isLit = activePad == idx
                            val padScale by animateFloatAsState(
                                targetValue = if (isLit) 0.90f else 1f,
                                animationSpec = WippixSprings.iconPress(),
                                label = "synth-pad-scale-$idx"
                            )
                            val accent = padColors[idx]
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .graphicsLayer {
                                        scaleX = padScale
                                        scaleY = padScale
                                    }
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                accent.copy(alpha = if (isLit) 0.72f else 0.28f),
                                                accent.copy(alpha = if (isLit) 0.42f else 0.12f)
                                            )
                                        )
                                    )
                                    .border(
                                        width = if (isLit) 1.3.dp else 0.8.dp,
                                        color = if (isLit) Color.White.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.26f),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .pointerInput(idx) {
                                        detectTapGestures(
                                            onPress = {
                                                activePad = idx
                                                lastNoteName = name
                                                WippixHaptics.tick(view)
                                                scope.launch(Dispatchers.Default) {
                                                    GlassSynthEngine.playNote(freq)
                                                }
                                                tryAwaitRelease()
                                                delay(90L)
                                                if (activePad == idx) activePad = -1
                                            }
                                        )
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    name,
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Interactive Living Glass Orb: tap to pulse energy & grow your aura,
 * toggle Zen Breathe mode for a guided calm halo directly on the home screen.
 */
@Composable
private fun LuminaOrbWidgetCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val view = LocalView.current
    val prefs = remember(context) { context.getSharedPreferences("wippix_widgets", Context.MODE_PRIVATE) }
    var energy by remember { mutableIntStateOf(prefs.getInt("lumina_energy", 12)) }
    var breatheMode by remember { mutableStateOf(false) }
    val pulseAnim = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val reduceMotion = LocalWippixReduceMotion.current

    val orbitPhase = if (reduceMotion) {
        0f
    } else {
        val infinite = rememberInfiniteTransition(label = "lumina-orbit")
        val angle by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing)),
            label = "lumina-angle"
        )
        angle
    }

    val breathScale = if (!breatheMode || reduceMotion) {
        1f
    } else {
        val infinite = rememberInfiniteTransition(label = "lumina-breath")
        val s by infinite.animateFloat(
            initialValue = 0.84f,
            targetValue = 1.16f,
            animationSpec = infiniteRepeatable(
                tween(3800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "lumina-breath-scale"
        )
        s
    }

    val level = (energy / 10) + 1

    LiquidGlassPanel(
        modifier = modifier.height(152.dp),
        shape = RoundedCornerShape(24.dp),
        dockStyle = true,
        cornerRadiusDp = 24f,
        tintOverride = Color(0xFF12102B),
        tintAlphaOverride = 0.30f
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            energy += 1
                            prefs.edit().putInt("lumina_energy", energy).apply()
                            WippixHaptics.tap(view)
                            scope.launch {
                                pulseAnim.snapTo(1f)
                                pulseAnim.animateTo(0f, WippixSprings.bouncyPop())
                            }
                        },
                        onLongPress = {
                            breatheMode = !breatheMode
                            WippixHaptics.confirm(view)
                        }
                    )
                }
                .padding(11.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (breatheMode) "BREATHE" else "LVL $level",
                    color = Color(0xFFDCEBFF),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp
                )
                Text(
                    "$energy ✨",
                    color = Color(0xFFC4B5FD),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Canvas(Modifier.fillMaxSize().padding(top = 14.dp, bottom = 10.dp)) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val baseRadius = (size.minDimension * 0.31f) * breathScale * (1f + pulseAnim.value * 0.16f)

                // Expanding tap ripple ring
                if (pulseAnim.value > 0.01f) {
                    drawCircle(
                        color = Color(0xFF93C5FD).copy(alpha = pulseAnim.value * 0.6f),
                        radius = baseRadius * (1.1f + (1f - pulseAnim.value) * 0.7f),
                        center = center,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }

                // Ambient nebula glow
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0x887C3AED),
                            Color(0x4438BDF8),
                            Color.Transparent
                        ),
                        center = center,
                        radius = baseRadius * 1.9f
                    ),
                    radius = baseRadius * 1.9f,
                    center = center
                )

                // Core glass sphere
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFF5F3FF),
                            Color(0xFF60A5FA),
                            Color(0xFF4F46E5)
                        ),
                        center = Offset(center.x - baseRadius * 0.28f, center.y - baseRadius * 0.28f),
                        radius = baseRadius * 1.25f
                    ),
                    radius = baseRadius,
                    center = center
                )

                // Orbiting firefly moons
                val moonCount = (level.coerceIn(1, 4)) + 1
                val orbitR = baseRadius * 1.42f
                repeat(moonCount) { idx ->
                    val rad = Math.toRadians((orbitPhase + idx * (360.0 / moonCount)))
                    val mx = center.x + cos(rad).toFloat() * orbitR
                    val my = center.y + sin(rad).toFloat() * (orbitR * 0.56f)
                    drawCircle(Color(0xFFE0F2FE), radius = 3.2.dp.toPx(), center = Offset(mx, my))
                }
            }

            Text(
                if (breatheMode) "Hold to exit zen" else "Tap · Hold for Zen",
                color = Color(0xB8E2E8F0),
                fontSize = 9.sp,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}

/**
 * Interactive Liquid Glass Hydration Tracker with live animated wave fill.
 */
@Composable
private fun HydraGlassWidgetCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val view = LocalView.current
    val prefs = remember(context) { context.getSharedPreferences("wippix_widgets", Context.MODE_PRIVATE) }
    val todayKey = remember { "hydra_" + SimpleDateFormat("yyyyMMdd", Locale.US).format(Date()) }
    val goal = 8
    var cups by remember { mutableIntStateOf(prefs.getInt(todayKey, 0)) }
    val fillTarget = (cups.toFloat() / goal.toFloat()).coerceIn(0f, 1f)
    val animatedFill by animateFloatAsState(
        targetValue = fillTarget,
        animationSpec = WippixSprings.bouncyPop(),
        label = "hydra-fill"
    )
    val reduceMotion = LocalWippixReduceMotion.current
    val wavePhase = if (reduceMotion) {
        0f
    } else {
        val infinite = rememberInfiniteTransition(label = "hydra-wave")
        val p by infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing)),
            label = "hydra-wave-phase"
        )
        p
    }

    LiquidGlassPanel(
        modifier = modifier.height(152.dp),
        shape = RoundedCornerShape(24.dp),
        dockStyle = true,
        cornerRadiusDp = 24f,
        tintOverride = Color(0xFF0A1B2E),
        tintAlphaOverride = 0.28f
    ) {
        Box(Modifier.fillMaxSize()) {
            // Animated translucent liquid fill
            Canvas(Modifier.fillMaxSize()) {
                if (animatedFill > 0.01f) {
                    val waterTop = size.height * (1f - animatedFill * 0.82f)
                    val path = Path().apply {
                        moveTo(0f, size.height)
                        lineTo(0f, waterTop)
                        val steps = 24
                        val amp = 4.dp.toPx() * (1f - animatedFill * 0.4f)
                        for (i in 0..steps) {
                            val x = size.width * (i.toFloat() / steps)
                            val y = waterTop + sin(wavePhase + (i.toFloat() / steps) * 2.2f * PI.toFloat()) * amp
                            lineTo(x, y)
                        }
                        lineTo(size.width, size.height)
                        close()
                    }
                    drawPath(
                        path = path,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color(0x9938BDF8),
                                Color(0xCC0284C7)
                            ),
                            startY = waterTop,
                            endY = size.height
                        )
                    )
                }
            }

            Column(
                Modifier.fillMaxSize().padding(12.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "HYDRA",
                        color = Color(0xD8E0F2FE),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp
                    )
                    Icon(
                        Icons.Default.WaterDrop,
                        contentDescription = null,
                        tint = Color(0xFF7DD3FC),
                        modifier = Modifier.size(14.dp)
                    )
                }

                Column {
                    Text(
                        "$cups / $goal",
                        color = Color.White,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.8).sp
                    )
                    Text(
                        if (cups >= goal) "Daily goal complete!" else "glasses today",
                        color = Color(0xDCE0F2FE),
                        fontSize = 10.sp
                    )
                }

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        Modifier
                            .weight(1f)
                            .height(30.dp)
                            .clip(CircleShape)
                            .background(Color(0x33FFFFFF))
                            .border(0.8.dp, Color(0x55FFFFFF), CircleShape)
                            .clickable {
                                if (cups > 0) {
                                    cups -= 1
                                    prefs.edit().putInt(todayKey, cups).apply()
                                    WippixHaptics.tick(view)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "Remove glass", tint = Color.White, modifier = Modifier.size(15.dp))
                    }
                    Box(
                        Modifier
                            .weight(1.4f)
                            .height(30.dp)
                            .clip(CircleShape)
                            .background(Color(0x5538BDF8))
                            .border(0.9.dp, Color(0xAAFFFFFF), CircleShape)
                            .clickable {
                                cups = (cups + 1).coerceAtMost(16)
                                prefs.edit().putInt(todayKey, cups).apply()
                                WippixHaptics.confirm(view)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add glass", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

/**
 * 1-tap Liquid Glass 25-minute Focus Ring timer right on the Home Screen.
 */
@Composable
private fun FocusRingWidgetCard(modifier: Modifier = Modifier) {
    val view = LocalView.current
    val totalSeconds = 25 * 60
    var remainingSeconds by remember { mutableIntStateOf(totalSeconds) }
    var running by remember { mutableStateOf(false) }

    LaunchedEffect(running) {
        while (running && remainingSeconds > 0) {
            delay(1000L)
            remainingSeconds = (remainingSeconds - 1).coerceAtLeast(0)
            if (remainingSeconds == 0) {
                running = false
                WippixHaptics.confirm(view)
            }
        }
    }

    val progress = 1f - (remainingSeconds.toFloat() / totalSeconds.toFloat())
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = WippixSprings.gentle(),
        label = "focus-ring-progress"
    )
    val mins = remainingSeconds / 60
    val secs = remainingSeconds % 60
    val formatted = String.format(Locale.US, "%02d:%02d", mins, secs)

    LiquidGlassPanel(
        modifier = modifier.height(152.dp),
        shape = RoundedCornerShape(24.dp),
        dockStyle = true,
        cornerRadiusDp = 24f,
        tintOverride = Color(0xFF1A1026),
        tintAlphaOverride = 0.28f
    ) {
        Column(
            Modifier.fillMaxSize().padding(11.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "FOCUS",
                    color = Color(0xD8F3E8FF),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.6.sp
                )
                Icon(
                    Icons.Default.Refresh,
                    contentDescription = "Reset focus timer",
                    tint = Color(0xCCE9D5FF),
                    modifier = Modifier
                        .size(15.dp)
                        .clip(CircleShape)
                        .clickable {
                            running = false
                            remainingSeconds = totalSeconds
                            WippixHaptics.tick(view)
                        }
                )
            }

            Box(
                Modifier
                    .size(74.dp)
                    .clip(CircleShape)
                    .clickable {
                        if (remainingSeconds == 0) remainingSeconds = totalSeconds
                        running = !running
                        WippixHaptics.confirm(view)
                    },
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val strokeW = 5.5.dp.toPx()
                    val inset = strokeW / 2f
                    val arcSize = Size(size.width - strokeW, size.height - strokeW)
                    drawArc(
                        color = Color.White.copy(alpha = 0.16f),
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                    drawArc(
                        brush = Brush.sweepGradient(
                            listOf(Color(0xFFF472B6), Color(0xFFA78BFA), Color(0xFF38BDF8), Color(0xFFF472B6))
                        ),
                        startAngle = -90f,
                        sweepAngle = (animatedProgress * 360f).coerceAtLeast(if (running) 12f else 0f),
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        formatted,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Icon(
                        if (running) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (running) "Pause" else "Start",
                        tint = Color(0xFFE9D5FF),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Text(
                if (running) "Stay in flow" else "Tap ring to focus",
                color = Color(0xB8E2E8F0),
                fontSize = 9.sp
            )
        }
    }
}
