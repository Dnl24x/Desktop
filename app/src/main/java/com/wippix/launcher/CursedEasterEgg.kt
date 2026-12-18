package com.wippix.launcher

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

private object CursedHorrorAudio {
    private const val SAMPLE_RATE = 16000

    /** Low unsettling cave-14 style dissonant horror drone */
    fun playCaveSting(durationMs: Int = 550) {
        val count = (SAMPLE_RATE * durationMs) / 1000
        val pcm = ShortArray(count)
        val rng = Random(System.nanoTime())
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val env = exp(-t * 3.8)
            val sub = sin(2.0 * PI * 54.0 * t) * 0.55
            val tritone = sin(2.0 * PI * 76.5 * t) * 0.35
            val hiss = rng.nextDouble(-1.0, 1.0) * 0.18
            val sample = (sub + tritone + hiss) * env * 15000.0
            pcm[i] = sample.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        playPcm(pcm, durationMs)
    }

    /** Harsh static glitch burst for entity vanish / jumpscare */
    fun playGlitchBurst(durationMs: Int = 260) {
        val count = (SAMPLE_RATE * durationMs) / 1000
        val pcm = ShortArray(count)
        val rng = Random(System.nanoTime())
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val screech = if (sin(2.0 * PI * (180.0 + (i % 73) * 14.0) * t) > 0) 0.7 else -0.7
            val noise = rng.nextDouble(-1.0, 1.0) * 0.65
            val env = exp(-t * 5.0)
            val sample = (screech * 0.5 + noise * 0.5) * env * 19000.0
            pcm[i] = sample.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        playPcm(pcm, durationMs)
    }

    /** Soft blocky footstep thud */
    fun playStep() {
        val durationMs = 65
        val count = (SAMPLE_RATE * durationMs) / 1000
        val pcm = ShortArray(count)
        val rng = Random(System.nanoTime())
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val env = exp(-t * 42.0)
            val sample = (sin(2.0 * PI * 92.0 * t) * 0.5 + rng.nextDouble(-1.0, 1.0) * 0.5) * env * 9000.0
            pcm[i] = sample.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        playPcm(pcm, durationMs)
    }

    private fun playPcm(pcm: ShortArray, durationMs: Int) {
        runCatching {
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(pcm.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(pcm, 0, pcm.size)
            track.play()
            Thread.sleep(durationMs.toLong() + 30L)
            track.stop()
            track.release()
        }
    }
}

private enum class CursedStage {
    CURSED_HOME,
    MCPE_TITLE,
    MCPE_3D_WORLD,
    FATAL_CRASH
}

/**
 * Secret Easter Egg: Wippix OS 0.0.0 (Cursed Edition) + First-Person 3D Minecraft PE Alpha 0.0.0 Horror!
 */
@Composable
internal fun WippixCursedZeroZeroZeroOverlay(
    currentVersion: String,
    onExit: () -> Unit
) {
    var stage by remember { mutableStateOf(CursedStage.CURSED_HOME) }

    AnimatedContent(
        targetState = stage,
        transitionSpec = { fadeIn(tween(110)) togetherWith fadeOut(tween(110)) },
        label = "cursed-000-stage"
    ) { activeStage ->
        when (activeStage) {
            CursedStage.CURSED_HOME -> CursedWippix000Home(
                currentVersion = currentVersion,
                onOpenMinecraft = { stage = CursedStage.MCPE_TITLE },
                onEscapeToModern = onExit
            )
            CursedStage.MCPE_TITLE -> Mcpe000TitleScreen(
                onEnterWorld = { stage = CursedStage.MCPE_3D_WORLD },
                onBackToHome = { stage = CursedStage.CURSED_HOME }
            )
            CursedStage.MCPE_3D_WORLD -> Mcpe000FirstPersonHorror(
                onCrash = { stage = CursedStage.FATAL_CRASH },
                onQuit = { stage = CursedStage.CURSED_HOME }
            )
            CursedStage.FATAL_CRASH -> CursedFatalCrashScreen(
                currentVersion = currentVersion,
                onRetry = { stage = CursedStage.MCPE_TITLE },
                onRebootModern = onExit
            )
        }
    }
}

@Composable
private fun CursedWippix000Home(
    currentVersion: String,
    onOpenMinecraft: () -> Unit,
    onEscapeToModern: () -> Unit
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var cursedSec by remember { mutableIntStateOf(59) }
    var flicker by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        scope.launch(Dispatchers.Default) { CursedHorrorAudio.playCaveSting(600) }
        while (true) {
            delay(1000L)
            cursedSec = if (cursedSec <= 0) 59 else cursedSec - 1
            flicker = cursedSec % 5 == 0
        }
    }

    Box(Modifier.fillMaxSize().background(Color(0xFF030304))) {
        // Static grain + VHS scanlines
        Canvas(Modifier.fillMaxSize()) {
            val rng = Random(cursedSec * 31)
            var y = 0f
            while (y < size.height) {
                drawLine(Color(0x1CFFFFFF), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.4f)
                y += 6f
            }
            repeat(90) {
                drawRect(
                    color = Color(0x22FFFFFF),
                    topLeft = Offset(rng.nextFloat() * size.width, rng.nextFloat() * size.height),
                    size = Size(rng.nextFloat() * 14f + 2f, 2f)
                )
            }
            // Faint staring white eyes in the background darkness
            if (flicker) {
                val cx = size.width * 0.5f
                val cy = size.height * 0.30f
                drawRect(Color(0xBBFFFFFF), Offset(cx - 32f, cy), Size(18f, 9f))
                drawRect(Color(0xBBFFFFFF), Offset(cx + 14f, cy), Size(18f, 9f))
            }
        }

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Corrupted Status Bar
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("03:33:${cursedSec.toString().padStart(2, '0')}", color = Color(0xCCFFFFFF), fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                Text("WIPPIX 0.0.0", color = Color(0xFFFF2D2D), fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("0% !", color = Color(0xFFFF2D2D), fontFamily = FontFamily.Monospace, fontSize = 12.sp)
            }

            // Single ominous pre-installed app: Minecraft PE 0.0.0
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Text(
                    "1 CORRUPTED PACKAGE FOUND",
                    color = Color(0x88FF453A),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    letterSpacing = 1.5.sp
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            WippixHaptics.longPress(view)
                            onOpenMinecraft()
                        }
                        .padding(14.dp)
                ) {
                    CursedBedrockIcon(Modifier.size(72.dp))
                    Text(
                        "Minecraft PE\n0.0.0",
                        color = Color.White,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }

                Text(
                    "Do not open World_000.",
                    color = Color(0x66FFFFFF),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
            }

            // Safe Escape Button
            Box(
                Modifier
                    .fillMaxWidth()
                    .border(1.dp, Color(0x55FFFFFF))
                    .background(Color(0x44000000))
                    .clickable {
                        WippixHaptics.confirm(view)
                        onEscapeToModern()
                    }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "EXIT 0.0.0 → RETURN TO WIPPIX $currentVersion",
                    color = Color(0xCCFFFFFF),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun CursedBedrockIcon(modifier: Modifier = Modifier) {
    Canvas(modifier.border(2.dp, Color(0xFF000000))) {
        val cell = size.width / 8f
        val rng = Random(422)
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                val v = rng.nextInt(3)
                val c = when {
                    y < 2 && v != 0 -> Color(0xFF2D5A27) // dead desaturated grass
                    v == 0 -> Color(0xFF1A1A1A)
                    v == 1 -> Color(0xFF3E3E3E)
                    else -> Color(0xFF5A5A5A)
                }
                drawRect(c, Offset(x * cell, y * cell), Size(cell + 1f, cell + 1f))
            }
        }
        // Two eerie tiny white eyes embedded in the icon
        drawRect(Color.White, Offset(cell * 2f, cell * 4f), Size(cell, cell * 0.6f))
        drawRect(Color.White, Offset(cell * 5f, cell * 4f), Size(cell, cell * 0.6f))
    }
}

/**
 * Authentic Cursed Minecraft PE Alpha 0.0.0 Title Screen (Bedrock tiled wall + glitched logo + World_000)
 */
@Composable
private fun Mcpe000TitleScreen(
    onEnterWorld: () -> Unit,
    onBackToHome: () -> Unit
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val infinite = rememberInfiniteTransition(label = "mcpe-title-glitch")
    val glitchX by infinite.animateFloat(
        initialValue = -2f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(tween(90, easing = LinearEasing), RepeatMode.Reverse),
        label = "mcpe-glitch-x"
    )

    LaunchedEffect(Unit) {
        scope.launch(Dispatchers.Default) { CursedHorrorAudio.playCaveSting(700) }
    }

    Box(Modifier.fillMaxSize().background(Color(0xFF141414))) {
        // Dark tiled Bedrock background (iconic Alpha 0.0.0 creepypasta detail!)
        Canvas(Modifier.fillMaxSize()) {
            val tile = 22.dp.toPx()
            val rng = Random(666)
            var y = 0f
            while (y < size.height) {
                var x = 0f
                while (x < size.width) {
                    val shade = when (rng.nextInt(4)) {
                        0 -> Color(0xFF121212)
                        1 -> Color(0xFF1E1E1E)
                        2 -> Color(0xFF2B2B2B)
                        else -> Color(0xFF0A0A0A)
                    }
                    drawRect(shade, Offset(x, y), Size(tile + 1f, tile + 1f))
                    x += tile
                }
                y += tile
            }
        }

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 28.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("v0.0.0 alpha", color = Color(0xAAFFFFFF), fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                Text("ERR_422", color = Color(0xAAFF3B30), fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "MINECRAFT",
                        color = Color(0xFFD4D4D4),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 38.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 2.sp,
                        modifier = Modifier.graphicsLayer { translationX = glitchX }
                    )
                    Text(
                        "POCKET EDITION 0.0.0",
                        color = Color(0xFF9CA3AF),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        letterSpacing = 3.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "HE IS IN THE FOG",
                        color = Color(0xFFFFD60A),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Classic MCPE beveled grey buttons
                Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    McpeGreyButton("Play  [World_000]") {
                        WippixHaptics.confirm(view)
                        onEnterWorld()
                    }
                    McpeGreyButton("Join Game  (1 player online)", enabled = false) {}
                    McpeGreyButton("Quit to 0.0.0 Home") {
                        WippixHaptics.tap(view)
                        onBackToHome()
                    }
                }
            }

            Text(
                "© Mojang AB · Corrupted Build 0.0.0",
                color = Color(0x77FFFFFF),
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp
            )
        }
    }
}

@Composable
private fun McpeGreyButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(50.dp)
            .background(if (enabled) Color(0xFF6B6B6B) else Color(0xFF3A3A3A))
            .border(2.dp, if (enabled) Color(0xFF1F1F1F) else Color(0xFF141414))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (enabled) Color.White else Color(0xFF7A7A7A),
            fontFamily = FontFamily.Monospace,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

/**
 * REAL FIRST-PERSON 3D RAYCASTED MINECRAFT PE 0.0.0 HORROR WORLD!
 * - Classic MCPE D-Pad movement + drag anywhere to look 360°
 * - Thick eerie Alpha 0.0.0 fog swallowing blocky stone/wood corridors
 * - White-eyed Entity stalking you at the edge of the fog — vanishes with static & horror audio when spotted!
 * - Ends in a glitch flash + Wippix 0.0.0 Fatal System Crash screen
 */
@Composable
private fun Mcpe000FirstPersonHorror(
    onCrash: () -> Unit,
    onQuit: () -> Unit
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    // 10x10 blocky Alpha world map (1=Cobblestone wall, 2=Leafless Oak Trunk, 3=Bedrock pillar)
    val worldMap = remember {
        arrayOf(
            intArrayOf(3, 3, 3, 3, 3, 3, 3, 3, 3, 3),
            intArrayOf(3, 0, 0, 0, 1, 0, 0, 0, 0, 3),
            intArrayOf(3, 0, 2, 0, 0, 0, 1, 1, 0, 3),
            intArrayOf(3, 0, 0, 0, 0, 0, 0, 0, 0, 3),
            intArrayOf(3, 1, 0, 0, 0, 0, 0, 2, 0, 3),
            intArrayOf(3, 0, 0, 2, 0, 0, 0, 0, 0, 3),
            intArrayOf(3, 0, 0, 0, 0, 1, 0, 0, 0, 3),
            intArrayOf(3, 0, 1, 0, 0, 0, 0, 2, 0, 3),
            intArrayOf(3, 0, 0, 0, 0, 0, 0, 0, 0, 3),
            intArrayOf(3, 3, 3, 3, 3, 3, 3, 3, 3, 3)
        )
    }

    var playerX by remember { mutableFloatStateOf(4.5f) }
    var playerY by remember { mutableFloatStateOf(4.5f) }
    var playerAngle by remember { mutableFloatStateOf(0.0f) } // radians
    var handBob by remember { mutableFloatStateOf(0f) }

    // Stalking Entity position (starts just inside the fog ahead of the player)
    var entityX by remember { mutableFloatStateOf(7.2f) }
    var entityY by remember { mutableFloatStateOf(4.5f) }
    var entityVisible by remember { mutableStateOf(true) }
    var sightings by remember { mutableIntStateOf(0) }
    var glitchFlash by remember { mutableStateOf(false) }

    val chatLines = remember {
        mutableStateListOf("0.0.0 joined the game", "<0.0.0> do not look into the fog")
    }

    fun isWalkable(nx: Float, ny: Float): Boolean {
        val ix = nx.toInt()
        val iy = ny.toInt()
        if (iy !in worldMap.indices || ix !in worldMap[0].indices) return false
        return worldMap[iy][ix] == 0
    }

    fun movePlayer(forward: Float, strafe: Float) {
        val step = 0.34f
        val dx = cos(playerAngle) * forward * step - sin(playerAngle) * strafe * step
        val dy = sin(playerAngle) * forward * step + cos(playerAngle) * strafe * step
        if (isWalkable(playerX + dx, playerY)) playerX += dx
        if (isWalkable(playerX, playerY + dy)) playerY += dy
        handBob += 1.1f
        WippixHaptics.tick(view)
        scope.launch(Dispatchers.Default) { CursedHorrorAudio.playStep() }
    }

    // Entity AI loop: watches when you look directly at it, teleports closer, and triggers crash on 3rd sighting!
    LaunchedEffect(Unit) {
        val eerieMessages = listOf(
            "<null> why are you still here",
            "<0.0.0> turn around",
            "Error 422: memory corrupted",
            "<0.0.0> I SEE YOU"
        )
        while (true) {
            delay(220L)
            if (entityVisible) {
                val dx = entityX - playerX
                val dy = entityY - playerY
                val dist = hypot(dx, dy)
                val angleToEntity = atan2(dy, dx)
                var diff = angleToEntity - playerAngle
                while (diff > PI) diff -= (2.0 * PI).toFloat()
                while (diff < -PI) diff += (2.0 * PI).toFloat()

                // Player spotted the entity in the fog or got too close!
                if ((abs(diff) < 0.24f && dist < 4.4f) || dist < 1.35f) {
                    sightings++
                    glitchFlash = true
                    WippixHaptics.longPress(view)
                    scope.launch(Dispatchers.Default) { CursedHorrorAudio.playGlitchBurst(280) }
                    val msg = eerieMessages[(sightings - 1).coerceIn(0, eerieMessages.lastIndex)]
                    chatLines.add(msg)
                    if (chatLines.size > 4) chatLines.removeAt(0)
                    delay(260L)
                    glitchFlash = false

                    if (sightings >= 3) {
                        delay(180L)
                        onCrash()
                        return@LaunchedEffect
                    } else {
                        // Teleport entity behind the player just inside the fog!
                        val behindAngle = playerAngle + PI.toFloat() + Random.nextFloat() * 0.6f - 0.3f
                        val tx = (playerX + cos(behindAngle) * 3.1f).coerceIn(1.5f, 8.5f)
                        val ty = (playerY + sin(behindAngle) * 3.1f).coerceIn(1.5f, 8.5f)
                        if (isWalkable(tx, ty)) {
                            entityX = tx
                            entityY = ty
                        }
                    }
                }
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF9EA6AE))
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    playerAngle += dragAmount.x * 0.0065f
                    change.consume()
                }
            }
    ) {
        // Real-time First-Person 3D Raycasted MCPE World Canvas
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val halfH = h * 0.5f
            val fogColor = Color(0xFF9DA5AE)

            // Eerie foggy Alpha sky & flat grass/dirt floor
            drawRect(
                Brush.verticalGradient(listOf(Color(0xFF7B8591), fogColor)),
                Offset.Zero,
                Size(w, halfH)
            )
            drawRect(
                Brush.verticalGradient(listOf(fogColor, Color(0xFF3E4F33), Color(0xFF283521))),
                Offset(0f, halfH),
                Size(w, halfH)
            )

            val rayCount = 96
            val fov = 1.05f
            val colW = w / rayCount
            val zBuffer = FloatArray(rayCount) { 100f }

            for (i in 0 until rayCount) {
                val rayAngle = (playerAngle - fov / 2f) + (i.toFloat() / rayCount) * fov
                val rayCos = cos(rayAngle)
                val raySin = sin(rayAngle)

                var dist = 0.08f
                var hitType = 0
                while (dist < 7.5f && hitType == 0) {
                    val tx = (playerX + rayCos * dist).toInt()
                    val ty = (playerY + raySin * dist).toInt()
                    if (ty !in worldMap.indices || tx !in worldMap[0].indices) {
                        hitType = 3
                        break
                    }
                    val cell = worldMap[ty][tx]
                    if (cell != 0) {
                        hitType = cell
                    } else {
                        dist += 0.06f
                    }
                }

                // Fix fisheye distortion
                val perpDist = (dist * cos(rayAngle - playerAngle)).coerceAtLeast(0.15f)
                zBuffer[i] = perpDist

                if (hitType != 0) {
                    val wallH = (h / perpDist).coerceAtMost(h * 1.6f)
                    val topY = halfH - wallH / 2f
                    val fogFactor = (perpDist / 6.2f).coerceIn(0f, 1f)

                    val baseWall = when (hitType) {
                        1 -> Color(0xFF6B6F73) // Cobblestone
                        2 -> Color(0xFF5A4028) // Leafless oak trunk
                        else -> Color(0xFF2B2D30) // Bedrock border
                    }
                    // Pixelated shading bands
                    val shade = if ((i % 3) == 0) 0.88f else 1.0f
                    val lit = Color(
                        red = baseWall.red * shade + (fogColor.red - baseWall.red * shade) * fogFactor,
                        green = baseWall.green * shade + (fogColor.green - baseWall.green * shade) * fogFactor,
                        blue = baseWall.blue * shade + (fogColor.blue - baseWall.blue * shade) * fogFactor,
                        alpha = 1f
                    )
                    drawRect(lit, Offset(i * colW, topY), Size(colW + 1.5f, wallH))
                }
            }

            // Render the Stalking White-Eyed Entity sprite in 3D space with z-buffer occlusion!
            if (entityVisible) {
                val dx = entityX - playerX
                val dy = entityY - playerY
                val dist = hypot(dx, dy).coerceAtLeast(0.25f)
                var relAngle = atan2(dy, dx) - playerAngle
                while (relAngle > PI) relAngle -= (2.0 * PI).toFloat()
                while (relAngle < -PI) relAngle += (2.0 * PI).toFloat()

                if (abs(relAngle) < fov * 0.65f && dist < 6.4f) {
                    val screenX = (0.5f + relAngle / fov) * w
                    val colIdx = ((screenX / w) * rayCount).toInt().coerceIn(0, rayCount - 1)
                    if (dist < zBuffer[colIdx]) {
                        val spriteH = (h * 0.88f / dist).coerceAtMost(h * 1.2f)
                        val spriteW = spriteH * 0.36f
                        val topY = halfH - spriteH * 0.48f
                        val fogAlpha = (1f - (dist / 6.4f)).coerceIn(0.25f, 1f)

                        // Dark shadowy Steve silhouette (head + torso + legs)
                        val shadowCol = Color(0xFF090A0D).copy(alpha = fogAlpha)
                        val headH = spriteH * 0.24f
                        val headW = spriteW * 0.66f
                        drawRect(shadowCol, Offset(screenX - headW / 2f, topY), Size(headW, headH))
                        drawRect(shadowCol, Offset(screenX - spriteW / 2f, topY + headH), Size(spriteW, spriteH * 0.42f))
                        drawRect(shadowCol, Offset(screenX - spriteW * 0.36f, topY + headH + spriteH * 0.42f), Size(spriteW * 0.30f, spriteH * 0.34f))
                        drawRect(shadowCol, Offset(screenX + spriteW * 0.06f, topY + headH + spriteH * 0.42f), Size(spriteW * 0.30f, spriteH * 0.34f))

                        // Piercing glowing white eyes (ALWAYS bright through the fog!)
                        val eyeW = headW * 0.24f
                        val eyeH = headH * 0.16f
                        val eyeY = topY + headH * 0.42f
                        drawRect(Color.White, Offset(screenX - headW * 0.34f, eyeY), Size(eyeW, eyeH))
                        drawRect(Color.White, Offset(screenX + headW * 0.10f, eyeY), Size(eyeW, eyeH))
                    }
                }
            }

            // Classic blocky Steve first-person hand on bottom-right
            val bobY = sin(handBob) * 14f
            drawRect(
                color = Color(0xFFC59674),
                topLeft = Offset(w * 0.72f, h * 0.74f + bobY),
                size = Size(w * 0.22f, h * 0.32f)
            )
            // Classic center crosshair (+)
            drawLine(Color(0xCCFFFFFF), Offset(w / 2f - 12f, h / 2f), Offset(w / 2f + 12f, h / 2f), 2.5f)
            drawLine(Color(0xCCFFFFFF), Offset(w / 2f, h / 2f - 12f), Offset(w / 2f, h / 2f + 12f), 2.5f)
        }

        // Top HUD + Quit button
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column {
                Text("Minecraft PE 0.0.0", color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text("Drag to look · D-Pad to walk", color = Color(0xCCFFFFFF), fontFamily = FontFamily.Monospace, fontSize = 10.sp)
            }
            Text(
                "QUIT",
                color = Color.White,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .background(Color(0x88000000))
                    .border(1.dp, Color(0x88FFFFFF))
                    .clickable(onClick = onQuit)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }

        // Classic MCPE Chat Log + Classic MCPE Transparent Square D-Pad on bottom-left
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                Modifier
                    .background(Color(0x66000000))
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
                chatLines.forEach { line ->
                    Text(
                        line,
                        color = if (line.contains("Error") || line.contains("SEE")) Color(0xFFFF453A) else Color.White,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )
                }
            }

            // Authentic old MCPE D-Pad
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                McpeDpadKey("▲") { movePlayer(1f, 0f) }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    McpeDpadKey("◀") { movePlayer(0f, -1f) }
                    McpeDpadKey("▼") { movePlayer(-1f, 0f) }
                    McpeDpadKey("▶") { movePlayer(0f, 1f) }
                }
            }
        }

        // Full-screen static glitch + staring white eyes jumpscare flash!
        if (glitchFlash) {
            Box(Modifier.fillMaxSize().background(Color(0xEE000000)), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val rng = Random(System.nanoTime())
                    repeat(140) {
                        drawRect(
                            color = if (rng.nextBoolean()) Color(0x88FF0000) else Color(0x88FFFFFF),
                            topLeft = Offset(0f, rng.nextFloat() * size.height),
                            size = Size(size.width, rng.nextFloat() * 10f + 2f)
                        )
                    }
                    // Giant staring white eyes
                    val cx = size.width / 2f
                    val cy = size.height * 0.44f
                    drawRect(Color.White, Offset(cx - 95f, cy), Size(54f, 24f))
                    drawRect(Color.White, Offset(cx + 41f, cy), Size(54f, 24f))
                }
            }
        }
    }
}

@Composable
private fun McpeDpadKey(symbol: String, onPress: () -> Unit) {
    Box(
        Modifier
            .size(52.dp)
            .background(Color(0x66222222))
            .border(1.5.dp, Color(0x99FFFFFF))
            .pointerInput(Unit) {
                detectTapGestures(onPress = { onPress() })
            },
        contentAlignment = Alignment.Center
    ) {
        Text(symbol, color = Color(0xDDFFFFFF), fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

/**
 * Fake Wippix 0.0.0 Fatal System Crash screen after encountering the entity 3 times.
 */
@Composable
private fun CursedFatalCrashScreen(
    currentVersion: String,
    onRetry: () -> Unit,
    onRebootModern: () -> Unit
) {
    val view = LocalView.current
    Column(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0002))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                ":(",
                color = Color(0xFFFF3B30),
                fontFamily = FontFamily.Monospace,
                fontSize = 54.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                "WIPPIX_0.0.0_FATAL_EXCEPTION",
                color = Color.White,
                fontFamily = FontFamily.Monospace,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                "STOP CODE: ENTITY_IN_THE_FOG (ERR_422)\nProcess com.mojang.minecraftpe.000 terminated unexpectedly.\nWorld_000 has been quarantined.",
                color = Color(0xCCFFB4AB),
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 18.sp
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1F1F1F))
                    .border(1.dp, Color(0x88FFFFFF))
                    .clickable {
                        WippixHaptics.tap(view)
                        onRetry()
                    }
                    .padding(vertical = 13.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("RE-ENTER WORLD_000", color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0A84FF))
                    .clickable {
                        WippixHaptics.confirm(view)
                        onRebootModern()
                    }
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("REBOOT TO WIPPIX $currentVersion", color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
