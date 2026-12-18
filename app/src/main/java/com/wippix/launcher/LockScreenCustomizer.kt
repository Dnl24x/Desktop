package com.wippix.launcher

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.ViewAgenda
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class LockFontOption(
    val id: String,
    val label: String,
    val family: FontFamily,
    val weight: FontWeight
)

private val LOCK_FONT_OPTIONS = listOf(
    LockFontOption("Classic", "12", FontFamily.SansSerif, FontWeight.SemiBold),
    LockFontOption("Rounded", "12", FontFamily.SansSerif, FontWeight.Medium),
    LockFontOption("Stencil", "12", FontFamily.Monospace, FontWeight.ExtraBold),
    LockFontOption("Serif", "12", FontFamily.Serif, FontWeight.Bold),
    LockFontOption("Condensed", "12", FontFamily.SansSerif, FontWeight.Light)
)

private val LOCK_COLOR_SWATCHES = listOf(
    "Adaptive" to Color(0xFFE8EEF8),
    "White" to Color(0xFFFFFFFF),
    "Ice" to Color(0xFF8BE2FF),
    "Sky" to Color(0xFF9AC5FF),
    "Lavender" to Color(0xFFD5C4FF),
    "Violet" to Color(0xFFD38CFF),
    "Rose" to Color(0xFFFFA5C8),
    "Champagne" to Color(0xFFFFDCB0),
    "Mint" to Color(0xFF9EFFCC)
)

/**
 * 1:1 iOS 26 / iOS 27 Lock Screen "Font & Color" Studio.
 * - Live full-bleed Lock Screen preview with thin rounded selection frame around the clock
 * - Bottom-right curved Liquid Glass corner handle: drag vertically to stretch the clock tall (1.0x -> 2.55x)!
 * - Bottom frosted Liquid Glass "Font & Color" sheet with:
 *   - Horizontal "12" font cards
 *   - Weight / Thickness IOS27LiquidSlider
 *   - Color swatch circles (Adaptive glass orb + pastel/vibrant tints)
 *   - Opacity / Shade IOS27LiquidSlider
 *   - Bottom [ Glass | Solid ] segmented pill
 */
@Composable
internal fun LockScreenCustomizer(
    wallpaper: ImageBitmap?,
    onPickWallpaper: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val prefs = remember(context) { context.getSharedPreferences("wippix_settings", Context.MODE_PRIVATE) }

    var fontStyle by remember { mutableStateOf(prefs.getString("lock_clock_style", "Classic").orEmpty().ifBlank { "Classic" }) }
    var stretchY by remember { mutableFloatStateOf(prefs.getFloat("lock_clock_height", 1.0f).coerceIn(1.0f, 2.55f)) }
    var weightFraction by remember { mutableFloatStateOf(prefs.getFloat("lock_clock_weight", 0.42f).coerceIn(0f, 1f)) }
    var opacity by remember { mutableFloatStateOf(prefs.getFloat("lock_clock_opacity", 0.96f).coerceIn(0.18f, 1.0f)) }
    var isGlass by remember { mutableStateOf(prefs.getBoolean("lock_clock_glass", false)) }
    var isCompact by remember { mutableStateOf(prefs.getBoolean("lock_clock_compact", false)) }
    var colorArgb by remember { mutableIntStateOf(prefs.getInt("lock_clock_color_argb", Color(0xFFFFFFFF).toArgb())) }

    val dateLine = remember { SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date()) }
    val is24h = remember(context) { android.text.format.DateFormat.is24HourFormat(context) }
    val timeLine = remember(is24h) { SimpleDateFormat(if (is24h) "HH:mm" else "h:mm", Locale.getDefault()).format(Date()) }

    fun persist() {
        prefs.edit()
            .putString("lock_clock_style", fontStyle)
            .putFloat("lock_clock_height", stretchY)
            .putFloat("lock_clock_weight", weightFraction)
            .putFloat("lock_clock_opacity", opacity)
            .putBoolean("lock_clock_glass", isGlass)
            .putBoolean("lock_clock_compact", isCompact)
            .putInt("lock_clock_color_argb", colorArgb)
            .apply()
    }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0A0D14))) {
        // Full-bleed Lock Screen Wallpaper backdrop
        if (wallpaper != null) {
            Image(
                bitmap = wallpaper,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF3E1010), Color(0xFF1A0709), Color(0xFF0A0507))
                        )
                    )
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color(0x36000000),
                        0.45f to Color(0x16000000),
                        1f to Color(0x66000000)
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Cancel / Wallpaper / Done action bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0x4A1C1E26))
                        .border(0.9.dp, Color(0x45FFFFFF), CircleShape)
                        .clickable {
                            WippixHaptics.tick(view)
                            onBack()
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text("Cancel", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(0x4A1C1E26))
                            .border(0.9.dp, Color(0x45FFFFFF), CircleShape)
                            .clickable {
                                WippixHaptics.tick(view)
                                onPickWallpaper()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = "Wallpaper", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0xFF0A84FF))
                            .border(0.9.dp, Color(0x70FFFFFF), CircleShape)
                            .clickable {
                                WippixHaptics.confirm(view)
                                persist()
                                onBack()
                            }
                            .padding(horizontal = 18.dp, vertical = 8.dp)
                    ) {
                        Text("Done", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Live Interactive Lock Screen Clock + Selection Frame + Draggable Bottom-Right Stretch Handle
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = dateLine,
                    color = Color(0xF0FFFFFF),
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .border(1.2.dp, Color(0x66FFFFFF), RoundedCornerShape(24.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    IOS27LiquidGlassClock(
                        timeText = timeLine,
                        stretchY = stretchY,
                        weightFraction = weightFraction,
                        fontStyle = fontStyle,
                        tintColor = Color(colorArgb),
                        opacity = opacity,
                        isGlass = isGlass
                    )

                    // Authentic Apple bottom-right curved corner handle to stretch the clock tall!
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(44.dp)
                            .pointerInput(Unit) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    val next = (stretchY + dragAmount.y / 220f).coerceIn(1.0f, 2.55f)
                                    if (kotlin.math.abs(next - stretchY) > 0.01f) {
                                        stretchY = next
                                        persist()
                                    }
                                }
                            },
                        contentAlignment = Alignment.BottomEnd
                    ) {
                        Canvas(modifier = Modifier.size(28.dp).padding(4.dp)) {
                            drawArc(
                                color = Color.White,
                                startAngle = 0f,
                                sweepAngle = 90f,
                                useCenter = false,
                                style = Stroke(width = 4.2.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Drag bottom-right corner to stretch · ${String.format(Locale.US, "%.1f", stretchY)}x",
                    color = Color(0xAAFFFFFF),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            // Bottom Frosted Liquid Glass "Font & Color" Sheet (1:1 to iOS 26/27 screenshot)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(34.dp))
                    .background(
                        Brush.verticalGradient(
                            0f to Color(0xBB1E1C22),
                            1f to Color(0xD6121116)
                        )
                    )
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            0f to Color(0x55FFFFFF),
                            0.5f to Color(0x22FFFFFF),
                            1f to Color(0x35FFFFFF)
                        ),
                        shape = RoundedCornerShape(34.dp)
                    )
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Sheet Header: Globe | Font & Color | Stretch Preset
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Public,
                        contentDescription = "Script",
                        tint = Color(0xDDFFFFFF),
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "Font & Color",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Icon(
                        imageVector = Icons.Default.ViewAgenda,
                        contentDescription = "Toggle Tall Stretch",
                        tint = Color(0xDDFFFFFF),
                        modifier = Modifier
                            .size(22.dp)
                            .clickable {
                                WippixHaptics.tick(view)
                                stretchY = if (stretchY < 1.85f) 2.20f else 1.10f
                                persist()
                            }
                    )
                }

                // Horizontal "12" Font Picker Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LOCK_FONT_OPTIONS.forEach { opt ->
                        val selected = fontStyle == opt.id
                        Box(
                            modifier = Modifier
                                .width(72.dp)
                                .height(56.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (selected) Color(0x28FFFFFF) else Color.Transparent)
                                .border(
                                    width = if (selected) 1.5.dp else 0.8.dp,
                                    color = if (selected) Color(0xCCFFFFFF) else Color(0x28FFFFFF),
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .clickable {
                                    WippixHaptics.tick(view)
                                    fontStyle = opt.id
                                    persist()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = opt.label,
                                color = Color.White,
                                fontSize = 28.sp,
                                fontFamily = opt.family,
                                fontWeight = opt.weight
                            )
                        }
                    }
                }

                // Font Weight / Thickness Liquid Glass Slider
                IOS27LiquidSlider(
                    value = weightFraction,
                    onValueChange = {
                        weightFraction = it
                        persist()
                    },
                    valueRange = 0f..1f,
                    accentColor = Color(0xFFFFFFFF),
                    darkTrack = true
                )

                // Color Swatches Row (Adaptive glass orb + curated iOS 27 palette)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LOCK_COLOR_SWATCHES.forEachIndexed { idx, (_, swatch) ->
                        val swatchArgb = swatch.toArgb()
                        val selected = colorArgb == swatchArgb
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .border(
                                    width = if (selected) 2.2.dp else 1.dp,
                                    color = if (selected) Color.White else Color(0x40FFFFFF),
                                    shape = CircleShape
                                )
                                .padding(3.dp)
                                .clip(CircleShape)
                                .background(
                                    if (idx == 0) {
                                        Brush.sweepGradient(
                                            listOf(
                                                Color(0xFF7FD4FF),
                                                Color(0xFFB5FFCF),
                                                Color(0xFFFFD8A8),
                                                Color(0xFFC8A8FF),
                                                Color(0xFF7FD4FF)
                                            )
                                        )
                                    } else {
                                        Brush.verticalGradient(listOf(swatch, swatch))
                                    }
                                )
                                .clickable {
                                    WippixHaptics.tick(view)
                                    colorArgb = swatchArgb
                                    persist()
                                }
                        )
                    }
                }

                // Glass Opacity / Tint Intensity Liquid Glass Slider
                IOS27LiquidSlider(
                    value = opacity,
                    onValueChange = {
                        opacity = it
                        persist()
                    },
                    valueRange = 0.18f..1.0f,
                    accentColor = Color(colorArgb),
                    darkTrack = true
                )

                // Clock Size Segmented Pill: [ Standard | Compact ]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .clip(CircleShape)
                        .background(Color(0x22FFFFFF))
                        .border(0.8.dp, Color(0x28FFFFFF), CircleShape)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("Standard" to false, "Compact" to true).forEach { (label, compactVal) ->
                        val active = isCompact == compactVal
                        val bg by animateColorAsState(
                            targetValue = if (active) Color(0x45FFFFFF) else Color.Transparent,
                            animationSpec = tween(180),
                            label = "lock-compact-pill"
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(bg)
                                .clickable {
                                    WippixHaptics.tick(view)
                                    isCompact = compactVal
                                    persist()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (active) Color.White else Color(0x99FFFFFF),
                                fontSize = 13.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                            )
                        }
                    }
                }

                // Bottom Segmented Pill: [ Glass | Solid ]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(CircleShape)
                        .background(Color(0x28FFFFFF))
                        .border(0.8.dp, Color(0x30FFFFFF), CircleShape)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("Glass" to true, "Solid" to false).forEach { (label, glassVal) ->
                        val active = isGlass == glassVal
                        val bg by animateColorAsState(
                            targetValue = if (active) Color(0x45FFFFFF) else Color.Transparent,
                            animationSpec = tween(180),
                            label = "lock-mode-pill"
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(bg)
                                .clickable {
                                    WippixHaptics.tick(view)
                                    isGlass = glassVal
                                    persist()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (active) Color.White else Color(0x99FFFFFF),
                                fontSize = 14.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}
