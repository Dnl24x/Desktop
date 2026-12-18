package com.wippix.launcher

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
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
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlin.math.cos
import kotlin.math.sin

private const val TOTAL_SETUP_STEPS = 7

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Flagship Fullscreen Liquid Glass Setup Wizard for Wippix Launcher 0.9.17.2+.
 *
 * Preserves the exact SetupWizardOverlay signature expected by MainActivity.kt while delivering:
 * 1. Welcome & Beta/WIP Hero with animated glowing glass emblem
 * 2. Mandatory Terms, Independent Disclaimer & 100% Local Privacy Agreement
 * 3. Optional Discord OAuth2 Sign-In with live "Wippix Desktop" server role card
 * 4. Interactive Backdrop / Wallpaper picker with live glass preview
 * 5. Live-reactive Appearance, Dynamic Island & 120fps Lite Glass tuner
 * 6. Dedicated App Icon Style step with visual squircle vs system preview
 * 7. Full-bleed animated cursive "hello" finale with swipe-up & tap entry
 */
@Composable
internal fun SetupWizardOverlay(
    version: String,
    onPickWallpaper: () -> Unit,
    onChooseBuiltinWallpaper: () -> Unit,
    onKeepCurrentWallpaper: () -> Unit,
    onFinished: (String, String, Boolean) -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val settingsPrefs = remember(context) {
        context.getSharedPreferences("wippix_settings", Context.MODE_PRIVATE)
    }

    // Enter true fullscreen immersive mode safely across all OEM Android ROMs
    DisposableEffect(view) {
        val controller = runCatching {
            val window = context.findActivity()?.window
            if (window != null) WindowCompat.getInsetsController(window, view) else null
        }.getOrNull()

        runCatching {
            controller?.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        }

        onDispose {
            runCatching {
                controller?.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    var step by remember { mutableIntStateOf(0) }
    var termsAccepted by remember {
        mutableStateOf(settingsPrefs.getBoolean("terms_accepted", false))
    }
    var wallpaperChoice by remember { mutableStateOf("Built-in · Pearl") }
    var iconChoice by remember { mutableStateOf("Wippix iOS-inspired appearance") }
    var themeChoice by remember { mutableStateOf("Light") }
    var islandEnabled by remember { mutableStateOf(true) }
    var performanceLiteMode by remember {
        mutableStateOf(settingsPrefs.getBoolean("lite_performance_mode", false))
    }
    var finishTriggered by remember { mutableStateOf(false) }

    val discordState by DiscordAuthManager.state.collectAsState()

    LaunchedEffect(Unit) {
        runCatching { DiscordAuthManager.loadCachedProfile(context) }
        runCatching { onChooseBuiltinWallpaper() }
    }

    val canAdvance = when (step) {
        1 -> termsAccepted
        else -> true
    }

    val stepTitle = when (step) {
        0 -> "WELCOME"
        1 -> "PRIVACY"
        2 -> "COMMUNITY"
        3 -> "BACKDROP"
        4 -> "APPEARANCE"
        5 -> "ICONS"
        else -> "READY"
    }

    // Root fullscreen box with full touch consumption so home/widgets behind cannot be tapped
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF04070F))
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = {}
            )
    ) {
        // Lightweight GPU-friendly animated aurora mesh background
        SetupAmbientBackdrop(step = step)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar: Brand + Version + Step indicator pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF56CCF2), Color(0xFF2F80ED), Color(0xFF8E54E9))
                                )
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "W",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                    Column {
                        Text(
                            text = "WIPPIX LAUNCHER",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.6.sp
                        )
                        Text(
                            text = "Beta $version · $stepTitle",
                            color = Color(0xFF8BE9FD).copy(alpha = 0.9f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.09f))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "${step + 1} / $TOTAL_SETUP_STEPS",
                        color = Color.White.copy(alpha = 0.88f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Animated segmented progress bar with active glow highlight
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                repeat(TOTAL_SETUP_STEPS) { index ->
                    val active = index <= step
                    val isCurrent = index == step
                    val pillColor by animateColorAsState(
                        targetValue = when {
                            isCurrent -> Color(0xFF66D1FF)
                            active -> Color.White.copy(alpha = 0.78f)
                            else -> Color.White.copy(alpha = 0.14f)
                        },
                        animationSpec = tween(260),
                        label = "setupProgressColor"
                    )
                    val pillWeight by animateFloatAsState(
                        targetValue = if (isCurrent) 1.65f else 1f,
                        animationSpec = spring(dampingRatio = 0.75f, stiffness = 420f),
                        label = "setupProgressWeight"
                    )
                    Box(
                        modifier = Modifier
                            .weight(pillWeight)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(pillColor)
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Main animated step content
            AnimatedContent(
                targetState = step,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                transitionSpec = {
                    val forward = targetState > initialState
                    val slideIn = slideInHorizontally(
                        animationSpec = WippixSprings.setupPage(),
                        initialOffsetX = { fullWidth -> if (forward) fullWidth / 3 else -fullWidth / 3 }
                    ) + fadeIn(tween(240)) + scaleIn(
                        initialScale = 0.96f,
                        animationSpec = WippixSprings.setupPage()
                    )
                    val slideOut = slideOutHorizontally(
                        animationSpec = WippixSprings.setupPage(),
                        targetOffsetX = { fullWidth -> if (forward) -fullWidth / 3 else fullWidth / 3 }
                    ) + fadeOut(tween(180)) + scaleOut(
                        targetScale = 0.96f,
                        animationSpec = tween(180)
                    )
                    (slideIn togetherWith slideOut).using(SizeTransform(clip = false))
                },
                label = "setupStepTransition"
            ) { currentStep ->
                when (currentStep) {
                    0 -> SetupWelcomeBetaPage(version = version)
                    1 -> SetupTermsPrivacyPage(
                        accepted = termsAccepted,
                        onAcceptedChange = {
                            WippixHaptics.tick(view)
                            termsAccepted = it
                        }
                    )
                    2 -> SetupDiscordPage(
                        discordState = discordState,
                        onSignInClick = {
                            WippixHaptics.tap(view)
                            runCatching { DiscordAuthManager.startSignIn(context) }
                        },
                        onSignOutClick = {
                            WippixHaptics.tick(view)
                            runCatching { DiscordAuthManager.signOut(context) }
                        },
                        onRefreshRoleClick = {
                            WippixHaptics.tick(view)
                            runCatching { DiscordAuthManager.refreshRole(context) }
                        }
                    )
                    3 -> SetupWallpaperPage(
                        wallpaperChoice = wallpaperChoice,
                        onWallpaperChoice = {
                            WippixHaptics.tick(view)
                            wallpaperChoice = it
                        },
                        onPickWallpaper = { runCatching { onPickWallpaper() } },
                        onChooseBuiltinWallpaper = { runCatching { onChooseBuiltinWallpaper() } },
                        onKeepCurrentWallpaper = { runCatching { onKeepCurrentWallpaper() } }
                    )
                    4 -> SetupPreferencesPage(
                        themeChoice = themeChoice,
                        onThemeChoice = {
                            WippixHaptics.tick(view)
                            themeChoice = it
                        },
                        islandEnabled = islandEnabled,
                        onIslandEnabled = {
                            WippixHaptics.tick(view)
                            islandEnabled = it
                        },
                        performanceLiteMode = performanceLiteMode,
                        onPerformanceLiteMode = { enabled ->
                            WippixHaptics.tick(view)
                            performanceLiteMode = enabled
                            settingsPrefs.edit().putBoolean("lite_performance_mode", enabled).apply()
                        }
                    )
                    5 -> SetupIconsPage(
                        iconChoice = iconChoice,
                        onIconChoice = {
                            WippixHaptics.tick(view)
                            iconChoice = it
                        }
                    )
                    else -> SetupHelloFinalePage(
                        version = version,
                        themeChoice = themeChoice,
                        islandEnabled = islandEnabled,
                        performanceLiteMode = performanceLiteMode,
                        discordSignedIn = discordState.isSignedIn,
                        onBack = {
                            WippixHaptics.tick(view)
                            step = TOTAL_SETUP_STEPS - 2
                        },
                        onFinish = {
                            if (!finishTriggered) {
                                finishTriggered = true
                                WippixHaptics.confirm(view)
                                settingsPrefs.edit()
                                    .putBoolean("terms_accepted", true)
                                    .putString("terms_accepted_version", version)
                                    .putBoolean("lite_performance_mode", performanceLiteMode)
                                    .apply()
                                runCatching {
                                    onFinished(iconChoice, themeChoice, islandEnabled)
                                }
                            }
                        }
                    )
                }
            }

            // Bottom navigation bar for steps 0..5
            if (step < TOTAL_SETUP_STEPS - 1) {
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (step > 0) {
                        SetupGlassPillAction(label = "Back") {
                            WippixHaptics.tick(view)
                            step -= 1
                        }
                    } else {
                        Spacer(modifier = Modifier.width(68.dp))
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (step == 2 && !discordState.isSignedIn) {
                            SetupTextAction(label = "Skip") {
                                WippixHaptics.tick(view)
                                step += 1
                            }
                        }

                        val buttonAlpha by animateFloatAsState(
                            targetValue = if (canAdvance) 1f else 0.38f,
                            animationSpec = tween(220),
                            label = "continueAlpha"
                        )
                        Box(
                            modifier = Modifier
                                .alpha(buttonAlpha)
                                .clip(RoundedCornerShape(24.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        if (canAdvance) {
                                            listOf(Color(0xFF4FACFE), Color(0xFF00F2FE))
                                        } else {
                                            listOf(
                                                Color.White.copy(alpha = 0.16f),
                                                Color.White.copy(alpha = 0.10f)
                                            )
                                        }
                                    )
                                )
                                .border(
                                    1.dp,
                                    Color.White.copy(alpha = if (canAdvance) 0.55f else 0.14f),
                                    RoundedCornerShape(24.dp)
                                )
                                .clickable(enabled = canAdvance) {
                                    WippixHaptics.tap(view)
                                    if (step == 1) {
                                        settingsPrefs.edit()
                                            .putBoolean("terms_accepted", true)
                                            .putString("terms_accepted_version", version)
                                            .apply()
                                    }
                                    step += 1
                                }
                                .padding(horizontal = 28.dp, vertical = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = when (step) {
                                    0 -> "Begin Setup"
                                    1 -> "Accept & Continue"
                                    5 -> "Finish Setup"
                                    else -> "Continue"
                                },
                                color = if (canAdvance) Color(0xFF03111E) else Color.White.copy(alpha = 0.65f),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupAmbientBackdrop(step: Int) {
    val infinite = rememberInfiniteTransition(label = "setupAurora")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 14000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "auroraPhase"
    )

    val accentA by animateColorAsState(
        targetValue = when (step) {
            0 -> Color(0xFF1E88E5)
            1 -> Color(0xFF00B894)
            2 -> Color(0xFF5865F2) // Discord Blurple
            3 -> Color(0xFF00C9FF)
            4 -> Color(0xFF8E54E9)
            5 -> Color(0xFF3A86FF)
            else -> Color(0xFF4FACFE)
        },
        animationSpec = tween(600),
        label = "auroraAccentA"
    )
    val accentB by animateColorAsState(
        targetValue = when (step) {
            0 -> Color(0xFF7B2CBF)
            1 -> Color(0xFF0984E3)
            2 -> Color(0xFF9B5DE5)
            3 -> Color(0xFF92FE9D)
            4 -> Color(0xFFFF6B9D)
            5 -> Color(0xFF00F5D4)
            else -> Color(0xFF00F2FE)
        },
        animationSpec = tween(600),
        label = "auroraAccentB"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        drawRect(
            brush = Brush.verticalGradient(
                listOf(Color(0xFF050914), Color(0xFF0A1324), Color(0xFF04070F))
            )
        )

        val orb1 = Offset(
            x = w * (0.24f + 0.12f * cos(phase)),
            y = h * (0.16f + 0.06f * sin(phase))
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accentA.copy(alpha = 0.34f), Color.Transparent),
                center = orb1,
                radius = w * 0.88f
            ),
            radius = w * 0.88f,
            center = orb1
        )

        val orb2 = Offset(
            x = w * (0.80f + 0.10f * sin(phase)),
            y = h * (0.82f + 0.06f * cos(phase))
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accentB.copy(alpha = 0.28f), Color.Transparent),
                center = orb2,
                radius = w * 0.92f
            ),
            radius = w * 0.92f,
            center = orb2
        )
    }
}

@Composable
private fun SetupWelcomeBetaPage(version: String) {
    val infinite = rememberInfiniteTransition(label = "welcomePulse")
    val haloScale by infinite.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "haloScale"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start
    ) {
        // Glowing animated Liquid Glass emblem
        Box(
            modifier = Modifier.size(92.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(92.dp)
                    .graphicsLayer {
                        scaleX = haloScale
                        scaleY = haloScale
                    }
                    .clip(RoundedCornerShape(30.dp))
                    .background(
                        Brush.radialGradient(
                            listOf(
                                Color(0xFF4FACFE).copy(alpha = 0.42f),
                                Color(0xFF9B5DE5).copy(alpha = 0.16f),
                                Color.Transparent
                            )
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF56CCF2), Color(0xFF2F80ED), Color(0xFF9B5DE5))
                        )
                    )
                    .border(1.5.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(24.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "W",
                    color = Color.White,
                    fontSize = 40.sp,
                    fontWeight = FontWeight.Black
                )
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        Text(
            text = "Liquid Glass,\nreimagined for Android.",
            color = Color.White,
            fontSize = 31.sp,
            lineHeight = 37.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = "Welcome to Wippix Launcher $version. In the next minute, you'll set up your privacy, Discord badge, backdrop, and 120fps glass engine.",
            color = Color.White.copy(alpha = 0.74f),
            fontSize = 15.sp,
            lineHeight = 22.sp
        )

        Spacer(modifier = Modifier.height(18.dp))

        // Feature highlight chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SetupFeatureChip(
                icon = Icons.Rounded.AutoAwesome,
                label = "Liquid Glass",
                tint = Color(0xFF66D1FF),
                modifier = Modifier.weight(1f)
            )
            SetupFeatureChip(
                icon = Icons.Rounded.Speed,
                label = "120fps Ready",
                tint = Color(0xFF63E6BE),
                modifier = Modifier.weight(1f)
            )
            SetupFeatureChip(
                icon = Icons.Rounded.Security,
                label = "100% Local",
                tint = Color(0xFFD0BFFF),
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Prominent Work-in-Progress / Beta Notice Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFFFFB703).copy(alpha = 0.12f))
                .border(1.dp, Color(0xFFFFD166).copy(alpha = 0.42f), RoundedCornerShape(22.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFFD166).copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = "Beta Notice",
                        tint = Color(0xFFFFD166),
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column {
                    Text(
                        text = "Work in Progress · Active Beta",
                        color = Color(0xFFFFE599),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Build $version",
                        color = Color(0xFFFFD166).copy(alpha = 0.78f),
                        fontSize = 11.sp
                    )
                }
            }
            Text(
                text = "Wippix Launcher is under active development. Occasional bugs or evolving animations may appear while we polish stability. Share feedback anytime in the Wippix Desktop Discord server.",
                color = Color.White.copy(alpha = 0.84f),
                fontSize = 13.sp,
                lineHeight = 19.sp
            )
        }
    }
}

@Composable
private fun SetupFeatureChip(
    icon: ImageVector,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.07f))
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
            .padding(vertical = 11.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.9f),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

@Composable
private fun SetupTermsPrivacyPage(
    accepted: Boolean,
    onAcceptedChange: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Terms & 100% Privacy",
                color = Color.White,
                fontSize = 27.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Zero tracking, zero ads. Review and accept to continue.",
                color = Color.White.copy(alpha = 0.70f),
                fontSize = 14.sp
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Color.White.copy(alpha = 0.06f))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(24.dp))
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            TermsBlock(
                icon = Icons.Rounded.Gavel,
                tint = Color(0xFF74C0FC),
                title = "Independent Project · Not Affiliated with Apple",
                body = "Wippix Launcher is an independent, fan-made Android launcher built by its creator (Daniel / Dnl24x). It is NOT affiliated with, endorsed by, sponsored by, or connected to Apple Inc. in any way. All product names, designs, and trademarks (including iOS, Apple, and Dynamic Island) belong to their respective owners."
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Color.White.copy(alpha = 0.08f))
            )
            TermsBlock(
                icon = Icons.Rounded.Security,
                tint = Color(0xFF63E6BE),
                title = "100% Local Privacy Guarantee",
                body = "Your privacy belongs completely to you. Wippix Launcher collects zero telemetry, zero analytics, zero ads, and does not track your apps, usage, or files. Everything stays locally on your device. If you choose to sign in with Discord, it only fetches your Discord username and Wippix Desktop server role when you ask."
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Color.White.copy(alpha = 0.08f))
            )
            TermsBlock(
                icon = Icons.Rounded.AutoAwesome,
                tint = Color(0xFFD0BFFF),
                title = "Your Device, Your Control (Provided As-Is)",
                body = "The creator only built and published this launcher and has zero control over how you configure, customize, or use it on your device. Use it however you want at your own discretion. Because this is beta software provided \"as-is\" without warranty, you accept full responsibility for using it on your device."
            )
        }

        // Acceptance checkbox row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(
                    if (accepted) Color(0xFF00B894).copy(alpha = 0.18f)
                    else Color.White.copy(alpha = 0.07f)
                )
                .border(
                    1.2.dp,
                    if (accepted) Color(0xFF63E6BE).copy(alpha = 0.65f)
                    else Color.White.copy(alpha = 0.16f),
                    RoundedCornerShape(20.dp)
                )
                .clickable { onAcceptedChange(!accepted) }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = accepted,
                onCheckedChange = onAcceptedChange,
                colors = CheckboxDefaults.colors(
                    checkedColor = Color(0xFF00D2A0),
                    uncheckedColor = Color.White.copy(alpha = 0.55f),
                    checkmarkColor = Color(0xFF041410)
                )
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "I understand this is an independent beta project, accept the Terms & Privacy Notice, and agree to use Wippix Launcher at my own discretion.",
                color = Color.White.copy(alpha = 0.94f),
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
        }
    }
}

@Composable
private fun TermsBlock(
    icon: ImageVector,
    tint: Color,
    title: String,
    body: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = title,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = body,
            color = Color.White.copy(alpha = 0.78f),
            fontSize = 13.sp,
            lineHeight = 19.sp
        )
    }
}

@Composable
private fun SetupDiscordPage(
    discordState: DiscordAuthState,
    onSignInClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onRefreshRoleClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Connect Discord",
                color = Color.White,
                fontSize = 27.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Sync your profile and display your live community role from the Wippix Desktop server. Completely optional — you can also sign in later from Settings.",
                color = Color.White.copy(alpha = 0.74f),
                fontSize = 14.sp,
                lineHeight = 20.sp
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF5865F2).copy(alpha = 0.22f),
                            Color(0xFF5865F2).copy(alpha = 0.09f)
                        )
                    )
                )
                .border(1.dp, Color(0xFF7289DA).copy(alpha = 0.45f), RoundedCornerShape(24.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF5865F2), Color(0xFF7B68EE))
                            )
                        )
                        .border(1.5.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (discordState.isSignedIn && discordState.username.isNotBlank()) {
                        Text(
                            text = discordState.username.first().uppercase(),
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Forum,
                            contentDescription = "Discord",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (discordState.isSignedIn) discordState.displayName else "Wippix Desktop Server",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (discordState.isSignedIn) {
                            "@${discordState.username}"
                        } else {
                            "Show your verified role badge in Wippix"
                        },
                        color = Color.White.copy(alpha = 0.74f),
                        fontSize = 13.sp
                    )
                }
            }

            if (discordState.isLoading) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = Color(0xFF99AAB5)
                    )
                    Text(
                        text = "Verifying Wippix Desktop server role...",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 13.sp
                    )
                }
            } else if (discordState.isSignedIn) {
                val roleTint = Color(discordState.roleColorArgb)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(roleTint.copy(alpha = 0.18f))
                        .border(1.dp, roleTint.copy(alpha = 0.58f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = null,
                            tint = roleTint,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "WIPPIX DESKTOP ROLE",
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                            Text(
                                text = discordState.roleName,
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f))
                            .clickable(onClick = onRefreshRoleClick),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh Role",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                SetupTextAction(label = "Sign out of Discord", onClick = onSignOutClick)
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF5865F2), Color(0xFF7289DA))
                            )
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(18.dp))
                        .clickable(onClick = onSignInClick)
                        .padding(vertical = 15.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Sign in with Discord",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (discordState.statusMessage.isNotBlank()) {
                Text(
                    text = discordState.statusMessage,
                    color = if (discordState.isError) Color(0xFFFF8A80) else Color(0xFF63E6BE),
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
        }

        // Subtle privacy reassurance card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Color.White.copy(alpha = 0.05f))
                .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(18.dp))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = Color(0xFF63E6BE),
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "Read-only OAuth2. Wippix never posts messages or reads your DMs.",
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        }
    }
}

@Composable
private fun SetupWallpaperPage(
    wallpaperChoice: String,
    onWallpaperChoice: (String) -> Unit,
    onPickWallpaper: () -> Unit,
    onChooseBuiltinWallpaper: () -> Unit,
    onKeepCurrentWallpaper: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Choose your backdrop",
                color = Color.White,
                fontSize = 27.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Liquid Glass adapts its lighting and reflections to your wallpaper.",
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 14.sp
            )
        }

        // Dynamic live preview card that morphs based on selection
        val previewColors = when (wallpaperChoice) {
            "Keep Current Wallpaper" -> listOf(Color(0xFF1D2B44), Color(0xFF2D4363), Color(0xFF3E5C76))
            "Gallery Photos" -> listOf(Color(0xFF2D1B4E), Color(0xFF6B2D5C), Color(0xFFE07A5F))
            else -> listOf(Color(0xFF0E2954), Color(0xFF1F6E8C), Color(0xFF56CCF2))
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .clip(RoundedCornerShape(24.dp))
                .border(1.2.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(24.dp))
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(Brush.linearGradient(previewColors))
                val wave = Path().apply {
                    moveTo(0f, size.height * 0.66f)
                    cubicTo(
                        size.width * 0.28f, size.height * 0.30f,
                        size.width * 0.65f, size.height * 0.96f,
                        size.width, size.height * 0.42f
                    )
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(
                    path = wave,
                    brush = Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.04f))
                    )
                )
            }

            // Mini lock-style clock & glass dock preview inside backdrop card
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "9:41",
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.34f))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "LIVE PREVIEW",
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.18f))
                        .border(1.dp, Color.White.copy(alpha = 0.32f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = when (wallpaperChoice) {
                            "Gallery Photos" -> Icons.Rounded.PhotoLibrary
                            "Keep Current Wallpaper" -> Icons.Rounded.Smartphone
                            else -> Icons.Rounded.Image
                        },
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = wallpaperChoice.uppercase(),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp
                    )
                }
            }
        }

        SetupOptionCard(
            title = "Wippix Pearl",
            subtitle = "Built-in signature Liquid Glass wallpaper",
            selected = wallpaperChoice == "Built-in · Pearl",
            onClick = {
                onWallpaperChoice("Built-in · Pearl")
                onChooseBuiltinWallpaper()
            }
        )
        SetupOptionCard(
            title = "Keep current wallpaper",
            subtitle = "Stay with your existing Android wallpaper",
            selected = wallpaperChoice == "Keep Current Wallpaper",
            onClick = {
                onWallpaperChoice("Keep Current Wallpaper")
                onKeepCurrentWallpaper()
            }
        )
        SetupOptionCard(
            title = "Choose from Photos",
            subtitle = "Pick any image from your gallery",
            selected = wallpaperChoice == "Gallery Photos",
            onClick = {
                onWallpaperChoice("Gallery Photos")
                onPickWallpaper()
            }
        )
    }
}

@Composable
private fun SetupPreferencesPage(
    themeChoice: String,
    onThemeChoice: (String) -> Unit,
    islandEnabled: Boolean,
    onIslandEnabled: (Boolean) -> Unit,
    performanceLiteMode: Boolean,
    onPerformanceLiteMode: (Boolean) -> Unit
) {
    val isDarkPreview = themeChoice == "Dark"
    val previewCardBg by animateColorAsState(
        targetValue = if (isDarkPreview) Color(0xFF0E1420) else Color(0xFFEAF3FF),
        animationSpec = tween(260),
        label = "previewThemeBg"
    )
    val previewGlassBg by animateColorAsState(
        targetValue = if (isDarkPreview) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.74f),
        animationSpec = tween(260),
        label = "previewGlassBg"
    )
    val previewTextColor by animateColorAsState(
        targetValue = if (isDarkPreview) Color.White else Color(0xFF0A1424),
        animationSpec = tween(260),
        label = "previewTextColor"
    )
    val islandWidth by animateDpAsState(
        targetValue = if (islandEnabled) 96.dp else 22.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "islandPreviewWidth"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Appearance & Speed",
                color = Color.White,
                fontSize = 27.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Fine-tune glass styling, Dynamic Island, and frame rate.",
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 14.sp
            )
        }

        // Live interactive Home Screen mini preview
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(previewCardBg)
                .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(22.dp))
                .padding(12.dp)
        ) {
            // Dynamic Island pill at top center
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .width(islandWidth)
                    .height(18.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF080A0F)),
                contentAlignment = Alignment.Center
            ) {
                if (islandEnabled) {
                    Text(
                        text = "Now Playing",
                        color = Color(0xFF66D1FF),
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Mini glass widget + dock preview
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(previewGlassBg)
                    .border(
                        1.dp,
                        if (isDarkPreview) Color.White.copy(alpha = 0.16f) else Color.White,
                        RoundedCornerShape(16.dp)
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "$themeChoice Glass",
                        color = previewTextColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (performanceLiteMode) "120fps Lite Engine · Max Speed" else "Full Liquid Glass Refraction",
                        color = previewTextColor.copy(alpha = 0.70f),
                        fontSize = 11.sp
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(Color(0xFF4FACFE), Color(0xFF34C759), Color(0xFFFF9F0A)).forEach { dotColor ->
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(dotColor)
                        )
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Palette,
                    contentDescription = null,
                    tint = Color(0xFF66D1FF),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "APPEARANCE",
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("System", "Light", "Dark").forEach { option ->
                    SetupSegment(
                        label = option,
                        selected = themeChoice == option,
                        modifier = Modifier.weight(1f),
                        onClick = { onThemeChoice(option) }
                    )
                }
            }
        }

        SetupToggleRow(
            title = "Dynamic Island",
            subtitle = "Live pill for media, timers, and notifications",
            checked = islandEnabled,
            onCheckedChange = onIslandEnabled
        )

        SetupToggleRow(
            title = "Ultra-Smooth 120fps Lite Glass",
            subtitle = "Reduces heavy real-time refraction shaders to eliminate lag on mid-range GPUs",
            checked = performanceLiteMode,
            onCheckedChange = onPerformanceLiteMode,
            accentIcon = Icons.Rounded.Speed
        )

        // iOS 27 & CometOS Flagship Controls (persisted live into wippix_settings)
        val setupContext = androidx.compose.ui.platform.LocalContext.current
        val setupPrefs = remember(setupContext) {
            setupContext.getSharedPreferences("wippix_settings", Context.MODE_PRIVATE)
        }
        var parallaxEnabled by remember { mutableStateOf(setupPrefs.getBoolean("parallax_motion_enabled", true)) }
        var parallaxDepth by remember { mutableFloatStateOf(setupPrefs.getFloat("parallax_strength", 1.0f).coerceIn(0.2f, 2.0f)) }
        var glassIntensity by remember { mutableFloatStateOf(setupPrefs.getFloat("glass_opacity", 0.72f).coerceIn(0.35f, 1.0f)) }
        var standbyCharging by remember { mutableStateOf(setupPrefs.getBoolean("lock_standby_charging_enabled", true)) }
        var stretchedClock by remember { mutableStateOf(setupPrefs.getFloat("lock_clock_height", 1.38f) > 1.15f) }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(20.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("LIQUID GLASS INTENSITY", color = Color.White.copy(alpha = 0.68f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                Text("${(glassIntensity * 100).toInt()}%", color = Color(0xFF66D1FF), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            IOS27LiquidSlider(
                value = glassIntensity,
                onValueChange = {
                    glassIntensity = it
                    setupPrefs.edit().putFloat("glass_opacity", it).apply()
                },
                valueRange = 0.35f..1.0f,
                accentColor = Color(0xFF0A84FF),
                darkTrack = true
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("PARALLAX PERSPECTIVE DEPTH", color = Color.White.copy(alpha = 0.68f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                Text("${(parallaxDepth * 100).toInt()}%", color = Color(0xFF66D1FF), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            IOS27LiquidSlider(
                value = parallaxDepth,
                onValueChange = {
                    parallaxDepth = it
                    setupPrefs.edit().putFloat("parallax_strength", it).apply()
                },
                valueRange = 0.2f..2.0f,
                accentColor = Color(0xFF34C759),
                darkTrack = true
            )
        }

        SetupToggleRow(
            title = "Home Perspective Motion",
            subtitle = "iPhone-style wallpaper & icon parallax when you tilt your phone",
            checked = parallaxEnabled,
            onCheckedChange = {
                parallaxEnabled = it
                setupPrefs.edit().putBoolean("parallax_motion_enabled", it).apply()
            }
        )

        SetupToggleRow(
            title = "iOS 27 Stretched Lock Clock",
            subtitle = "Tall, glass-styled Lock Screen numerals (long-press Lock Screen to customize)",
            checked = stretchedClock,
            onCheckedChange = {
                stretchedClock = it
                setupPrefs.edit().putFloat("lock_clock_height", if (it) 1.42f else 1.0f).apply()
            }
        )

        SetupToggleRow(
            title = "StandBy OLED Charging Screen",
            subtitle = "Pure black CometOS / iOS charging screen with glowing clock & green battery ring",
            checked = standbyCharging,
            onCheckedChange = {
                standbyCharging = it
                setupPrefs.edit().putBoolean("lock_standby_charging_enabled", it).apply()
            }
        )
    }
}

@Composable
private fun SetupIconsPage(
    iconChoice: String,
    onIconChoice: (String) -> Unit
) {
    val isWippixIcons = iconChoice == "Wippix iOS-inspired appearance"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "App Icon Style",
                color = Color.White,
                fontSize = 27.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Pick unified Wippix glass squircles or stick with your standard Android icons.",
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 14.sp
            )
        }

        // Visual Icon Grid Preview
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Color.White.copy(alpha = 0.07f))
                .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(24.dp))
                .padding(vertical = 22.dp, horizontal = 18.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val iconShape = if (isWippixIcons) RoundedCornerShape(16.dp) else CircleShape
            val swatches = listOf(
                listOf(Color(0xFF4FACFE), Color(0xFF00F2FE)),
                listOf(Color(0xFF34C759), Color(0xFF00B894)),
                listOf(Color(0xFFFF6B6B), Color(0xFFFF9F43)),
                listOf(Color(0xFF8E54E9), Color(0xFF4776E6))
            )
            swatches.forEach { grad ->
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(iconShape)
                        .background(Brush.linearGradient(grad))
                        .border(
                            width = if (isWippixIcons) 1.5.dp else 0.5.dp,
                            color = Color.White.copy(alpha = if (isWippixIcons) 0.45f else 0.18f),
                            shape = iconShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Apps,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.92f),
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }

        SetupOptionCard(
            title = "Wippix iOS-inspired appearance",
            subtitle = "Unified squircle glass icon set with specular edges",
            selected = isWippixIcons,
            onClick = { onIconChoice("Wippix iOS-inspired appearance") }
        )
        SetupOptionCard(
            title = "Keep current app icons",
            subtitle = "Use your standard Android app icons",
            selected = iconChoice == "Keep Current Icons",
            onClick = { onIconChoice("Keep Current Icons") }
        )
    }
}

@Composable
private fun SetupHelloFinalePage(
    version: String,
    themeChoice: String,
    islandEnabled: Boolean,
    performanceLiteMode: Boolean,
    discordSignedIn: Boolean,
    onBack: () -> Unit,
    onFinish: () -> Unit
) {
    val density = LocalDensity.current
    var dragDistance by remember { mutableFloatStateOf(0f) }

    val infinite = rememberInfiniteTransition(label = "swipeHint")
    val bounceY by infinite.animateFloat(
        initialValue = 0f,
        targetValue = -6f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "swipeHintBounce"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = { dragDistance = 0f },
                    onDragCancel = { dragDistance = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        dragDistance += dragAmount
                        val thresholdPx = with(density) { -52.dp.toPx() }
                        if (dragDistance < thresholdPx) {
                            dragDistance = 0f
                            onFinish()
                        }
                    }
                )
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top summary pills showing what's configured
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                val summary = buildString {
                    append("$themeChoice Glass")
                    if (islandEnabled) append(" · Island")
                    if (performanceLiteMode) append(" · 120fps")
                    if (discordSignedIn) append(" · Discord")
                }
                Text(
                    text = summary,
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Full-bleed centerpiece cursive "hello"
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            DrawnHello(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
            )
            Text(
                text = "Welcome to Wippix $version.",
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Everything is configured and ready to fly.",
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 14.sp
            )
        }

        // Bottom primary CTA + swipe up cue
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF4FACFE), Color(0xFF00F2FE))
                        )
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.58f), RoundedCornerShape(26.dp))
                    .clickable(onClick = onFinish)
                    .padding(vertical = 17.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Enter Wippix Home",
                    color = Color(0xFF03111E),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SetupTextAction(label = "Back", onClick = onBack)

                Row(
                    modifier = Modifier.offset(y = bounceY.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.62f),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Swipe up to open Home",
                        color = Color.White.copy(alpha = 0.62f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Spacer(modifier = Modifier.width(56.dp))
            }
        }
    }
}

@Composable
private fun DrawnHello(modifier: Modifier = Modifier) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 2100, easing = FastOutSlowInEasing)
        )
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val fullPath = Path().apply {
            // Smooth cursive "hello" vector ribbon
            moveTo(w * 0.12f, h * 0.72f)
            cubicTo(w * 0.16f, h * 0.22f, w * 0.22f, h * 0.16f, w * 0.21f, h * 0.72f)
            cubicTo(w * 0.23f, h * 0.44f, w * 0.30f, h * 0.44f, w * 0.31f, h * 0.72f)
            // e
            cubicTo(w * 0.35f, h * 0.72f, w * 0.42f, h * 0.46f, w * 0.38f, h * 0.46f)
            cubicTo(w * 0.34f, h * 0.46f, w * 0.35f, h * 0.74f, w * 0.44f, h * 0.72f)
            // l
            cubicTo(w * 0.49f, h * 0.68f, w * 0.54f, h * 0.18f, w * 0.51f, h * 0.18f)
            cubicTo(w * 0.48f, h * 0.18f, w * 0.49f, h * 0.74f, w * 0.57f, h * 0.72f)
            // l
            cubicTo(w * 0.62f, h * 0.68f, w * 0.67f, h * 0.18f, w * 0.64f, h * 0.18f)
            cubicTo(w * 0.61f, h * 0.18f, w * 0.62f, h * 0.74f, w * 0.70f, h * 0.72f)
            // o
            cubicTo(w * 0.76f, h * 0.72f, w * 0.85f, h * 0.48f, w * 0.79f, h * 0.46f)
            cubicTo(w * 0.73f, h * 0.44f, w * 0.74f, h * 0.74f, w * 0.88f, h * 0.65f)
        }

        val measure = PathMeasure()
        measure.setPath(fullPath, false)
        val segment = Path()
        measure.getSegment(0f, measure.length * progress.value, segment, true)

        // Soft outer glow
        drawPath(
            path = segment,
            brush = Brush.horizontalGradient(
                listOf(Color(0xFF4FACFE).copy(alpha = 0.40f), Color(0xFF00F2FE).copy(alpha = 0.40f))
            ),
            style = Stroke(width = 20f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        // Crisp foreground ink
        drawPath(
            path = segment,
            brush = Brush.horizontalGradient(listOf(Color.White, Color(0xFFC4F5FF))),
            style = Stroke(width = 7.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
private fun SetupOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val borderColor by animateColorAsState(
        targetValue = if (selected) Color(0xFF66D1FF) else Color.White.copy(alpha = 0.14f),
        animationSpec = tween(220),
        label = "optionBorder"
    )
    val bgColor by animateColorAsState(
        targetValue = if (selected) Color(0xFF4FACFE).copy(alpha = 0.18f) else Color.White.copy(alpha = 0.06f),
        animationSpec = tween(220),
        label = "optionBg"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(bgColor)
            .border(1.2.dp, borderColor, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                color = Color.White.copy(alpha = 0.68f),
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(if (selected) Color(0xFF4FACFE) else Color.Transparent)
                .border(
                    1.5.dp,
                    if (selected) Color(0xFF4FACFE) else Color.White.copy(alpha = 0.35f),
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = Color(0xFF03111E),
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
private fun SetupSegment(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) Color.White.copy(alpha = 0.24f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.68f),
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun SetupToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    accentIcon: ImageVector? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White.copy(alpha = 0.07f))
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (accentIcon != null) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF63E6BE).copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = accentIcon,
                        contentDescription = null,
                        tint = Color(0xFF63E6BE),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    color = Color.White.copy(alpha = 0.68f),
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Color(0xFF34C759),
                uncheckedThumbColor = Color.White.copy(alpha = 0.85f),
                uncheckedTrackColor = Color.White.copy(alpha = 0.2f)
            )
        )
    }
}

@Composable
private fun SetupGlassPillAction(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White.copy(alpha = 0.09f))
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.88f),
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun SetupTextAction(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        color = Color.White.copy(alpha = 0.78f),
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    )
}
