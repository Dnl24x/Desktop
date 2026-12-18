package com.wippix.launcher

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

private sealed class WippixAIIntentCard {
    data class Weather(
        val city: String,
        val tempC: Int,
        val condition: String,
        val highC: Int,
        val lowC: Int
    ) : WippixAIIntentCard()

    data class Battery(
        val percent: Int,
        val charging: Boolean
    ) : WippixAIIntentCard()

    data class LaunchApp(
        val app: LauncherApp
    ) : WippixAIIntentCard()
}

private data class WippixAIResult(
    val headline: String,
    val intentCard: WippixAIIntentCard? = null
)

/**
 * iOS 27 Siri-inspired Wippix AI overlay:
 * - State 1: Obsidian-to-Liquid-Glass top pill emerging from the Dynamic Island with a glowing rainbow ribbon wave.
 * - State 2: Expands smoothly into a full-width obsidian-to-glass answer card with crisp white typography.
 * - State 3: Embeds rich interactive intent pills (Weather, Battery, App Launch) matching the iOS 27 Figma design.
 */
@Composable
internal fun WippixAIOverlay(
    apps: List<LauncherApp>,
    onLaunchApp: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCursed000: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val reduceMotion = LocalWippixReduceMotion.current
    var query by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<WippixAIResult?>(null) }

    fun evaluateQuery(raw: String) {
        val text = raw.trim()
        if (text.isEmpty()) return
        val lower = text.lowercase(Locale.US)
        WippixHaptics.confirm(view)

        // Secret Easter Egg trigger: Wippix 0.0.0 Cursed Edition
        if (lower == "0.0.0" || lower.contains("cursed") || lower.contains("herobrine") || lower.contains("minecraft 0.0.0")) {
            WippixHaptics.longPress(view)
            onDismiss()
            onOpenCursed000()
            return
        }

        // 1. Weather intent (reads cached live weather from Wippix prefs)
        if (lower.contains("weather") || lower.contains("temp") || lower.contains("rain") || lower.contains("forecast")) {
            val prefs = context.getSharedPreferences("wippix_settings", Context.MODE_PRIVATE)
            val city = prefs.getString("weather_location", "Chisinau").orEmpty().ifBlank { "Chisinau" }
            val temp = prefs.getInt("weather_temp", 2)
            val cond = prefs.getString("weather_condition", "Clear sky").orEmpty().ifBlank { "Clear sky" }
            result = WippixAIResult(
                headline = "It looks like $city is $cond right now at ${temp}°.",
                intentCard = WippixAIIntentCard.Weather(
                    city = city,
                    tempC = temp,
                    condition = cond,
                    highC = temp + 4,
                    lowC = temp - 3
                )
            )
            return
        }

        // 2. Battery intent
        if (lower.contains("battery") || lower.contains("charge") || lower.contains("power")) {
            val statusIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = statusIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: 80
            val scale = statusIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val pct = ((level * 100f) / scale.coerceAtLeast(1)).toInt().coerceIn(0, 100)
            val status = statusIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            result = WippixAIResult(
                headline = if (charging) "Your battery is at $pct% and charging." else "Your battery is at $pct%.",
                intentCard = WippixAIIntentCard.Battery(pct, charging)
            )
            return
        }

        // 3. Time / Date intent
        if (lower.contains("time") || lower.contains("date") || lower.contains("day")) {
            val now = Date()
            val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
            val dateStr = SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(now)
            result = WippixAIResult(
                headline = "It's $timeStr on $dateStr."
            )
            return
        }

        // 4. Settings intent
        if (lower.contains("settings") || lower.contains("wallpaper") || lower.contains("customize")) {
            result = WippixAIResult(headline = "Opening Wippix Settings for you.")
            onDismiss()
            onOpenSettings()
            return
        }

        // 5. Simple math expression (a op b)
        val mathRegex = Regex("""(-?\d+(?:\.\d+)?)\s*([+\-*/x×÷])\s*(-?\d+(?:\.\d+)?)""")
        val mathMatch = mathRegex.find(lower)
        if (mathMatch != null) {
            val a = mathMatch.groupValues[1].toDoubleOrNull()
            val op = mathMatch.groupValues[2]
            val b = mathMatch.groupValues[3].toDoubleOrNull()
            if (a != null && b != null) {
                val ans = when (op) {
                    "+" -> a + b
                    "-" -> a - b
                    "*", "x", "×" -> a * b
                    "/", "÷" -> if (b != 0.0) a / b else Double.NaN
                    else -> Double.NaN
                }
                if (!ans.isNaN()) {
                    val formatted = if (ans % 1.0 == 0.0) ans.toLong().toString() else String.format(Locale.US, "%.2f", ans)
                    result = WippixAIResult(headline = "$a $op $b = $formatted")
                    return
                }
            }
        }

        // 6. Open / Launch app intent
        val cleanedAppQuery = lower.removePrefix("open ").removePrefix("launch ").removePrefix("start ").trim()
        val matchedApp = apps.firstOrNull { it.label.equals(cleanedAppQuery, ignoreCase = true) }
            ?: apps.firstOrNull { it.label.contains(cleanedAppQuery, ignoreCase = true) }
        if (matchedApp != null && cleanedAppQuery.length >= 2) {
            result = WippixAIResult(
                headline = "Ready to open ${matchedApp.label}. Tap below to launch.",
                intentCard = WippixAIIntentCard.LaunchApp(matchedApp)
            )
            return
        }

        // 7. Helpful general fallback
        result = WippixAIResult(
            headline = "Wippix AI heard \"$text\". Try asking for Weather, Battery, Time, math (e.g. 24 * 18), or \"Open Camera\"."
        )
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x52050812))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
    ) {
        // Top iOS 27 Siri Obsidian-to-Liquid-Glass Island Card
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 6.dp, start = 14.dp, end = 14.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            val hasAnswer = result != null
            val cardShape = RoundedCornerShape(if (hasAnswer) 38.dp else 44.dp)
            Box(
                Modifier
                    .then(if (hasAnswer) Modifier.fillMaxWidth() else Modifier.width(196.dp))
                    .animateContentSize(animationSpec = WippixSprings.bouncyPop())
                    .clip(cardShape)
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color(0xFF000000),
                            0.66f to Color(0xF602040A),
                            0.88f to Color(0xA80B1020),
                            1.0f to Color(0x40FFFFFF)
                        )
                    )
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            0.0f to Color(0x38FFFFFF),
                            0.72f to Color(0x20FFFFFF),
                            1.0f to Color(0xAAFFFFFF)
                        ),
                        shape = cardShape
                    )
            ) {
                AnimatedContent(
                    targetState = result,
                    transitionSpec = {
                        (fadeIn(tween(180)) + scaleIn(initialScale = 0.94f, animationSpec = WippixSprings.bouncyPop())) togetherWith
                            (fadeOut(tween(130)) + scaleOut(targetScale = 0.96f))
                    },
                    label = "wippix-ai-state"
                ) { activeResult ->
                    if (activeResult == null) {
                        // State 1: Iconic iOS 27 Siri Rainbow Wave Pill
                        Box(
                            Modifier.fillMaxWidth().height(104.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            IOS27SiriWaveCanvas(
                                modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 10.dp),
                                reduceMotion = reduceMotion
                            )
                            Text(
                                "Wippix AI",
                                color = Color(0xCCFFFFFF),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.1.sp,
                                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)
                            )
                        }
                    } else {
                        // State 2 & 3: Expanded Answer + Rich Intent Card
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.Bottom
                                ) {
                                    Text(
                                        text = activeResult.headline,
                                        color = Color.White,
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.Normal,
                                        lineHeight = 25.sp,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    // Iconic iOS 27 Siri glowing iridescent rainbow caret (matches Figma 1:1898)
                                    Box(
                                        Modifier
                                            .padding(start = 3.dp, bottom = 3.dp)
                                            .width(2.5.dp)
                                            .height(20.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Brush.verticalGradient(
                                                    listOf(Color(0xFF38BDF8), Color(0xFF818CF8), Color(0xFFF472B6), Color(0xFFFACC15))
                                                )
                                            )
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Box(
                                    Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(Color(0x28FFFFFF))
                                        .clickable {
                                            WippixHaptics.tap(view)
                                            result = null
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Reset", tint = Color.White, modifier = Modifier.size(15.dp))
                                }
                            }

                            when (val card = activeResult.intentCard) {
                                is WippixAIIntentCard.Weather -> {
                                    // Exact vibrant iOS 27 blue Weather Intent Pill (matches Figma Info Card)
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(24.dp))
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(Color(0xFF007AFF), Color(0xFF00B4FF), Color(0xFF2ED3FF))
                                                )
                                            )
                                            .border(0.8.dp, Color(0x66FFFFFF), RoundedCornerShape(24.dp))
                                            .padding(horizontal = 18.dp, vertical = 14.dp)
                                    ) {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Text(card.city, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                                    Icon(Icons.Default.NearMe, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                                                }
                                                Text(
                                                    "${card.tempC}°",
                                                    color = Color.White,
                                                    fontSize = 40.sp,
                                                    fontWeight = FontWeight.Light,
                                                    letterSpacing = (-1.5).sp
                                                )
                                            }
                                            Column(horizontalAlignment = Alignment.End) {
                                                Icon(Icons.Default.WbSunny, contentDescription = null, tint = Color(0xFFFFD60A), modifier = Modifier.size(22.dp))
                                                Spacer(Modifier.height(6.dp))
                                                Text(card.condition, color = Color(0xF0FFFFFF), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                                Text("H:${card.highC}°  L:${card.lowC}°", color = Color(0xD8FFFFFF), fontSize = 12.sp)
                                            }
                                        }
                                    }
                                }
                                is WippixAIIntentCard.Battery -> {
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(24.dp))
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(Color(0xFF10B981), Color(0xFF059669))
                                                )
                                            )
                                            .border(0.8.dp, Color(0x66FFFFFF), RoundedCornerShape(24.dp))
                                            .padding(horizontal = 18.dp, vertical = 14.dp)
                                    ) {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Icon(Icons.Default.BatteryChargingFull, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
                                                Column {
                                                    Text("Device Battery", color = Color(0xE8FFFFFF), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                                    Text(if (card.charging) "Charging" else "On Battery", color = Color(0xCCFFFFFF), fontSize = 11.sp)
                                                }
                                            }
                                            Text("${card.percent}%", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                                is WippixAIIntentCard.LaunchApp -> {
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(22.dp))
                                            .background(Color(0x28FFFFFF))
                                            .border(0.8.dp, Color(0x55FFFFFF), RoundedCornerShape(22.dp))
                                            .clickable {
                                                WippixHaptics.confirm(view)
                                                onDismiss()
                                                onLaunchApp(card.app.packageName)
                                            }
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Image(
                                            bitmap = card.app.icon,
                                            contentDescription = card.app.label,
                                            modifier = Modifier.size(42.dp).clip(RoundedCornerShape(11.dp))
                                        )
                                        Column(Modifier.weight(1f)) {
                                            Text(card.app.label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("Tap to open", color = Color(0xBBFFFFFF), fontSize = 12.sp)
                                        }
                                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color(0xFF7DD3FC), modifier = Modifier.size(18.dp))
                                    }
                                }
                                null -> Unit
                            }
                        }
                    }
                }
            }
        }

        // Bottom floating Ask Wippix AI Liquid Glass input bar + quick chips
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 16.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Weather", "Battery", "Time", "24 * 18", "Open Camera").forEach { chip ->
                    LiquidGlassPanel(
                        modifier = Modifier.clickable {
                            query = chip
                            evaluateQuery(chip)
                        },
                        shape = CircleShape,
                        dockStyle = true,
                        cornerRadiusDp = 16f,
                        tintOverride = Color(0xFF101624),
                        tintAlphaOverride = 0.24f,
                        frostStrength = 0.24f
                    ) {
                        Text(
                            chip,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            LiquidGlassPanel(
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = CircleShape,
                dockStyle = true,
                cornerRadiusDp = 26f,
                tintOverride = Color(0xFF0E1420),
                tintAlphaOverride = 0.34f,
                frostStrength = 0.26f
            ) {
                Row(
                    Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = Color(0xFF7DD3FC),
                        modifier = Modifier.size(18.dp)
                    )
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                        cursorBrush = SolidColor(Color(0xFF38BDF8)),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { evaluateQuery(query) }),
                        decorationBox = { inner ->
                            if (query.isEmpty()) {
                                Text("Ask Wippix AI anything…", color = Color(0x99FFFFFF), fontSize = 15.sp)
                            }
                            inner()
                        }
                    )
                    Box(
                        Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(if (query.isNotBlank()) Color(0xFF0A84FF) else Color(0x28FFFFFF))
                            .clickable { evaluateQuery(query) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.ArrowUpward, contentDescription = "Send", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

/**
 * Animated iridescent iOS 27 Siri rainbow ribbon wave (cyan / blue / magenta / warm gold + white core).
 */
@Composable
private fun IOS27SiriWaveCanvas(
    modifier: Modifier = Modifier,
    reduceMotion: Boolean
) {
    val phase = if (reduceMotion) {
        0f
    } else {
        val infinite = rememberInfiniteTransition(label = "siri-wave")
        val p by infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing)),
            label = "siri-wave-phase"
        )
        p
    }

    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val cy = h * 0.50f

        fun drawRibbon(
            amp: Float,
            freq: Float,
            phaseShift: Float,
            colors: List<Color>
        ) {
            val path = Path()
            val steps = 40
            path.moveTo(0f, cy)
            for (i in 0..steps) {
                val u = i.toFloat() / steps
                val env = sin(u * PI).toFloat()
                val envSq = env * env
                val y = cy - sin(u * freq * PI + phase + phaseShift).toFloat() * amp * envSq
                path.lineTo(u * w, y)
            }
            for (i in steps downTo 0) {
                val u = i.toFloat() / steps
                val env = sin(u * PI).toFloat()
                val envSq = env * env
                val y = cy + sin(u * freq * PI - phase * 0.8 + phaseShift).toFloat() * (amp * 0.85f) * envSq
                path.lineTo(u * w, y)
            }
            path.close()
            drawPath(
                path = path,
                brush = Brush.horizontalGradient(colors),
                blendMode = BlendMode.Plus
            )
        }

        drawRibbon(
            amp = h * 0.34f,
            freq = 1.6f,
            phaseShift = 0f,
            colors = listOf(Color(0x0000D4FF), Color(0xCC2563EB), Color(0xEE38BDF8), Color(0xCCFF7A00), Color(0x00FF2E93))
        )
        drawRibbon(
            amp = h * 0.28f,
            freq = 2.1f,
            phaseShift = 1.4f,
            colors = listOf(Color(0x00EC4899), Color(0xCC8B5CF6), Color(0xEE06B6D4), Color(0xCCFACC15), Color(0x0038BDF8))
        )
        drawRibbon(
            amp = h * 0.20f,
            freq = 1.3f,
            phaseShift = 2.7f,
            colors = listOf(Color(0x00FFFFFF), Color(0xEE93C5FD), Color(0xFFFFFFFF), Color(0xEEFDE047), Color(0x00FFFFFF))
        )
    }
}
