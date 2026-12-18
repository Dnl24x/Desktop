package com.wippix.launcher

import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Airplay
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale

private enum class IslandMode {
    COMPACT,
    IDLE_ACTIONS,
    MUSIC_EXPANDED,
    TIMER_EXPANDED
}

/**
 * Interactive iOS 27 Dynamic Island matching the Figma Dynamic Island kit:
 * - Compact obsidian pill (auto-expands to split Live Activity when music or timer is active)
 * - Expanded Music Player card (album art, live EQ bars, 6dp progress bar, prev/pause/next/AirPlay)
 * - Expanded Live Timer card (amber Pause + Cancel circular buttons, big tabular amber countdown)
 * - 1-tap jump to Wippix AI Siri experience
 */
@Composable
internal fun IOS27InteractiveDynamicIsland(
    mediaTitle: String,
    mediaArtist: String,
    mediaPackage: String,
    mediaPlaying: Boolean,
    hasSystemOverlay: Boolean = false,
    idleWidthDp: Float = 124f,
    idleHeightDp: Float = 34f,
    offsetXDp: Float = 0f,
    offsetYDp: Float = 0f,
    onOpenWippixAI: () -> Unit,
    onOpenMediaApp: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val reduceMotion = LocalWippixReduceMotion.current

    var mode by remember { mutableStateOf(IslandMode.COMPACT) }
    var timerSeconds by remember { mutableIntStateOf(5 * 60) } // 5:00 default quick timer
    var timerRunning by remember { mutableStateOf(false) }
    var localPlaying by remember(mediaPlaying) { mutableStateOf(mediaPlaying) }
    var mediaProgress by remember { mutableIntStateOf(34) } // seconds elapsed for visual feedback
    var activationGlow by remember { mutableStateOf(true) }
    val glowAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (activationGlow) 1f else 0f,
        animationSpec = tween(durationMillis = if (activationGlow) 280 else 520),
        label = "island-activation-glow"
    )
    LaunchedEffect(Unit) {
        delay(1600L)
        activationGlow = false
    }

    LaunchedEffect(timerRunning) {
        while (timerRunning && timerSeconds > 0) {
            delay(1000L)
            timerSeconds = (timerSeconds - 1).coerceAtLeast(0)
            if (timerSeconds == 0) {
                timerRunning = false
                WippixHaptics.confirm(view)
            }
        }
    }

    LaunchedEffect(localPlaying, mode) {
        while (localPlaying) {
            delay(1000L)
            mediaProgress = (mediaProgress + 1) % 209
        }
    }

    val hasLiveActivity = localPlaying || mediaTitle.isNotBlank() || timerRunning
    val isExpanded = mode != IslandMode.COMPACT

    fun sendMediaAction(action: String) {
        WippixHaptics.tap(view)
        if (action == "toggle") localPlaying = !localPlaying
        if (mediaPackage.isNotBlank()) {
            context.sendBroadcast(
                Intent(WippixNotificationListenerService.ACTION_MEDIA_CONTROL)
                    .setPackage(context.packageName)
                    .putExtra(WippixNotificationListenerService.EXTRA_MEDIA_PACKAGE, mediaPackage)
                    .putExtra(WippixNotificationListenerService.EXTRA_MEDIA_ACTION, action)
            )
        }
    }

    val cornerDp by animateDpAsState(
        targetValue = if (isExpanded) 38.dp else 20.dp,
        animationSpec = WippixSprings.bouncyPop(),
        label = "island-corner"
    )
    val shape = RoundedCornerShape(cornerDp)

    val timerFormatted = String.format(Locale.US, "%d:%02d", timerSeconds / 60, timerSeconds % 60)
    val elapsedStr = String.format(Locale.US, "%d:%02d", mediaProgress / 60, mediaProgress % 60)

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter
    ) {
        if (hasSystemOverlay && !isExpanded && !timerRunning) {
            // System Dynamic Island overlay is already drawing the single compact pill —
            // keep only an invisible tap zone over it so tapping expands active Music/Timer or Quick Actions with ZERO double-pill!
            Box(
                Modifier
                    .offset(x = offsetXDp.dp, y = offsetYDp.coerceAtLeast(0f).dp)
                    .width(idleWidthDp.coerceIn(72f, 220f).dp)
                    .height(idleHeightDp.coerceIn(24f, 54f).dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        WippixHaptics.tap(view)
                        mode = when {
                            mediaTitle.isNotBlank() || localPlaying -> IslandMode.MUSIC_EXPANDED
                            timerRunning -> IslandMode.TIMER_EXPANDED
                            else -> IslandMode.IDLE_ACTIONS
                        }
                    }
            )
            return@Box
        }

        Box(
            Modifier
                .then(
                    if (isExpanded) Modifier.fillMaxWidth().padding(horizontal = 4.dp)
                    else Modifier
                        .offset(x = offsetXDp.dp, y = offsetYDp.coerceAtLeast(0f).dp)
                        .width(if (hasLiveActivity) maxOf(idleWidthDp + 70f, 210f).dp else idleWidthDp.coerceIn(72f, 220f).dp)
                )
                .animateContentSize(animationSpec = WippixSprings.bouncyPop())
                .shadow(if (isExpanded) 22.dp else 8.dp, shape, ambientColor = Color(0x99000000), spotColor = Color(0xCC000000))
                .clip(shape)
                .background(Color(0xFF000000))
                .border(
                    width = if (glowAlpha > 0.02f) 1.8.dp else 0.8.dp,
                    brush = if (glowAlpha > 0.02f) {
                        Brush.sweepGradient(
                            listOf(
                                Color(0xFF38BDF8).copy(alpha = glowAlpha),
                                Color(0xFF818CF8).copy(alpha = glowAlpha),
                                Color(0xFFF472B6).copy(alpha = glowAlpha),
                                Color(0xFF38BDF8).copy(alpha = glowAlpha)
                            )
                        )
                    } else {
                        Brush.verticalGradient(
                            listOf(Color(0x38FFFFFF), Color(0x14FFFFFF), Color(0x28FFFFFF))
                        )
                    },
                    shape = shape
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    WippixHaptics.tap(view)
                    mode = when (mode) {
                        IslandMode.COMPACT -> when {
                            timerRunning -> IslandMode.TIMER_EXPANDED
                            mediaTitle.isNotBlank() || localPlaying -> IslandMode.MUSIC_EXPANDED
                            else -> IslandMode.IDLE_ACTIONS
                        }
                        else -> IslandMode.COMPACT
                    }
                }
        ) {
            AnimatedContent(
                targetState = mode,
                transitionSpec = {
                    (fadeIn(tween(150)) + scaleIn(initialScale = 0.94f, animationSpec = WippixSprings.bouncyPop())) togetherWith
                        (fadeOut(tween(110)) + scaleOut(targetScale = 0.96f))
                },
                label = "island-content"
            ) { activeMode ->
                when (activeMode) {
                    IslandMode.COMPACT -> {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(idleHeightDp.coerceIn(24f, 54f).dp)
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            if (hasLiveActivity) {
                                // Left live badge (album art / timer icon)
                                Box(
                                    Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.linearGradient(
                                                if (timerRunning) listOf(Color(0xFFFF9F0A), Color(0xFFFF6B00))
                                                else listOf(Color(0xFF7C3AED), Color(0xFF38BDF8))
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        if (timerRunning) Icons.Default.Timer else Icons.Default.MusicNote,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }

                                // Right live indicator (amber countdown OR animated EQ bars)
                                if (timerRunning) {
                                    Text(
                                        timerFormatted,
                                        color = Color(0xFFFF9F0A),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                } else {
                                    IslandEqualizerBars(active = localPlaying, reduceMotion = reduceMotion)
                                }
                            } else {
                                // Pure sleek obsidian Dynamic Island (no blue dot)
                                Spacer(Modifier.width(1.dp))
                            }
                        }
                    }

                    IslandMode.IDLE_ACTIONS -> {
                        // Clean compact pill when NO music is playing (never shows fake Music player!)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "No active audio",
                                color = Color(0x99FFFFFF),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    Modifier
                                        .clip(CircleShape)
                                        .background(Color(0x33FF9F0A))
                                        .clickable {
                                            WippixHaptics.confirm(view)
                                            mode = IslandMode.TIMER_EXPANDED
                                        }
                                        .padding(horizontal = 11.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Default.Timer, null, tint = Color(0xFFFF9F0A), modifier = Modifier.size(13.dp))
                                    Text("Timer", color = Color(0xFFFF9F0A), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Row(
                                    Modifier
                                        .clip(CircleShape)
                                        .background(Color(0x3338BDF8))
                                        .clickable {
                                            WippixHaptics.confirm(view)
                                            mode = IslandMode.COMPACT
                                            onOpenWippixAI()
                                        }
                                        .padding(horizontal = 11.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Default.AutoAwesome, null, tint = Color(0xFF7DD3FC), modifier = Modifier.size(13.dp))
                                    Text("Wippix AI", color = Color(0xFF7DD3FC), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    IslandMode.MUSIC_EXPANDED -> {
                        // Exact match to Figma 5:726 (Expanded Music Player Dynamic Island)
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Mode switcher strip (Music | Timer | Wippix AI)
                            IslandModePills(
                                active = "Music",
                                onMusic = { mode = IslandMode.MUSIC_EXPANDED },
                                onTimer = {
                                    WippixHaptics.tick(view)
                                    mode = IslandMode.TIMER_EXPANDED
                                },
                                onAI = {
                                    WippixHaptics.confirm(view)
                                    mode = IslandMode.COMPACT
                                    onOpenWippixAI()
                                }
                            )

                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    Modifier
                                        .size(54.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            Brush.linearGradient(
                                                listOf(Color(0xFF6366F1), Color(0xFFEC4899), Color(0xFFF59E0B))
                                            )
                                        )
                                        .clickable {
                                            if (mediaPackage.isNotBlank()) {
                                                mode = IslandMode.COMPACT
                                                onOpenMediaApp(mediaPackage)
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
                                }

                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        mediaTitle.ifBlank { "Wippix Music" },
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        mediaArtist.ifBlank { "Tap play to start audio" },
                                        color = Color(0x99FFFFFF),
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                IslandEqualizerBars(active = localPlaying, reduceMotion = reduceMotion)
                            }

                            // 6dp progress bar with timestamps (0:34 ---- 3:29)
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(elapsedStr, color = Color(0x99FFFFFF), fontSize = 10.sp)
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .height(6.dp)
                                        .clip(CircleShape)
                                        .background(Color(0x33FFFFFF))
                                ) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth((mediaProgress / 209f).coerceIn(0.05f, 1f))
                                            .fillMaxHeight()
                                            .clip(CircleShape)
                                            .background(Color.White)
                                    )
                                }
                                Text("3:29", color = Color(0x99FFFFFF), fontSize = 10.sp)
                            }

                            // Transport controls: Prev / Pause / Next + AirPlay
                            Box(Modifier.fillMaxWidth()) {
                                Row(
                                    Modifier.align(Alignment.Center),
                                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.SkipPrevious,
                                        contentDescription = "Previous",
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp).clickable { sendMediaAction("previous") }
                                    )
                                    Icon(
                                        if (localPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = "Play or pause",
                                        tint = Color.White,
                                        modifier = Modifier.size(34.dp).clickable { sendMediaAction("toggle") }
                                    )
                                    Icon(
                                        Icons.Default.SkipNext,
                                        contentDescription = "Next",
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp).clickable { sendMediaAction("next") }
                                    )
                                }
                                Icon(
                                    Icons.Default.Airplay,
                                    contentDescription = "Audio output",
                                    tint = Color(0xAAFFFFFF),
                                    modifier = Modifier.align(Alignment.CenterEnd).size(20.dp)
                                )
                            }
                        }
                    }

                    IslandMode.TIMER_EXPANDED -> {
                        // Exact match to Figma 5:2715 (Expanded Live Timer Dynamic Island)
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            IslandModePills(
                                active = "Timer",
                                onMusic = {
                                    WippixHaptics.tick(view)
                                    mode = IslandMode.MUSIC_EXPANDED
                                },
                                onTimer = { mode = IslandMode.TIMER_EXPANDED },
                                onAI = {
                                    WippixHaptics.confirm(view)
                                    mode = IslandMode.COMPACT
                                    onOpenWippixAI()
                                }
                            )

                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Box(
                                        Modifier
                                            .size(54.dp)
                                            .clip(CircleShape)
                                            .background(Color(0x38FF9F0A))
                                            .clickable {
                                                if (timerSeconds == 0) timerSeconds = 5 * 60
                                                timerRunning = !timerRunning
                                                WippixHaptics.confirm(view)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            if (timerRunning) Icons.Default.Pause else Icons.Default.PlayArrow,
                                            contentDescription = "Pause or resume timer",
                                            tint = Color(0xFFFF9F0A),
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                    Box(
                                        Modifier
                                            .size(54.dp)
                                            .clip(CircleShape)
                                            .background(Color(0x2EFFFFFF))
                                            .clickable {
                                                timerRunning = false
                                                timerSeconds = 5 * 60
                                                WippixHaptics.tick(view)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "Reset timer",
                                            tint = Color.White,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.Bottom,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        "Timer",
                                        color = Color(0xCCFF9F0A),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(bottom = 7.dp)
                                    )
                                    Text(
                                        timerFormatted,
                                        color = Color(0xFFFF9F0A),
                                        fontSize = 40.sp,
                                        fontWeight = FontWeight.Light,
                                        letterSpacing = (-1.5).sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IslandModePills(
    active: String,
    onMusic: () -> Unit,
    onTimer: () -> Unit,
    onAI: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        listOf(
            Triple("Music", Icons.Default.MusicNote, onMusic),
            Triple("Timer", Icons.Default.Timer, onTimer),
            Triple("Wippix AI", Icons.Default.AutoAwesome, onAI)
        ).forEach { (label, icon, onClick) ->
            val selected = active == label
            Row(
                Modifier
                    .clip(CircleShape)
                    .background(if (selected) Color(0x2EFFFFFF) else Color(0x14FFFFFF))
                    .clickable(onClick = onClick)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (label == "Wippix AI") Color(0xFF7DD3FC) else if (selected) Color.White else Color(0x99FFFFFF),
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    label,
                    color = if (selected) Color.White else Color(0xAAFFFFFF),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun IslandEqualizerBars(active: Boolean, reduceMotion: Boolean) {
    val colors = remember {
        listOf(Color(0xFF38BDF8), Color(0xFF818CF8), Color(0xFFF472B6), Color(0xFFFB923C), Color(0xFF34D399))
    }
    val animValues = if (!active || reduceMotion) {
        listOf(0.35f, 0.55f, 0.40f, 0.60f, 0.30f)
    } else {
        val infinite = rememberInfiniteTransition(label = "island-eq")
        val a0 by infinite.animateFloat(0.25f, 1f, infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse), label = "eq0")
        val a1 by infinite.animateFloat(0.45f, 0.95f, infiniteRepeatable(tween(310, easing = LinearEasing), RepeatMode.Reverse), label = "eq1")
        val a2 by infinite.animateFloat(0.20f, 1f, infiniteRepeatable(tween(490, easing = LinearEasing), RepeatMode.Reverse), label = "eq2")
        val a3 by infinite.animateFloat(0.35f, 0.90f, infiniteRepeatable(tween(360, easing = LinearEasing), RepeatMode.Reverse), label = "eq3")
        val a4 by infinite.animateFloat(0.25f, 0.85f, infiniteRepeatable(tween(440, easing = LinearEasing), RepeatMode.Reverse), label = "eq4")
        listOf(a0, a1, a2, a3, a4)
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(16.dp)
    ) {
        animValues.forEachIndexed { idx, frac ->
            Box(
                Modifier
                    .width(2.5.dp)
                    .fillMaxHeight(frac.coerceIn(0.2f, 1f))
                    .clip(CircleShape)
                    .background(colors[idx % colors.size])
            )
        }
    }
}
