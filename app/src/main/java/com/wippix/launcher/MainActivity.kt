package com.wippix.launcher

import androidx.compose.runtime.collectAsState

// Build verification: update completion is delegated to the activity-owned state.

import android.Manifest
import android.app.NotificationManager
import android.app.WallpaperManager
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.content.Context
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.BitmapFactory
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.media.AudioManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.location.LocationManager
import android.os.Build
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.Bundle
import android.widget.Toast
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONArray
import androidx.compose.ui.window.Dialog
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Calendar
import java.util.Locale

data class LauncherApp(
    val label: String,
    val packageName: String,
    val icon: ImageBitmap,
    val category: Int = android.content.pm.ApplicationInfo.CATEGORY_UNDEFINED,
    val customIconUri: String? = null
)

data class HomeFolder(
    val id: String,
    val name: String,
    val packages: List<String>
)

data class HomeGridEntry(val app: LauncherApp? = null, val folder: HomeFolder? = null)

data class UpdateUiState(
    val message: String = "Check GitHub for the latest Wippix version.",
    val isBusy: Boolean = false,
    val updateAvailable: Boolean = false,
    val availableVersionName: String? = null,
    val apkUrl: String? = null,
    val downloadedFilePath: String? = null,
    val downloadProgress: Int = 0,
    val updateFlowActive: Boolean = false
)

internal val LocalWippixWallpaper = compositionLocalOf<ImageBitmap?> { null }
internal val LocalWippixIconAppearance = compositionLocalOf { "iOS 27 Glass" }
internal val LocalWippixNotificationBadges = compositionLocalOf<Map<String, Int>> { emptyMap() }
internal val LocalWippixSettingsDark = compositionLocalOf { true }
internal val LocalWippixReduceMotion = compositionLocalOf { false }

private fun wippixIconColorFilter(appearance: String): androidx.compose.ui.graphics.ColorFilter? {
    val tint = when (appearance) {
        "Clear Glass" -> return null
        "Light Icons" -> Color.White
        "Dark Icons" -> Color(0xFF17191F)
        "Tinted · Blue" -> Color(0xFF7CA7FF)
        "Tinted · Violet" -> Color(0xFFB69AFF)
        "Tinted · Mint" -> Color(0xFF75E0C0)
        "Tinted · Rose" -> Color(0xFFFF9AB5)
        else -> return null
    }
    val r = tint.red
    val g = tint.green
    val b = tint.blue
    val matrix = androidx.compose.ui.graphics.ColorMatrix(floatArrayOf(
        0.299f * r, 0.587f * r, 0.114f * r, 0f, 0f,
        0.299f * g, 0.587f * g, 0.114f * g, 0f, 0f,
        0.299f * b, 0.587f * b, 0.114f * b, 0f, 0f,
        0f, 0f, 0f, 1f, 0f
    ))
    return androidx.compose.ui.graphics.ColorFilter.colorMatrix(matrix)
}

private data class LatestRelease(
    val versionCode: Long,
    val versionName: String,
    val apkUrl: String,
    val skippedReleaseCount: Int = 0,
    val changedFileCount: Int? = null,
    val changeSummary: String? = null
)

private data class ArchivedBuild(
    val versionName: String,
    val apkUrl: String,
    val publishedAt: String
)

private fun parseVersionParts(version: String): List<Int> =
    version.trim().removePrefix("v")
        .substringBefore("-")
        .split(".")
        .mapNotNull { it.toIntOrNull() }

private fun compareWippixVersions(a: String, b: String): Int {
    val sa = a.trim().removePrefix("v").substringBefore("-").split(".")
    val sb = b.trim().removePrefix("v").substringBefore("-").split(".")
    val majA = sa.getOrNull(0)?.toIntOrNull() ?: 0
    val majB = sb.getOrNull(0)?.toIntOrNull() ?: 0
    if (majA != majB) return majA.compareTo(majB)
    val minA = sa.getOrNull(1)?.toIntOrNull() ?: 0
    val minB = sb.getOrNull(1)?.toIntOrNull() ?: 0
    if (minA != minB) return minA.compareTo(minB)
    // Compare patch as decimal fraction so 0.9.14 > 0.9.13 > 0.9.124 > 0.9.121 > 0.9.12 > 0.9.11 > 0.9.0!
    val patchStrA = sa.getOrNull(2).orEmpty().ifBlank { "0" }
    val patchStrB = sb.getOrNull(2).orEmpty().ifBlank { "0" }
    val fracA = if (patchStrA == "0") 0.0 else "0.$patchStrA".toDoubleOrNull() ?: 0.0
    val fracB = if (patchStrB == "0") 0.0 else "0.$patchStrB".toDoubleOrNull() ?: 0.0
    if (fracA != fracB) return fracA.compareTo(fracB)
    return a.compareTo(b)
}

class MainActivity : ComponentActivity() {
    private var wallpaperImage by mutableStateOf<ImageBitmap?>(null)
    private var wallpaperRefreshGeneration = 0L
    private var installedApps by mutableStateOf(emptyList<LauncherApp>())
    private var lastAppsRefreshAt = 0L
    private var updateUi by mutableStateOf(UpdateUiState())
    private var pendingInstallAfterPermission = false
    private var islandNotificationTitle by mutableStateOf("")
    private var islandNotificationText by mutableStateOf("")
    private var islandMediaTitle by mutableStateOf("")
    private var islandMediaArtist by mutableStateOf("")
    private var islandMediaPackage by mutableStateOf("")
    private var islandMediaPlaying by mutableStateOf(false)
    private var notificationBadges by mutableStateOf<Map<String, Int>>(emptyMap())
    private var notificationReceiverRegistered = false
    private val notificationReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refreshIslandNotification()
        }
    }
    private var dynamicIslandEnabled by mutableStateOf(false)
    private var lockScreenTriggerCount by mutableIntStateOf(0)
    private var controlCentreTriggerCount by mutableIntStateOf(0)
    private var unlockReceiverRegistered = false
    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_USER_PRESENT) {
                val enabled = getSharedPreferences("wippix_settings", MODE_PRIVATE)
                    .getBoolean("lock_screen_on_unlock", true)
                if (enabled) lockScreenTriggerCount++
            }
        }
    }
    private var setupRequired by mutableStateOf(false)
    private var showUpdateWelcome by mutableStateOf(false)
    private var updateWelcomeFromVersion by mutableStateOf("")
    private var iconAppearance by mutableStateOf("iOS 27 Glass")
    private var settingsTheme by mutableStateOf("Light")
    private var customIconUris by mutableStateOf(emptyMap<String, String>())
    private var islandWidthDp by mutableFloatStateOf(96f)
    private var islandHeightDp by mutableFloatStateOf(30f)
    private var islandExpandedWidthDp by mutableFloatStateOf(332f)
    private var islandExpandedHeightDp by mutableFloatStateOf(88f)
    private var islandOffsetXDp by mutableFloatStateOf(0f)
    private var islandOffsetYDp by mutableFloatStateOf(8f)
    private var appOrder by mutableStateOf(emptyList<String>())
    private var dockPackages by mutableStateOf(emptyList<String>())
    private var dockConfigured by mutableStateOf(false)
    private var homeWidgetHeightDp by mutableFloatStateOf(120f)
    private var homeFolders by mutableStateOf(emptyList<HomeFolder>())
    private var homePageCount by mutableIntStateOf(1)
    private var homePageAssignments by mutableStateOf(emptyMap<String, Int>())
    private lateinit var appWidgetHost: AppWidgetHost
    private var homeWidgetIds by mutableStateOf(emptyList<Int>())
    private val appWidgetHostId = 1024
    private val requestPickWidget = 41
    private val requestPickWallpaper = 42
    private val requestPickLockWallpaper = 43
    private var lockWallpaperImage by mutableStateOf<ImageBitmap?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        WippixCrashGuard.install(this)
        super.onCreate(savedInstanceState)
        DiscordAuthManager.handleCallbackIntent(this, intent)
        requestHighRefreshRate()
        appWidgetHost = AppWidgetHost(this, appWidgetHostId)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
        window.decorView.systemUiVisibility =
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION

        refreshWallpaper()
        refreshLockWallpaper()
        if (!unlockReceiverRegistered) {
            val unlockFilter = IntentFilter(Intent.ACTION_USER_PRESENT)
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(unlockReceiver, unlockFilter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                registerReceiver(unlockReceiver, unlockFilter)
            }
            unlockReceiverRegistered = true
        }
        val islandPrefs = getSharedPreferences("wippix_settings", MODE_PRIVATE)
        val setupCompletedVersion = islandPrefs.getString("setup_completed_version", "").orEmpty()
        val termsAccepted = islandPrefs.getBoolean("terms_accepted", false)
        val currentVersion = getInstalledVersionLabel()
        setupRequired = setupCompletedVersion.isBlank() || !termsAccepted
        val previousVersion = islandPrefs.getString("last_launched_version", "").orEmpty()
        val validRecentPrevious = previousVersion.isNotBlank() &&
            previousVersion != currentVersion &&
            compareWippixVersions(previousVersion, "0.9.0") >= 0
        if (setupRequired) {
            // Fresh install or first launch on new Setup/Terms: never show a stale "Updated from 0.5.0" screen
            islandPrefs.edit().remove("pending_update_welcome_from").apply()
            updateWelcomeFromVersion = ""
            showUpdateWelcome = false
        } else {
            val pendingWelcome = islandPrefs.getString("pending_update_welcome_from", "").orEmpty()
            if (pendingWelcome.isNotBlank() && compareWippixVersions(pendingWelcome, "0.9.0") < 0) {
                islandPrefs.edit().remove("pending_update_welcome_from").apply()
            } else if (pendingWelcome.isBlank() && validRecentPrevious) {
                islandPrefs.edit().putString("pending_update_welcome_from", previousVersion).apply()
            }
            updateWelcomeFromVersion = islandPrefs.getString("pending_update_welcome_from", "").orEmpty()
            showUpdateWelcome = updateWelcomeFromVersion.isNotBlank()
        }
        islandPrefs.edit().putString("last_launched_version", currentVersion).apply()
        iconAppearance = islandPrefs.getString("icon_appearance_choice", "iOS 27 Glass") ?: "iOS 27 Glass"
        settingsTheme = islandPrefs.getString("settings_theme", "Light") ?: "Light"
        customIconUris = runCatching { val saved = JSONObject(islandPrefs.getString("custom_icon_uris", "{}")); saved.keys().asSequence().mapNotNull { key -> saved.optString(key).takeIf { it.isNotBlank() }?.let { key to it } }.toMap() }.getOrDefault(emptyMap())
        dynamicIslandEnabled = islandPrefs.getBoolean("dynamic_island_enabled", true)
        islandNotificationTitle = islandPrefs.getString("island_notification_title", "").orEmpty()
        islandNotificationText = islandPrefs.getString("island_notification_text", "").orEmpty()
        islandMediaTitle = islandPrefs.getString("island_media_title", "").orEmpty()
        islandMediaArtist = islandPrefs.getString("island_media_artist", "").orEmpty()
        islandMediaPackage = islandPrefs.getString("island_media_package", "").orEmpty()
        islandMediaPlaying = islandPrefs.getBoolean("island_media_playing", false)
        islandWidthDp = islandPrefs.getFloat("dynamic_island_width", 96f).coerceIn(72f, 180f)
        islandHeightDp = islandPrefs.getFloat("dynamic_island_height", 30f).coerceIn(24f, 46f)
        islandExpandedWidthDp = islandPrefs.getFloat("dynamic_island_expanded_width", 332f).coerceIn(218f, 420f)
        islandExpandedHeightDp = islandPrefs.getFloat("dynamic_island_expanded_height", 88f).coerceIn(48f, 140f)
        islandOffsetXDp = islandPrefs.getFloat("dynamic_island_x", 0f)
        islandOffsetYDp = islandPrefs.getFloat("dynamic_island_y", 8f)
        appOrder = islandPrefs.getString("home_app_order", "").orEmpty().split("|").filter { it.isNotBlank() }
        dockPackages = islandPrefs.getString("dock_packages", "").orEmpty().split("|").filter { it.isNotBlank() }
        dockConfigured = islandPrefs.getBoolean("dock_configured", false)
        homeWidgetHeightDp = islandPrefs.getFloat("home_widget_height", 120f).coerceIn(100f, 230f)
        homeWidgetIds = islandPrefs.getString("home_widget_ids", "").orEmpty()
            .split(",").mapNotNull { it.toIntOrNull() }
        homePageCount = islandPrefs.getInt("home_page_count", 1).coerceAtLeast(1)
        homePageAssignments = runCatching {
            val saved = JSONObject(islandPrefs.getString("home_page_assignments", "{}"))
            saved.keys().asSequence().associateWith { saved.optInt(it, 0).coerceAtLeast(0) }
        }.getOrDefault(emptyMap())
        homeFolders = runCatching {
            val saved = JSONArray(islandPrefs.getString("home_folders", "[]"))
            (0 until saved.length()).mapNotNull { index ->
                val item = saved.optJSONObject(index) ?: return@mapNotNull null
                val members = item.optJSONArray("packages") ?: JSONArray()
                HomeFolder(item.optString("id"), item.optString("name", "Folder"),
                    (0 until members.length()).map { members.optString(it) }.filter { it.isNotBlank() })
            }.filter { it.id.isNotBlank() && it.packages.size >= 2 }
        }.getOrDefault(emptyList())

        setContent {
            WippixLauncher(
                apps = installedApps,
                wallpaper = wallpaperImage,
                lockWallpaper = lockWallpaperImage,
                lockScreenTriggerCount = lockScreenTriggerCount,
                controlCentreTriggerCount = controlCentreTriggerCount,
                updateState = updateUi,
                appVersion = getInstalledVersionLabel(),
                setupRequired = setupRequired,
                showUpdateWelcome = showUpdateWelcome,
                updateWelcomeFromVersion = updateWelcomeFromVersion,
                onDismissUpdateWelcome = {
                    islandPrefs.edit().remove("pending_update_welcome_from").apply()
                    showUpdateWelcome = false
                },
                onDismissUpdateExperience = {
                    updateUi = updateUi.copy(updateFlowActive = false)
                },
                onRerunSetup = {
                    setupRequired = true
                },
                onSetupFinished = { iconChoice, themeChoice, islandChoice ->
                    showUpdateWelcome = false
                    islandPrefs.edit()
                        .remove("pending_update_welcome_from")
                        .putString("last_launched_version", getInstalledVersionLabel())
                        .putString("setup_completed_version", getInstalledVersionLabel())
                        .putString("icon_appearance_choice", iconChoice)
                        .putString("settings_theme", themeChoice)
                        .putBoolean("dynamic_island_enabled", islandChoice)
                        .apply()
                    iconAppearance = iconChoice
                    settingsTheme = themeChoice
                    dynamicIslandEnabled = islandChoice
                    setupRequired = false
                },
                onChooseBuiltinWallpaper = ::applyBuiltinWallpaper,
                iconAppearance = iconAppearance,
                settingsTheme = settingsTheme,
                onSettingsThemeChanged = { theme -> settingsTheme = theme; islandPrefs.edit().putString("settings_theme", theme).apply() },
                customIconUris = customIconUris,
                onCustomIconUriChanged = { packageName, uri ->
                    customIconUris = if (uri == null) customIconUris - packageName else customIconUris + (packageName to uri)
                    val encoded = JSONObject().apply { customIconUris.forEach { (pkg, value) -> put(pkg, value) } }.toString()
                    islandPrefs.edit().putString("custom_icon_uris", encoded).apply()
                    installedApps = installedApps.map { it.copy(customIconUri = customIconUris[it.packageName]) }
                },
                onIconAppearanceChanged = { appearance ->
                    iconAppearance = appearance
                    islandPrefs.edit().putString("icon_appearance_choice", appearance).apply()
                },
                dynamicIslandEnabled = dynamicIslandEnabled,
                islandNotificationTitle = islandNotificationTitle,
                islandNotificationText = islandNotificationText,
                islandMediaTitle = islandMediaTitle,
                islandMediaArtist = islandMediaArtist,
                islandMediaPackage = islandMediaPackage,
                islandMediaPlaying = islandMediaPlaying,
                notificationBadges = notificationBadges,
                islandWidthDp = islandWidthDp,
                islandHeightDp = islandHeightDp,
                islandExpandedWidthDp = islandExpandedWidthDp,
                islandExpandedHeightDp = islandExpandedHeightDp,
                islandOffsetXDp = islandOffsetXDp,
                islandOffsetYDp = islandOffsetYDp,
                appOrder = appOrder,
                dockPackages = dockPackages,
                homeFolders = homeFolders,
                homePageCount = homePageCount,
                homePageAssignments = homePageAssignments,
                homeWidgetHeightDp = homeWidgetHeightDp,
                appWidgetHost = appWidgetHost,
                homeWidgetIds = homeWidgetIds,
                onAddWidget = ::pickHomeWidget,
                onRemoveWidget = ::removeHomeWidget,
                onWidgetOrderChanged = { widgetIds ->
                    homeWidgetIds = widgetIds.distinct()
                    islandPrefs.edit().putString("home_widget_ids", homeWidgetIds.joinToString(",")).apply()
                },
                onWidgetHeightChanged = { height ->
                    homeWidgetHeightDp = height
                    getSharedPreferences("wippix_settings", MODE_PRIVATE).edit()
                        .putFloat("home_widget_height", height).apply()
                },
                onHomeFoldersChanged = { folders ->
                    homeFolders = folders
                    val encoded = JSONArray().apply {
                        folders.forEach { folder ->
                            put(JSONObject().put("id", folder.id).put("name", folder.name)
                                .put("packages", JSONArray(folder.packages)))
                        }
                    }.toString()
                    getSharedPreferences("wippix_settings", MODE_PRIVATE).edit()
                        .putString("home_folders", encoded).apply()
                },
                onHomePageCountChanged = { count ->
                    homePageCount = count.coerceAtLeast(1)
                    getSharedPreferences("wippix_settings", MODE_PRIVATE).edit()
                        .putInt("home_page_count", homePageCount).apply()
                },
                onHomePageAssignmentsChanged = { assignments ->
                    homePageAssignments = assignments
                    val encoded = JSONObject().apply {
                        assignments.forEach { (key, value) -> put(key, value) }
                    }.toString()
                    getSharedPreferences("wippix_settings", MODE_PRIVATE).edit()
                        .putString("home_page_assignments", encoded).apply()
                },
                onDockPackagesChanged = { packages ->
                    dockPackages = packages
                    dockConfigured = true
                    getSharedPreferences("wippix_settings", MODE_PRIVATE).edit()
                        .putString("dock_packages", packages.joinToString("|"))
                        .putBoolean("dock_configured", true).apply()
                },
                onAppOrderChanged = { order ->
                    appOrder = order
                    getSharedPreferences("wippix_settings", MODE_PRIVATE).edit()
                        .putString("home_app_order", order.joinToString("|")).apply()
                },
                onDynamicIslandChanged = { enabled ->
                    dynamicIslandEnabled = enabled
                    getSharedPreferences("wippix_settings", MODE_PRIVATE).edit()
                        .putBoolean("dynamic_island_enabled", enabled).apply()
                    sendBroadcast(Intent(WippixIslandOverlayService.ACTION_SETTINGS_UPDATED).setPackage(packageName))
                    if (enabled) {
                        val serviceId = android.content.ComponentName(this, WippixIslandOverlayService::class.java).flattenToString()
                        val enabledServices = Settings.Secure.getString(
                            contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                        ).orEmpty().split(':')
                        if (serviceId !in enabledServices) {
                            runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                        }
                    }
                },
                onIslandSizeChanged = { width, height ->
                    islandWidthDp = width
                    islandHeightDp = height
                    getSharedPreferences("wippix_settings", MODE_PRIVATE).edit()
                        .putFloat("dynamic_island_width", width)
                        .putFloat("dynamic_island_height", height).apply()
                    sendBroadcast(Intent(WippixIslandOverlayService.ACTION_SETTINGS_UPDATED).setPackage(packageName))
                },
                onIslandExpandedSizeChanged = { width, height ->
                    islandExpandedWidthDp = width
                    islandExpandedHeightDp = height
                    getSharedPreferences("wippix_settings", MODE_PRIVATE).edit()
                        .putFloat("dynamic_island_expanded_width", width)
                        .putFloat("dynamic_island_expanded_height", height).apply()
                    sendBroadcast(Intent(WippixIslandOverlayService.ACTION_SETTINGS_UPDATED).setPackage(packageName))
                },
                onIslandPositionChanged = { x, y ->
                    islandOffsetXDp = x
                    islandOffsetYDp = y
                    getSharedPreferences("wippix_settings", MODE_PRIVATE).edit()
                        .putFloat("dynamic_island_x", x)
                        .putFloat("dynamic_island_y", y).apply()
                    sendBroadcast(Intent(WippixIslandOverlayService.ACTION_SETTINGS_UPDATED).setPackage(packageName))
                },
                onCheckUpdates = ::checkForUpdates,
                onDownloadUpdate = ::downloadUpdate,
                onInstallUpdate = ::installUpdate,
                onPickWallpaper = ::pickWallpaper,
                onResetWallpaper = ::resetWallpaper,
                onPickLockWallpaper = ::pickLockWallpaper,
                onResetLockWallpaper = ::resetLockWallpaper,
                onApplyLockScreenWallpaper = ::applyLockScreenWallpaper,
                onLaunch = { packageName, sourceBounds ->
                    launchAppFromBounds(this, packageName, sourceBounds)
                }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        if (pendingInstallAfterPermission) {
            pendingInstallAfterPermission = false
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || packageManager.canRequestPackageInstalls()) {
                window.decorView.post { installUpdate() }
            } else {
                updateUi = updateUi.copy(
                    message = "Installation permission wasn't enabled. You can try the update again from Settings.",
                    isBusy = false,
                    updateAvailable = false,
                    updateFlowActive = false
                )
            }
        } else if (updateUi.updateFlowActive && updateUi.message.startsWith("Opening Android")) {
            updateUi = updateUi.copy(
                message = "Installation wasn't completed. You can check for the update again whenever you're ready.",
                isBusy = false,
                updateAvailable = false,
                updateFlowActive = false
            )
        }
        refreshWallpaper()
        requestHighRefreshRate()
        refreshInstalledApps()
    }

    override fun onStart() {
        super.onStart()
        runCatching { appWidgetHost.startListening() }
        if (!notificationReceiverRegistered) {
            val filter = IntentFilter(WippixNotificationListenerService.ACTION_NOTIFICATION_UPDATED)
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(notificationReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                registerReceiver(notificationReceiver, filter)
            }
            notificationReceiverRegistered = true
            refreshIslandNotification()
        }
    }

    override fun onStop() {
        runCatching { appWidgetHost.stopListening() }
        if (notificationReceiverRegistered) {
            runCatching { unregisterReceiver(notificationReceiver) }
            notificationReceiverRegistered = false
        }
        super.onStop()
    }

    private fun refreshIslandNotification() {
        val prefs = getSharedPreferences("wippix_settings", MODE_PRIVATE)
        islandNotificationTitle = prefs.getString("island_notification_title", "").orEmpty()
        islandNotificationText = prefs.getString("island_notification_text", "").orEmpty()
        islandMediaTitle = prefs.getString("island_media_title", "").orEmpty()
        islandMediaArtist = prefs.getString("island_media_artist", "").orEmpty()
        islandMediaPackage = prefs.getString("island_media_package", "").orEmpty()
        islandMediaPlaying = prefs.getBoolean("island_media_playing", false)
        notificationBadges = runCatching {
            val obj = JSONObject(prefs.getString("notification_badges_json", "{}") ?: "{}")
            val map = HashMap<String, Int>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optInt(k, 0)
                if (v > 0) map[k] = v
            }
            map
        }.getOrDefault(emptyMap())
    }


    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        DiscordAuthManager.handleCallbackIntent(this, intent)
        if (intent.getBooleanExtra("open_lock_screen", false)) {
            lockScreenTriggerCount++
        }
        if (intent.getBooleanExtra("open_control_centre", false)) {
            controlCentreTriggerCount++
        }
    }

    override fun onDestroy() {
        if (unlockReceiverRegistered) {
            runCatching { unregisterReceiver(unlockReceiver) }
            unlockReceiverRegistered = false
        }
        super.onDestroy()
    }

    override fun onPause() {
        super.onPause()
    }

    @Suppress("DEPRECATION")
    private fun pickHomeWidget() {
        val widgetId = appWidgetHost.allocateAppWidgetId()
        val pickIntent = Intent(AppWidgetManager.ACTION_APPWIDGET_PICK).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        }
        runCatching { startActivityForResult(pickIntent, requestPickWidget) }
            .onFailure { appWidgetHost.deleteAppWidgetId(widgetId) }
    }

    private fun applyBuiltinWallpaper() {
        lifecycleScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
            val width = 1080
            val height = 2400
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val background = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = android.graphics.LinearGradient(
                    0f, 0f, width.toFloat(), height.toFloat() * 0.85f,
                    intArrayOf(0xFFBDA58F.toInt(), 0xFFD8CCBD.toInt(), 0xFF82766D.toInt(), 0xFF292A32.toInt()),
                    floatArrayOf(0f, 0.34f, 0.67f, 1f), Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), background)
            val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    width * 0.78f, height * 0.30f, width * 0.76f,
                    intArrayOf(0x66FFF4E4, 0x26E8D8C6, 0x00483226),
                    floatArrayOf(0f, 0.54f, 1f), Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), glow)

            val fluidShape = Path().apply {
                moveTo(-width * 0.18f, height * 0.13f)
                cubicTo(width * 0.15f, height * 0.18f, width * 0.08f, height * 0.52f,
                    width * 0.40f, height * 0.61f)
                cubicTo(width * 0.68f, height * 0.71f, width * 0.78f, height * 0.32f,
                    width * 1.16f, height * 0.22f)
                lineTo(width * 1.16f, height * 0.43f)
                cubicTo(width * 0.82f, height * 0.58f, width * 0.70f, height * 0.87f,
                    width * 0.38f, height * 0.84f)
                cubicTo(width * 0.10f, height * 0.80f, width * 0.18f, height * 0.42f,
                    -width * 0.18f, height * 0.34f)
                close()
            }
            val fluidPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = android.graphics.LinearGradient(
                    0f, height * 0.16f, width.toFloat(), height * 0.82f,
                    intArrayOf(0xFF59483F.toInt(), 0xFFA48E78.toInt(), 0xFFEDE4D9.toInt(),
                        0xFFB6A28D.toInt(), 0xFF514740.toInt()),
                    floatArrayOf(0f, 0.28f, 0.52f, 0.76f, 1f), Shader.TileMode.CLAMP
                )
            }
            canvas.drawPath(fluidShape, fluidPaint)

            val highlight = Path().apply {
                moveTo(-width * 0.06f, height * 0.29f)
                cubicTo(width * 0.23f, height * 0.37f, width * 0.20f, height * 0.65f,
                    width * 0.48f, height * 0.70f)
                cubicTo(width * 0.76f, height * 0.75f, width * 0.84f, height * 0.43f,
                    width * 1.08f, height * 0.35f)
            }
            val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeWidth = 13f
                shader = android.graphics.LinearGradient(
                    0f, height * 0.34f, width.toFloat(), height * 0.71f,
                    intArrayOf(0x00FFFFFF, 0xA6FFF8EE.toInt(), 0x52FFFFFF, 0x00FFFFFF),
                    null, Shader.TileMode.CLAMP
                )
                setShadowLayer(18f, 0f, 9f, 0x6E352A23)
            }
            canvas.drawPath(highlight, highlightPaint)

            val lowerShade = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = android.graphics.LinearGradient(
                    0f, height * 0.66f, 0f, height.toFloat(),
                    intArrayOf(0x00000000, 0x8C10131B.toInt()), null, Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), lowerShade)
            val file = File(filesDir, "wippix-pearl-wallpaper.png")
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
            getSharedPreferences("wippix_settings", MODE_PRIVATE).edit()
                .putString("custom_wallpaper_path", file.absolutePath)
                .remove("custom_wallpaper_uri")
                .apply()
                }
                refreshWallpaper(force = true)
            }.onFailure {
                android.widget.Toast.makeText(
                    this@MainActivity,
                    "Couldn't apply Wippix Pearl wallpaper.",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun pickLockWallpaper() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        runCatching { startActivityForResult(intent, requestPickLockWallpaper) }
    }

    private fun resetLockWallpaper() {
        getSharedPreferences("wippix_settings", MODE_PRIVATE).edit()
            .remove("custom_lock_wallpaper_uri")
            .apply()
        refreshLockWallpaper()
        android.widget.Toast.makeText(this, "Lock Screen now uses your Home Screen wallpaper.", android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun refreshLockWallpaper() {
        lifecycleScope.launch {
            lockWallpaperImage = withContext(Dispatchers.IO) { loadLockScreenWallpaper() }
        }
    }

    private fun loadLockScreenWallpaper(): ImageBitmap? = runCatching {
        val uriStr = getSharedPreferences("wippix_settings", MODE_PRIVATE)
            .getString("custom_lock_wallpaper_uri", null) ?: return null
        val uri = Uri.parse(uriStr)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sampleSize = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sampleSize > 2048) sampleSize *= 2
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        }?.asImageBitmap()
    }.getOrNull()

    private fun pickWallpaper() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        runCatching { startActivityForResult(intent, requestPickWallpaper) }
    }

    private fun resetWallpaper() {
        getSharedPreferences("wippix_settings", MODE_PRIVATE).edit()
            .remove("custom_wallpaper_uri")
            .remove("custom_wallpaper_path")
            .apply()
        refreshWallpaper()
    }

    private fun applyLockScreenWallpaper() {
        lifecycleScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val prefs = getSharedPreferences("wippix_settings", MODE_PRIVATE)
                    val savedPath = prefs.getString("custom_wallpaper_path", null)
                    val bitmap = if (!savedPath.isNullOrBlank()) {
                        BitmapFactory.decodeFile(savedPath)
                    } else {
                        val savedUri = prefs.getString("custom_wallpaper_uri", null)?.let(Uri::parse)
                            ?: throw IllegalStateException("Choose a Wippix wallpaper first.")
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        contentResolver.openInputStream(savedUri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                        var sampleSize = 1
                        while (maxOf(bounds.outWidth, bounds.outHeight) / sampleSize > 4096) sampleSize *= 2
                        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                        contentResolver.openInputStream(savedUri)?.use { BitmapFactory.decodeStream(it, null, options) }
                    } ?: throw IllegalStateException("Couldn't read that image.")
                    WallpaperManager.getInstance(this@MainActivity).setBitmap(bitmap, null, true, WallpaperManager.FLAG_LOCK)
                    bitmap.recycle()
                }
            }.onFailure {
                android.widget.Toast.makeText(
                    this@MainActivity,
                    it.message ?: "Couldn't set lock wallpaper.",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    @Deprecated("Deprecated by Android, retained for widget and wallpaper picker results")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == requestPickLockWallpaper) {
            if (resultCode == RESULT_OK) {
                val uri = data?.data
                if (uri != null) {
                    runCatching {
                        val flags = (data?.flags ?: 0) and (Intent.FLAG_GRANT_READ_URI_PERMISSION or
                            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                        contentResolver.takePersistableUriPermission(uri, flags)
                    }
                    getSharedPreferences("wippix_settings", MODE_PRIVATE).edit()
                        .putString("custom_lock_wallpaper_uri", uri.toString())
                        .apply()
                    refreshLockWallpaper()
                    android.widget.Toast.makeText(this, "Lock Screen wallpaper updated!", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            return
        }
        if (requestCode == requestPickWallpaper) {
            if (resultCode == RESULT_OK) {
                val uri = data?.data
                if (uri != null) {
                    runCatching {
                        val flags = (data?.flags ?: 0) and (Intent.FLAG_GRANT_READ_URI_PERMISSION or
                            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                        contentResolver.takePersistableUriPermission(uri, flags)
                    }
                    getSharedPreferences("wippix_settings", MODE_PRIVATE).edit()
                        .putString("custom_wallpaper_uri", uri.toString())
                        .remove("custom_wallpaper_path")
                        .apply()
                    refreshWallpaper()
                }
            }
            return
        }
        if (requestCode != requestPickWidget) return
        val widgetId = data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (resultCode == RESULT_OK && widgetId != AppWidgetManager.INVALID_APPWIDGET_ID &&
            AppWidgetManager.getInstance(this).getAppWidgetInfo(widgetId) != null) {
            homeWidgetIds = (homeWidgetIds + widgetId).distinct()
            getSharedPreferences("wippix_settings", MODE_PRIVATE).edit()
                .putString("home_widget_ids", homeWidgetIds.joinToString(",")).apply()
        } else if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            appWidgetHost.deleteAppWidgetId(widgetId)
        }
    }

    private fun removeHomeWidget(widgetId: Int) {
        homeWidgetIds = homeWidgetIds.filterNot { it == widgetId }
        getSharedPreferences("wippix_settings", MODE_PRIVATE).edit()
            .putString("home_widget_ids", homeWidgetIds.joinToString(",")).apply()
        appWidgetHost.deleteAppWidgetId(widgetId)
    }

    @Suppress("DEPRECATION")
    private fun requestHighRefreshRate() {
        runCatching {
            val mode = windowManager.defaultDisplay.supportedModes.maxByOrNull { it.refreshRate }
            val params = window.attributes
            if (mode != null) {
                params.preferredDisplayModeId = mode.modeId
                params.preferredRefreshRate = mode.refreshRate
            } else {
                params.preferredRefreshRate = 120f
            }
            window.attributes = params
        }
    }

    private var lastWallpaperSignature: String? = null

    private fun currentWallpaperSignature(): String {
        val prefs = getSharedPreferences("wippix_settings", MODE_PRIVATE)
        val savedPath = prefs.getString("custom_wallpaper_path", null)
        if (!savedPath.isNullOrBlank()) {
            val f = File(savedPath)
            return "file:$savedPath:${f.lastModified()}:${f.length()}"
        }
        val savedUri = prefs.getString("custom_wallpaper_uri", null)
        if (!savedUri.isNullOrBlank()) return "uri:$savedUri"
        val sysId = runCatching {
            if (Build.VERSION.SDK_INT >= 24) WallpaperManager.getInstance(this).getWallpaperId(WallpaperManager.FLAG_SYSTEM) else -1
        }.getOrDefault(-1)
        return "sys:$sysId"
    }

    private fun refreshWallpaper(force: Boolean = false) {
        val sig = currentWallpaperSignature()
        if (!force && wallpaperImage != null && sig == lastWallpaperSignature) return
        val generation = ++wallpaperRefreshGeneration
        lifecycleScope.launch {
            val image = withContext(Dispatchers.IO) {
                val loaded = loadCurrentWallpaper()
                if (loaded != null) runCatching { LiquidGlassBackdropStore.getOrCreate(loaded) }
                loaded
            }
            if (generation == wallpaperRefreshGeneration) {
                wallpaperImage = image
                if (image != null) lastWallpaperSignature = sig
            }
        }
    }

    private fun loadCurrentWallpaper(): ImageBitmap? = runCatching {
        val wallpaperPrefs = getSharedPreferences("wippix_settings", MODE_PRIVATE)
        val savedPath = wallpaperPrefs.getString("custom_wallpaper_path", null)
        if (!savedPath.isNullOrBlank()) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(savedPath, bounds)
            var sampleSize = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sampleSize > 1440) sampleSize *= 2
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val local = BitmapFactory.decodeFile(savedPath, opts)
            if (local != null) return local.asImageBitmap()
        }
        val savedUri = wallpaperPrefs.getString("custom_wallpaper_uri", null)?.let(Uri::parse)
        if (savedUri != null) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(savedUri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sampleSize = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sampleSize > 2048) sampleSize *= 2
            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val custom = contentResolver.openInputStream(savedUri)?.use {
                BitmapFactory.decodeStream(it, null, options)
            }
            if (custom != null) return custom.asImageBitmap()
        }
        val drawable = WallpaperManager.getInstance(this).drawable ?: return null
        val metrics = resources.displayMetrics
        val sourceWidth = metrics.widthPixels.coerceAtLeast(1)
        val sourceHeight = metrics.heightPixels.coerceAtLeast(1)
        val scale = minOf(1f, 2048f / maxOf(sourceWidth, sourceHeight).toFloat())
        val width = (sourceWidth * scale).toInt().coerceAtLeast(1)
        val height = (sourceHeight * scale).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, width, height)
        drawable.draw(canvas)
        bitmap.asImageBitmap()
    }.getOrNull()

    private fun refreshInstalledApps() {
        val now = System.currentTimeMillis()
        if (now - lastAppsRefreshAt < 5000L) return
        lastAppsRefreshAt = now
        lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) { loadApps() }
            installedApps = loaded
            if (loaded.isEmpty()) return@launch
            val prefs = getSharedPreferences("wippix_settings", MODE_PRIVATE)
            if (!dockConfigured) {
                val preferred = listOfNotNull(
                    loaded.firstOrNull { it.label.contains("phone", true) || it.label.contains("dialer", true) },
                    loaded.firstOrNull { it.label.contains("message", true) || it.label.contains("sms", true) },
                    loaded.firstOrNull { it.label.contains("browser", true) || it.label.contains("chrome", true) ||
                        it.label.contains("internet", true) || it.label.contains("firefox", true) ||
                        it.label.contains("opera", true) || it.label.contains("edge", true) || it.label.contains("brave", true) },
                    loaded.firstOrNull { it.label.contains("camera", true) }
                )
                dockPackages = (preferred + loaded).distinctBy { it.packageName }.take(4).map { it.packageName }
                dockConfigured = true
                prefs.edit().putString("dock_packages", dockPackages.joinToString("|"))
                    .putBoolean("dock_configured", true)
                    .putBoolean("dock_four_slot_migrated", true).apply()
            } else if (!prefs.getBoolean("dock_four_slot_migrated", false)) {
                dockPackages = (dockPackages + loaded.filterNot { it.packageName in dockPackages }
                    .map { it.packageName }).take(4)
                prefs.edit().putString("dock_packages", dockPackages.joinToString("|"))
                    .putBoolean("dock_four_slot_migrated", true).apply()
            } else {
                val available = loaded.mapTo(HashSet()) { it.packageName }
                val validDock = dockPackages.filter { it in available }.take(4)
                if (validDock != dockPackages) {
                    dockPackages = validDock
                    prefs.edit().putString("dock_packages", dockPackages.joinToString("|")).apply()
                }
            }
            if (!prefs.getBoolean("camera_dock_migrated_v2", false)) {
                val cameraPackage = loaded.firstOrNull { it.label.contains("camera", true) }?.packageName
                if (cameraPackage != null) {
                    val musicIndex = dockPackages.indexOfFirst { packageName ->
                        loaded.firstOrNull { it.packageName == packageName }?.label?.contains("music", true) == true
                    }
                    val updatedDock = when {
                        cameraPackage in dockPackages -> dockPackages
                        musicIndex >= 0 -> dockPackages.toMutableList().apply { set(musicIndex, cameraPackage) }
                        dockPackages.size < 4 -> dockPackages + cameraPackage
                        else -> dockPackages
                    }
                    if (updatedDock != dockPackages) {
                        dockPackages = updatedDock
                        prefs.edit().putString("dock_packages", updatedDock.joinToString("|")).apply()
                    }
                    prefs.edit().putBoolean("camera_dock_migrated_v2", true).apply()
                }
            }
        }
    }

    private fun loadApps(): List<LauncherApp> {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val launcherActivities = runCatching {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(launcherIntent, 0)
        }.getOrDefault(emptyList())
        // Fall back to installed packages with a real launch intent if the launcher query is incomplete.
        // Always merge both sources. Some Android/ColorOS builds return a partial
        // launcher query even when it is non-empty, which silently hides apps.
        val candidates = LinkedHashMap<String, android.content.pm.ResolveInfo>()
        launcherActivities.forEach { info ->
            val packageName = info.activityInfo?.packageName ?: return@forEach
            candidates.putIfAbsent(packageName, info)
        }
        // Only run the expensive full-package fallback if the standard launcher query looks truncated
        if (candidates.size < 8) {
            runCatching {
                packageManager.getInstalledApplications(0).forEach { appInfo ->
                    if (candidates.containsKey(appInfo.packageName)) return@forEach
                    val launchIntent = packageManager.getLaunchIntentForPackage(appInfo.packageName)
                        ?: return@forEach
                    @Suppress("DEPRECATION")
                    val resolved = packageManager.resolveActivity(launchIntent, PackageManager.MATCH_DEFAULT_ONLY)
                        ?: return@forEach
                    if (resolved.activityInfo?.packageName == appInfo.packageName) {
                        candidates[appInfo.packageName] = resolved
                    }
                }
            }
        }
        val customIconsJson = runCatching {
            JSONObject(getSharedPreferences("wippix_settings", MODE_PRIVATE).getString("custom_icon_uris", "{}") ?: "{}")
        }.getOrNull()
        return candidates.values.mapNotNull { info ->
            val activityInfo = info.activityInfo ?: return@mapNotNull null
            runCatching {
                LauncherApp(
                    label = info.loadLabel(packageManager).toString(),
                    packageName = activityInfo.packageName,
                    icon = info.loadIcon(packageManager).toLauncherBitmap(),
                    category = activityInfo.applicationInfo.category,
                    customIconUri = customIconsJson?.optString(activityInfo.packageName)?.takeIf { it.isNotBlank() }
                )
            }.getOrNull()
        }.distinctBy { it.packageName }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
    }

    @Suppress("DEPRECATION")
    private fun getInstalledVersionCode(): Long {
        val info = packageManager.getPackageInfo(packageName, 0)
        return if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
    }

    private fun getInstalledVersionLabel(): String = runCatching {
        packageManager.getPackageInfo(packageName, 0).versionName ?: "0.1.0"
    }.getOrDefault("0.1.0")

    private fun inspectInstalledApk(): String {
        val installedApk = File(applicationInfo.sourceDir)
        if (!installedApk.isFile || installedApk.length() == 0L) throw IllegalStateException("Installed Wippix APK is missing or empty")
        var checkedEntries = 0
        java.util.zip.ZipFile(installedApk).use { archive ->
            val entries = archive.entries()
            val buffer = ByteArray(16 * 1024)
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.isDirectory) continue
                archive.getInputStream(entry).use { input -> while (input.read(buffer) != -1) { } }
                checkedEntries++
            }
        }
        if (checkedEntries == 0) throw IllegalStateException("Installed Wippix APK contains no files")
        return checkedEntries.toString() + " installed APK files verified"
    }
    private fun checkForUpdates() {
        lifecycleScope.launch {
            updateUi = UpdateUiState(message = "Checking GitHub releases…", isBusy = true)
            try {
                val integrityReport = withContext(Dispatchers.IO) { inspectInstalledApk() }
                val release = withContext(Dispatchers.IO) { fetchLatestRelease() }
                val installedCode = getInstalledVersionCode()
                val installedName = getInstalledVersionLabel()
                val normalizedReleaseCode = if (release.versionCode < 1000L) 1000L + release.versionCode else release.versionCode
                val hasNewerBuild = normalizedReleaseCode > installedCode ||
                    (release.versionName.isNotBlank() && release.versionName != installedName)
                if (hasNewerBuild) {
                    val cachedUpdate = withContext(Dispatchers.IO) {
                        findCachedUpdate(release.versionCode)
                    }
                    val skippedNote = if (release.skippedReleaseCount > 0)
                        " ${release.skippedReleaseCount} earlier release(s) were skipped; the latest APK includes the cumulative update."
                    else ""
                    val changedFilesNote = release.changeSummary?.let { " Changes since your installed build: $it." }
                        ?: " Source-file comparison wasn't available."
                    val updateMessage = if (cachedUpdate != null)
                        "Wippix ${release.versionName} is downloaded and ready. $integrityReport.$skippedNote$changedFilesNote"
                    else
                        "Wippix ${release.versionName} is available. $integrityReport.$skippedNote$changedFilesNote"
                    updateUi = UpdateUiState(
                        message = updateMessage,
                        isBusy = false,
                        updateAvailable = true,
                        availableVersionName = release.versionName,
                        apkUrl = release.apkUrl,
                        downloadedFilePath = cachedUpdate?.absolutePath,
                        downloadProgress = if (cachedUpdate != null) 100 else 0,
                        updateFlowActive = false
                    )
                } else {
                    updateUi = UpdateUiState(message = "You're already on the latest version. $integrityReport; release history is up to date.")
                }
            } catch (error: Exception) {
                val detail = error.message?.takeIf { it.isNotBlank() }
                    ?: error.javaClass.simpleName
                updateUi = UpdateUiState(
                    message = "Update check failed: $detail"
                )
            }
        }
    }

    private fun fetchLatestRelease(): LatestRelease {
        // Resolve GitHub's latest-release redirect instead of calling the REST API.
        // This avoids the unauthenticated API rate limit that can return HTTP 403.
        val connection = (URL("https://github.com/Dnl24x/Wippix-Launcher/releases/latest")
            .openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = true
            connectTimeout = 15000
            readTimeout = 15000
            setRequestProperty("User-Agent", "Wippix-Launcher-Android")
        }
        try {
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException("GitHub release page returned HTTP ${connection.responseCode}")
            }
            val finalPath = connection.url.path
            val tag = finalPath.substringAfter("/releases/tag/", "")
                .substringBefore("/")
                .takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Couldn't identify the latest release tag")
            val buildCode = Regex("-build-(\\d+)$").find(tag)?.groupValues?.get(1)?.toLongOrNull()
                ?: throw IllegalStateException("Release tag has no build number")
            val skippedCount = runCatching {
                val historyConnection = (URL("https://api.github.com/repos/Dnl24x/Wippix-Launcher/releases?per_page=50")
                    .openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 8000
                    setRequestProperty("User-Agent", "Wippix-Launcher-Android")
                    setRequestProperty("Accept", "application/vnd.github+json")
                }
                try {
                    if (historyConnection.responseCode !in 200..299) 0
                    else {
                        val history = JSONArray(historyConnection.inputStream.bufferedReader().use { it.readText() })
                        (0 until history.length()).count { index ->
                            val oldTag = history.optJSONObject(index)?.optString("tag_name").orEmpty()
                            val oldBuild = Regex("-build-(\\d+)$").find(oldTag)?.groupValues?.get(1)?.toLongOrNull()
                            oldBuild != null && oldBuild > getInstalledVersionCode() && oldBuild < buildCode
                        }
                    }
                } finally { historyConnection.disconnect() }
            }.getOrDefault(0)
            val comparisonDetails = runCatching {
                val installedBuild = getInstalledVersionCode()
                val baseTag = "v" + getInstalledVersionLabel() + "-build-" + installedBuild
                val compareUrl = "https://api.github.com/repos/Dnl24x/Wippix-Launcher/compare/" + baseTag + "..." + tag
                val compareConnection = (URL(compareUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 8000
                    setRequestProperty("User-Agent", "Wippix-Launcher-Android")
                    setRequestProperty("Accept", "application/vnd.github+json")
                }
                try {
                    if (compareConnection.responseCode !in 200..299) null
                    else {
                        val files = JSONObject(compareConnection.inputStream.bufferedReader().use { it.readText() }).optJSONArray("files") ?: JSONArray()
                        val added = (0 until files.length()).count { files.optJSONObject(it)?.optString("status") == "added" }
                        val modified = (0 until files.length()).count { files.optJSONObject(it)?.optString("status") in setOf("modified", "renamed", "changed") }
                        val removed = (0 until files.length()).count { files.optJSONObject(it)?.optString("status") == "removed" }
                        val summary = listOfNotNull(
                            added.takeIf { it > 0 }?.let { "$it added" },
                            modified.takeIf { it > 0 }?.let { "$it modified" },
                            removed.takeIf { it > 0 }?.let { "$it removed" }
                        ).joinToString(", ").ifBlank { "no source-file changes" }
                        files.length() to summary
                    }
                } finally { compareConnection.disconnect() }
            }.getOrNull()
            val changedFileCount = comparisonDetails?.first
            val changeSummary = comparisonDetails?.second
            return LatestRelease(
                versionCode = buildCode,
                versionName = tag.removePrefix("v").substringBeforeLast("-build-"),
                apkUrl = "https://github.com/Dnl24x/Wippix-Launcher/releases/download/$tag/Wippix-Launcher.apk",
                skippedReleaseCount = skippedCount,
                changedFileCount = changedFileCount,
                changeSummary = changeSummary
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun downloadUpdate() {
        val url = updateUi.apkUrl ?: return
        lifecycleScope.launch {
            updateUi = updateUi.copy(message = "Downloading your update…", isBusy = true, updateFlowActive = true, downloadProgress = 0)
            try {
                val file = withContext(Dispatchers.IO) {
                    val expectedVersion = Regex("-build-(\\d+)").find(url)
                        ?.groupValues?.get(1)?.toLongOrNull()
                    (expectedVersion?.let { findCachedUpdate(it) }) ?: downloadAndVerifyApk(url) { progress ->
                        updateUi = updateUi.copy(downloadProgress = progress, message = "Downloading Wippix…")
                    }
                }
                updateUi = updateUi.copy(
                    message = "Your Wippix update has been downloaded and verified. You are ready to install it when you are.",
                    isBusy = false,
                    downloadProgress = 100,
                    downloadedFilePath = file.absolutePath,
                    updateFlowActive = true
                )
            } catch (error: Exception) {
                updateUi = updateUi.copy(
                    message = "The update couldn't be downloaded or verified. Please try again.",
                    isBusy = false,
                    downloadedFilePath = null,
                    updateFlowActive = false
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun findCachedUpdate(expectedVersionCode: Long): File? = runCatching {
        val cached = File(cacheDir, "updates/Wippix-Launcher.apk")
        if (!cached.isFile || cached.length() <= 0L) return@runCatching null
        val info = packageManager.getPackageArchiveInfo(cached.absolutePath, 0)
            ?: run { cached.delete(); return@runCatching null }
        val cachedVersion = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode
            else info.versionCode.toLong()
        if (info.packageName == packageName && cachedVersion == expectedVersionCode &&
            cachedVersion > getInstalledVersionCode()) cached
        else {
            cached.delete()
            null
        }
    }.getOrNull()

    @Suppress("DEPRECATION")
    private fun downloadAndVerifyApk(url: String, onProgress: (Int) -> Unit): File {
        val directory = File(cacheDir, "updates").apply { mkdirs() }
        val temporary = File(directory, "Wippix-Launcher.apk.part")
        val target = File(directory, "Wippix-Launcher.apk")
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20000
            readTimeout = 30000
            setRequestProperty("User-Agent", "Wippix-Launcher-Android")
        }
        try {
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException("Download failed with HTTP ${connection.responseCode}")
            }
            val totalBytes = connection.contentLengthLong
            connection.inputStream.use { input ->
                temporary.outputStream().buffered().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var downloaded = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        downloaded += count
                        if (totalBytes > 0L) onProgress(((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 99))
                    }
                    output.flush()
                }
            }
            onProgress(99)
        } finally {
            connection.disconnect()
        }
        if (!temporary.renameTo(target)) {
            temporary.copyTo(target, overwrite = true)
            temporary.delete()
        }

        val signingFlags = if (Build.VERSION.SDK_INT >= 28)
            PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val archiveInfo = packageManager.getPackageArchiveInfo(target.absolutePath, signingFlags)
            ?: throw IllegalStateException("Downloaded file is not a valid APK")
        if (archiveInfo.packageName != packageName) {
            target.delete()
            throw IllegalStateException("Downloaded APK belongs to a different app")
        }
        val archiveVersion = if (Build.VERSION.SDK_INT >= 28) {
            archiveInfo.longVersionCode
        } else {
            archiveInfo.versionCode.toLong()
        }
        if (archiveVersion <= getInstalledVersionCode()) {
            target.delete()
            throw IllegalStateException("Downloaded APK is not newer than the installed app")
        }
        val installedInfo = packageManager.getPackageInfo(packageName, signingFlags)
        val installedSignatures = if (Build.VERSION.SDK_INT >= 28) installedInfo.signingInfo?.apkContentsSigners else installedInfo.signatures
        val downloadedSignatures = if (Build.VERSION.SDK_INT >= 28) archiveInfo.signingInfo?.apkContentsSigners else archiveInfo.signatures
        val sameSigner = installedSignatures?.map { it.toCharsString() }?.toSet() ==
            downloadedSignatures?.map { it.toCharsString() }?.toSet()
        if (!sameSigner || installedSignatures.isNullOrEmpty()) {
            target.delete()
            throw IllegalStateException("Update signature doesn't match the installed Wippix app")
        }
        return target
    }

    private fun installUpdate() {
        val path = updateUi.downloadedFilePath ?: return
        val apk = File(path)
        if (!apk.exists()) {
            updateUi = updateUi.copy(
                message = "The downloaded update is no longer available. Check for updates again.",
                downloadedFilePath = null,
                isBusy = false,
                updateAvailable = false,
                updateFlowActive = false
            )
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !packageManager.canRequestPackageInstalls()) {
            pendingInstallAfterPermission = true
            updateUi = updateUi.copy(
                message = "Allow Wippix to install updates in Android settings, then return here.",
                isBusy = false,
                updateFlowActive = false
            )
            runCatching {
                startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            return
        }

        updateUi = updateUi.copy(
            message = "The verified update is ready in Android's secure installer.",
            isBusy = false,
            updateFlowActive = false,
            downloadProgress = 100
        )
        runCatching {
            val apkUri = FileProvider.getUriForFile(this, "$packageName.fileprovider", apk)
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(installIntent)
        }
    }
}

/*
 * Convert each package icon once while the app list is loaded on Dispatchers.IO.
 * The old painter allocated and recycled a bitmap from onDraw(), causing
 * repeated allocations whenever the grid was redrawn or scrolled.
 */
private fun Drawable.toLauncherBitmap(): ImageBitmap {
    val size = 128
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val previousBounds = android.graphics.Rect(bounds)
    setBounds(0, 0, size, size)
    draw(canvas)
    setBounds(previousBounds)
    return bitmap.asImageBitmap()
}

private val MainText = Color(0xFFF8F8FC)
private val MutedText = Color(0xD8F1F2F8)
private val GlassShape = RoundedCornerShape(26.dp)
private val GlassFill = Brush.linearGradient(
    listOf(Color(0x48FFFFFF), Color(0x1CFFFFFF), Color(0x36FFFFFF))
)
private val GlassStroke = Brush.linearGradient(
    listOf(Color(0xD8FFFFFF), Color(0x42FFFFFF), Color(0xA6FFFFFF))
)

@Composable
private fun WippixLauncher(
    apps: List<LauncherApp>,
    wallpaper: ImageBitmap?,
    lockWallpaper: ImageBitmap? = null,
    lockScreenTriggerCount: Int = 0,
    controlCentreTriggerCount: Int = 0,
    updateState: UpdateUiState,
    appVersion: String,
    setupRequired: Boolean,
    showUpdateWelcome: Boolean,
    updateWelcomeFromVersion: String,
    onDismissUpdateWelcome: () -> Unit,
    onDismissUpdateExperience: () -> Unit,
    onRerunSetup: () -> Unit = {},
    onSetupFinished: (String, String, Boolean) -> Unit,
    onChooseBuiltinWallpaper: () -> Unit,
    iconAppearance: String,
    onIconAppearanceChanged: (String) -> Unit,
    settingsTheme: String,
    onSettingsThemeChanged: (String) -> Unit,
    customIconUris: Map<String, String>,
    onCustomIconUriChanged: (String, String?) -> Unit,
    dynamicIslandEnabled: Boolean,
    islandNotificationTitle: String,
    islandNotificationText: String,
    islandMediaTitle: String,
    islandMediaArtist: String,
    islandMediaPackage: String,
    islandMediaPlaying: Boolean,
    notificationBadges: Map<String, Int> = emptyMap(),
    islandWidthDp: Float,
    islandHeightDp: Float,
    islandExpandedWidthDp: Float,
    islandExpandedHeightDp: Float,
    islandOffsetXDp: Float,
    islandOffsetYDp: Float,
    appOrder: List<String>,
    dockPackages: List<String>,
    homeFolders: List<HomeFolder>,
    homePageCount: Int,
    homePageAssignments: Map<String, Int>,
    homeWidgetHeightDp: Float,
    appWidgetHost: AppWidgetHost,
    homeWidgetIds: List<Int>,
    onAddWidget: () -> Unit,
    onRemoveWidget: (Int) -> Unit,
    onWidgetOrderChanged: (List<Int>) -> Unit,
    onWidgetHeightChanged: (Float) -> Unit,
    onDockPackagesChanged: (List<String>) -> Unit,
    onHomeFoldersChanged: (List<HomeFolder>) -> Unit,
    onHomePageCountChanged: (Int) -> Unit,
    onHomePageAssignmentsChanged: (Map<String, Int>) -> Unit,
    onAppOrderChanged: (List<String>) -> Unit,
    onDynamicIslandChanged: (Boolean) -> Unit,
    onIslandSizeChanged: (Float, Float) -> Unit,
    onIslandExpandedSizeChanged: (Float, Float) -> Unit,
    onIslandPositionChanged: (Float, Float) -> Unit,
    onCheckUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onPickWallpaper: () -> Unit,
    onResetWallpaper: () -> Unit,
    onPickLockWallpaper: () -> Unit = {},
    onResetLockWallpaper: () -> Unit = {},
    onApplyLockScreenWallpaper: () -> Unit,
    onLaunch: (String, androidx.compose.ui.geometry.Rect?) -> Unit
) {
    var showLibrary by remember { mutableStateOf(false) }
    var showSpotlight by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showCustomizeIcons by remember { mutableStateOf(false) }
    var showDynamicIslandSettings by remember { mutableStateOf(false) }
    var showDockSettings by remember { mutableStateOf(false) }
    var showLockScreenSettings by remember { mutableStateOf(false) }
    var showControlCentre by remember { mutableStateOf(false) }
    var showNotificationCentre by remember { mutableStateOf(false) }
    var showWippixAI by remember { mutableStateOf(false) }
    var showCursed000 by remember { mutableStateOf(false) }
    LaunchedEffect(lockScreenTriggerCount) {
        if (lockScreenTriggerCount > 0 && !setupRequired) {
            showControlCentre = false
            showWippixAI = false
            showSpotlight = false
            showLibrary = false
            showNotificationCentre = true
        }
    }
    LaunchedEffect(controlCentreTriggerCount) {
        if (controlCentreTriggerCount > 0 && !setupRequired) {
            showNotificationCentre = false
            showSettings = false
            showDynamicIslandSettings = false
            showLibrary = false
            showSpotlight = false
            showWippixAI = false
            showControlCentre = true
        }
    }
    var notificationSnapshot by remember { mutableStateOf("[]") }
    val context = LocalContext.current
    val animationPrefs = remember { context.getSharedPreferences("wippix_settings", Context.MODE_PRIVATE) }
    var iosStatusBarEnabled by remember {
        mutableStateOf(animationPrefs.getBoolean("ios_status_bar_enabled", true))
    }
    var reduceMotionSetting by remember { mutableStateOf(animationPrefs.getBoolean("reduce_motion", false)) }
    var liteModeSetting by remember { mutableStateOf(animationPrefs.getBoolean("lite_performance_mode", false)) }
    var animationSpeedSetting by remember { mutableFloatStateOf(animationPrefs.getFloat("animation_speed", 1f).coerceIn(0.5f, 1.5f)) }
    var protectedAppPackages by remember {
        mutableStateOf(animationPrefs.getStringSet("biometric_protected_apps", emptySet()).orEmpty().toSet())
    }
    var pendingCredentialPackage by remember { mutableStateOf<String?>(null) }
    val credentialUnlockLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val packageName = pendingCredentialPackage
        pendingCredentialPackage = null
        if (result.resultCode == android.app.Activity.RESULT_OK && packageName != null) {
            onLaunch(packageName, null)
        }
    }

    fun requestDeviceCredential(packageName: String, appLabel: String) {
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager
        if (!keyguard.isDeviceSecure) {
            android.widget.Toast.makeText(
                context, "Set a secure screen lock before protecting apps.", android.widget.Toast.LENGTH_LONG
            ).show()
            runCatching { context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }
            return
        }
        val confirmation = keyguard.createConfirmDeviceCredentialIntent(
            "Unlock $appLabel",
            "Confirm your device screen lock to open this app"
        )
        if (confirmation == null) {
            android.widget.Toast.makeText(
                context, "Device authentication is unavailable.", android.widget.Toast.LENGTH_LONG
            ).show()
        } else {
            pendingCredentialPackage = packageName
            credentialUnlockLauncher.launch(confirmation)
        }
    }

    fun launchFromLauncher(packageName: String, sourceBounds: androidx.compose.ui.geometry.Rect? = null) {
        if (packageName !in protectedAppPackages) {
            onLaunch(packageName, sourceBounds)
            return
        }
        val appLabel = apps.firstOrNull { it.packageName == packageName }?.label ?: packageName
        val activity = context as? android.app.Activity
        if (activity == null) {
            android.widget.Toast.makeText(
                context, "App authentication is unavailable here.", android.widget.Toast.LENGTH_SHORT
            ).show()
            return
        }
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager
        if (!keyguard.isDeviceSecure) {
            android.widget.Toast.makeText(
                context, "Set a secure screen lock before protecting apps.", android.widget.Toast.LENGTH_LONG
            ).show()
            runCatching { context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val prompt = android.hardware.biometrics.BiometricPrompt.Builder(activity)
                .setTitle("Unlock $appLabel")
                .setSubtitle("Authenticate to open this app")
                .setDeviceCredentialAllowed(true)
                .build()
            prompt.authenticate(
                android.os.CancellationSignal(),
                activity.mainExecutor,
                object : android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(
                        result: android.hardware.biometrics.BiometricPrompt.AuthenticationResult
                    ) {
                        onLaunch(packageName, sourceBounds)
                    }
                }
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val fingerprint = context.getSystemService(Context.FINGERPRINT_SERVICE)
                as? android.hardware.fingerprint.FingerprintManager
            if (fingerprint?.isHardwareDetected == true && fingerprint.hasEnrolledFingerprints()) {
                val prompt = android.hardware.biometrics.BiometricPrompt.Builder(activity)
                    .setTitle("Unlock $appLabel")
                    .setSubtitle("Authenticate to open this app")
                    .setNegativeButton("Cancel", activity.mainExecutor) { _, _ -> }
                    .build()
                prompt.authenticate(
                    android.os.CancellationSignal(),
                    activity.mainExecutor,
                    object : android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(
                            result: android.hardware.biometrics.BiometricPrompt.AuthenticationResult
                        ) {
                            onLaunch(packageName, sourceBounds)
                        }
                    }
                )
            } else {
                requestDeviceCredential(packageName, appLabel)
            }
        } else {
            requestDeviceCredential(packageName, appLabel)
        }
    }

    fun updateAppProtection(packageName: String, protect: Boolean) {
        if (protect) {
            val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager
            if (!keyguard.isDeviceSecure) {
                android.widget.Toast.makeText(
                    context, "Set a secure screen lock before protecting apps.", android.widget.Toast.LENGTH_LONG
                ).show()
                runCatching { context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }
                return
            }
        }
        protectedAppPackages = if (protect) protectedAppPackages + packageName else protectedAppPackages - packageName
        animationPrefs.edit().putStringSet("biometric_protected_apps", protectedAppPackages.toSet()).apply()
    }

    LaunchedEffect(showNotificationCentre) {
        if (showNotificationCentre) {
            while (true) {
                notificationSnapshot = animationPrefs.getString("notification_history", "[]").orEmpty()
                delay(700L)
            }
        }
    }

    val view = LocalView.current
    var wallpaperParallaxPages by remember { mutableFloatStateOf(0f) }
    var liveSpotlightDrag by remember { mutableFloatStateOf(0f) }
    var liveControlCentreDrag by remember { mutableFloatStateOf(0f) }
    var liveLibraryDrag by remember { mutableFloatStateOf(0f) }
    var liveNotificationDrag by remember { mutableFloatStateOf(0f) }

    val activeOverlayScreen = when {
        showDynamicIslandSettings -> "island"
        showDockSettings -> "dock-settings"
        showLockScreenSettings -> "lock-screen"
        showCustomizeIcons -> "customize-icons"
        showSettings -> "settings"
        else -> null
    }
    val activeScreen = when {
        showSpotlight -> "spotlight"
        activeOverlayScreen != null -> activeOverlayScreen
        showLibrary -> "library"
        else -> "home"
    }
    val anyOverlayActive = showControlCentre || showNotificationCentre || showWippixAI ||
        showSpotlight || showLibrary || activeOverlayScreen != null
    // Pause gyroscope sensor completely whenever an overlay or Settings page is open!
    val tiltState = rememberDeviceTiltState(
        enabled = !reduceMotionSetting && !liteModeSetting && !anyOverlayActive
    )

    val targetOverlayDepth = when {
        anyOverlayActive -> 1f
        else -> maxOf(liveSpotlightDrag, liveControlCentreDrag, liveLibraryDrag, liveNotificationDrag).coerceIn(0f, 1f)
    }
    val smoothOverlayDepth by animateFloatAsState(
        targetValue = targetOverlayDepth,
        animationSpec = if (reduceMotionSetting) tween(1) else WippixSprings.sheet(),
        label = "wippix-overlay-depth"
    )
    val effectiveDepth = maxOf(
        smoothOverlayDepth,
        maxOf(liveSpotlightDrag, liveControlCentreDrag, liveLibraryDrag, liveNotificationDrag)
    ).coerceIn(0f, 1f)
    val cachedFrostedWallpaperState = produceState<ImageBitmap?>(initialValue = null, wallpaper) {
        value = withContext(Dispatchers.Default) {
            LiquidGlassBackdropStore.getOrCreate(wallpaper)?.frostedBitmap?.asImageBitmap()
        }
    }
    // Keep the produced value in a stable local for smart-casting below.
    val cachedFrostedWallpaper = cachedFrostedWallpaperState.value

    // Live Perspective Motion (iPhone 4 / iOS Tilt Parallax) preferences synced in real time
    val rootPrefs = remember(context) { context.getSharedPreferences("wippix_settings", Context.MODE_PRIVATE) }
    var parallaxEnabled by remember { mutableStateOf(rootPrefs.getBoolean("parallax_motion_enabled", true)) }
    var parallaxStrength by remember { mutableFloatStateOf(rootPrefs.getFloat("parallax_strength", 1.0f).coerceIn(0.2f, 2.0f)) }
    DisposableEffect(rootPrefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { sp, key ->
            if (key == "parallax_motion_enabled") parallaxEnabled = sp.getBoolean(key, true)
            if (key == "parallax_strength") parallaxStrength = sp.getFloat(key, 1.0f).coerceIn(0.2f, 2.0f)
        }
        rootPrefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { rootPrefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    // Live iOS MagSafe-style Charging Ring Burst when charger is plugged in
    var showChargingBurst by remember { mutableStateOf(false) }
    var liveChargePct by remember {
        mutableIntStateOf(
            runCatching {
                (context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager)
                    .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
            }.getOrDefault(80)
        )
    }
    DisposableEffect(context) {
        val chargeReceiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_POWER_CONNECTED -> {
                        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
                        val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(0, 100)
                        if (pct != null && pct >= 0) liveChargePct = pct
                        showChargingBurst = true
                    }
                    Intent.ACTION_POWER_DISCONNECTED -> {
                        showChargingBurst = false
                    }
                    Intent.ACTION_BATTERY_CHANGED -> {
                        val lvl = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                        val scl = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                        if (lvl >= 0) liveChargePct = ((lvl * 100) / scl).coerceIn(0, 100)
                    }
                }
            }
        }
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(chargeReceiver, f, Context.RECEIVER_EXPORTED)
            else @Suppress("DEPRECATION") context.registerReceiver(chargeReceiver, f)
        }
        onDispose { runCatching { context.unregisterReceiver(chargeReceiver) } }
    }
    LaunchedEffect(showChargingBurst) {
        if (showChargingBurst) {
            delay(2800L)
            showChargingBurst = false
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (wallpaper != null) {
            Image(
                bitmap = wallpaper,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val tilt = tiltState.value
                        val useParallax = parallaxEnabled && !reduceMotionSetting && !liteModeSetting
                        val depthScale = (if (useParallax) 1.12f else 1.04f) + effectiveDepth * 0.05f
                        scaleX = depthScale
                        scaleY = depthScale
                        translationX = (-wallpaperParallaxPages * 18.dp.toPx()).coerceIn(-48.dp.toPx(), 48.dp.toPx()) +
                            (if (useParallax) tilt.x * 28.dp.toPx() * parallaxStrength else 0f)
                        translationY = if (useParallax) tilt.y * 20.dp.toPx() * parallaxStrength else 0f
                    },
                contentScale = androidx.compose.ui.layout.ContentScale.Crop
            )
            // Zero-cost pre-blurred wallpaper cross-fade (0.0ms GPU cost vs expensive live RenderNode blur!)
            if (cachedFrostedWallpaper != null && !liteModeSetting && !reduceMotionSetting && effectiveDepth > 0.01f) {
                Image(
                    bitmap = cachedFrostedWallpaper,
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val depthScale = 1.10f + effectiveDepth * 0.05f
                            scaleX = depthScale
                            scaleY = depthScale
                            alpha = effectiveDepth.coerceIn(0f, 1f)
                        },
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                )
            }
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Color(0x16000000), 0.45f to Color(0x08000000), 1f to Color(0x44000000)
        )))

        DisposableEffect(activeScreen, showControlCentre, showNotificationCentre, iosStatusBarEnabled, setupRequired, showUpdateWelcome, context) {
            val activity = context as? ComponentActivity
            val controller = activity?.window?.let {
                WindowCompat.getInsetsController(it, it.decorView)
            }
            val replaceStatusBar = activeScreen == "home" && !showControlCentre && !showNotificationCentre &&
                iosStatusBarEnabled && !setupRequired && !showUpdateWelcome
            if (replaceStatusBar) {
                controller?.systemBarsBehavior =
                    androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller?.hide(WindowInsetsCompat.Type.statusBars())
            } else {
                controller?.show(WindowInsetsCompat.Type.statusBars())
            }
            onDispose { controller?.show(WindowInsetsCompat.Type.statusBars()) }
        }
        // Native Android 12+ hardware blur of the real system wallpaper behind Control Center,
        // Settings, Dynamic Island Settings, App Library, and Spotlight!
        // Sets BOTH setBackgroundBlurRadius AND FLAG_BLUR_BEHIND for full ColorOS / OxygenOS / OneUI / Pixel support.
        DisposableEffect(showControlCentre, showNotificationCentre, showLibrary, showSpotlight, showSettings, showDynamicIslandSettings, showDockSettings, showLockScreenSettings, showCustomizeIcons, liteModeSetting, context) {
            val window = (context as? ComponentActivity)?.window
            if (window != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val anySettingsOpen = showSettings || showDynamicIslandSettings || showDockSettings || showLockScreenSettings || showCustomizeIcons
                // Skip expensive real-time SurfaceFlinger window blur whenever our 0.0ms pre-blurred
                // wallpaper layer is active; only apply a lightweight blur when falling back to system wallpaper.
                val blurRadius = if (liteModeSetting || cachedFrostedWallpaper != null) 0 else when {
                    showControlCentre -> 32
                    showLibrary || showSpotlight || anySettingsOpen -> 26
                    else -> 0
                }
                runCatching {
                    window.setBackgroundBlurRadius(blurRadius)
                    val lp = window.attributes
                    if (blurRadius > 0) {
                        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                        lp.blurBehindRadius = blurRadius
                    } else {
                        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                        lp.blurBehindRadius = 0
                    }
                    window.attributes = lp
                }
            }
            onDispose {
                if (window != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    runCatching {
                        window.setBackgroundBlurRadius(0)
                        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                        val lp = window.attributes
                        lp.blurBehindRadius = 0
                        window.attributes = lp
                    }
                }
            }
        }
        val settingsDark = when (settingsTheme) { "Light" -> false; "Dark" -> true; else -> isSystemInDarkTheme() }
        CompositionLocalProvider(
            LocalWippixWallpaper provides wallpaper,
            LocalWippixIconAppearance provides iconAppearance,
            LocalWippixNotificationBadges provides notificationBadges,
            LocalWippixSettingsDark provides settingsDark,
            LocalWippixReduceMotion provides (reduceMotionSetting || liteModeSetting),
            LocalWippixLiteMode provides liteModeSetting,
            LocalWippixTilt provides tiltState
        ) {
        // Persistent Home Screen base layer: ZERO live RenderNode blur & ZERO root recompositions!
        // Smoothly fades to alpha=0 when covered by Settings/Library/Lock Screen so Android skips drawing it completely.
        val blockHomeTouches = anyOverlayActive || setupRequired || showUpdateWelcome || updateState.updateFlowActive
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val homeTilt = tiltState.value
                    val homeScale = 1f - effectiveDepth * 0.065f
                    scaleX = homeScale
                    scaleY = homeScale
                    val useHomeParallax = parallaxEnabled && !reduceMotionSetting && !liteModeSetting && effectiveDepth <= 0.1f
                    translationX = if (useHomeParallax) -homeTilt.x * 6.5.dp.toPx() * parallaxStrength else 0f
                    translationY = if (useHomeParallax) -homeTilt.y * 4.5.dp.toPx() * parallaxStrength else 0f
                    alpha = if (showNotificationCentre) 0f else (1f - effectiveDepth * 1.12f).coerceIn(0f, 1f)
                }
                .pointerInput(blockHomeTouches) {
                    if (blockHomeTouches) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
                }
        ) {
            IOSHomeScreen(
                apps = apps,
                onLaunch = { packageName, sourceBounds -> launchFromLauncher(packageName, sourceBounds) },
                protectedAppPackages = protectedAppPackages,
                onAppProtectionChanged = { packageName, protect ->
                    updateAppProtection(packageName, protect)
                },
                onOpenLibrary = { showLibrary = true },
                onOpenSpotlight = { showSpotlight = true },
                onOpenSettings = { showSettings = true },
                onOpenCustomizeIcons = { showCustomizeIcons = true },
                onIconAppearanceChanged = onIconAppearanceChanged,
                onOpenControlCentre = { showControlCentre = true },
                onOpenWippixAI = { showWippixAI = true },
                onSpotlightDragProgress = { liveSpotlightDrag = it },
                onControlCentreDragProgress = { liveControlCentreDrag = it },
                onLibraryDragProgress = { liveLibraryDrag = it },
                onWallpaperParallax = { wallpaperParallaxPages = it },
                dynamicIslandEnabled = dynamicIslandEnabled,
                useIosStatusBar = iosStatusBarEnabled,
                islandNotificationTitle = islandNotificationTitle,
                islandNotificationText = islandNotificationText,
                islandMediaTitle = islandMediaTitle,
                islandMediaArtist = islandMediaArtist,
                islandMediaPackage = islandMediaPackage,
                islandMediaPlaying = islandMediaPlaying,
                islandWidthDp = islandWidthDp,
                islandHeightDp = islandHeightDp,
                islandExpandedWidthDp = islandExpandedWidthDp,
                islandExpandedHeightDp = islandExpandedHeightDp,
                islandOffsetXDp = islandOffsetXDp,
                islandOffsetYDp = islandOffsetYDp,
                appOrder = appOrder,
                dockPackages = dockPackages,
                homeFolders = homeFolders,
                homePageCount = homePageCount,
                homePageAssignments = homePageAssignments,
                homeWidgetHeightDp = homeWidgetHeightDp,
                appWidgetHost = appWidgetHost,
                homeWidgetIds = homeWidgetIds,
                onAddWidget = onAddWidget,
                onRemoveWidget = onRemoveWidget,
                onWidgetOrderChanged = onWidgetOrderChanged,
                onAppOrderChanged = onAppOrderChanged,
                onDockPackagesChanged = onDockPackagesChanged,
                onHomeFoldersChanged = onHomeFoldersChanged,
                onHomePageCountChanged = onHomePageCountChanged,
                onHomePageAssignmentsChanged = onHomePageAssignmentsChanged
            )
        }

        // Interactive Spotlight overlay (tracks finger drag live + spring settle)
        AnimatedVisibility(
            visible = showSpotlight || liveSpotlightDrag > 0.02f,
            enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.96f, animationSpec = WippixSprings.sheet()),
            exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.97f, animationSpec = WippixSprings.sheet())
        ) {
            val dragAlpha = if (showSpotlight) 1f else liveSpotlightDrag.coerceIn(0f, 1f)
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .graphicsLayer {
                        alpha = dragAlpha
                        translationY = (1f - dragAlpha) * (-36.dp.toPx())
                    }
            ) {
                SpotlightSearchScreen(
                    apps,
                    { packageName -> launchFromLauncher(packageName, null) },
                    onAppInfo = { packageName -> runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply { data = Uri.parse("package:$packageName") }) } },
                    onClose = { showSpotlight = false; liveSpotlightDrag = 0f },
                    onOpenSettings = { showSpotlight = false; liveSpotlightDrag = 0f; showSettings = true }
                )
            }
        }

        // Interactive App Library overlay (slides up smoothly from bottom with finger drag)
        AnimatedVisibility(
            visible = showLibrary || liveLibraryDrag > 0.02f,
            enter = fadeIn(tween(160)) + slideInVertically(animationSpec = WippixSprings.sheet()) { it / 6 },
            exit = fadeOut(tween(140)) + slideOutVertically(animationSpec = WippixSprings.sheet()) { it / 6 }
        ) {
            val dragAlpha = if (showLibrary) 1f else liveLibraryDrag.coerceIn(0f, 1f)
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .graphicsLayer {
                        alpha = dragAlpha
                        translationY = (1f - dragAlpha) * 64.dp.toPx()
                    }
            ) {
                AppLibrary(
                    apps = apps,
                    onLaunch = { packageName -> launchFromLauncher(packageName, null) },
                    protectedAppPackages = protectedAppPackages,
                    onAppProtectionChanged = { packageName, protect ->
                        updateAppProtection(packageName, protect)
                    },
                    onAppInfo = { packageName ->
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.parse("package:$packageName")
                            })
                        }
                    },
                    onOpenSettings = { showLibrary = false; liveLibraryDrag = 0f; showSettings = true },
                    onClose = { showLibrary = false; liveLibraryDrag = 0f }
                )
            }
        }

        // Settings & customization sub-screens with spring transitions
        AnimatedVisibility(
            visible = activeOverlayScreen != null,
            enter = if (reduceMotionSetting) fadeIn(tween(1)) else
                fadeIn(tween(170)) + scaleIn(initialScale = 0.96f, animationSpec = WippixSprings.sheet()),
            exit = if (reduceMotionSetting) fadeOut(tween(1)) else
                fadeOut(tween(140)) + scaleOut(targetScale = 0.98f, animationSpec = WippixSprings.sheet())
        ) {
            AnimatedContent(
                targetState = activeOverlayScreen,
                transitionSpec = {
                    if (reduceMotionSetting) {
                        fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                    } else {
                        (fadeIn(tween((180 * animationSpeedSetting).toInt().coerceAtLeast(1))) +
                            scaleIn(initialScale = 0.975f, animationSpec = WippixSprings.sheet())) togetherWith
                            fadeOut(tween((130 * animationSpeedSetting).toInt().coerceAtLeast(1)))
                    }
                },
                label = "liquid-glass-settings-transitions"
            ) { screen ->
                when (screen) {
                    "island" -> DynamicIslandSettingsScreen(
                        enabled = dynamicIslandEnabled,
                        islandWidthDp = islandWidthDp,
                        islandHeightDp = islandHeightDp,
                        islandExpandedWidthDp = islandExpandedWidthDp,
                        islandExpandedHeightDp = islandExpandedHeightDp,
                        islandOffsetXDp = islandOffsetXDp,
                        islandOffsetYDp = islandOffsetYDp,
                        onEnabledChange = onDynamicIslandChanged,
                        onSizeChange = onIslandSizeChanged,
                        onExpandedSizeChange = onIslandExpandedSizeChanged,
                        onPositionChange = onIslandPositionChanged,
                        onBack = { showDynamicIslandSettings = false }
                    )
                    "dock-settings" -> DockSettingsScreen(
                        apps = apps,
                        selectedPackages = dockPackages,
                        onSelectionChanged = onDockPackagesChanged,
                        onBack = { showDockSettings = false }
                    )
                    "lock-screen" -> LockScreenCustomizer(
                        wallpaper = wallpaper,
                        onPickWallpaper = onPickWallpaper,
                        onBack = { showLockScreenSettings = false }
                    )
                    "customize-icons" -> CustomizeIconsScreen(
                        apps = apps,
                        customIconUris = customIconUris,
                        iconAppearance = iconAppearance,
                        onIconAppearanceChanged = onIconAppearanceChanged,
                        onCustomIconUriChanged = onCustomIconUriChanged,
                        onBack = { showCustomizeIcons = false }
                    )
                    "settings" -> SettingsScreen(
                        apps = apps,
                        dockPackages = dockPackages,
                        homeWidgetHeightDp = homeWidgetHeightDp,
                        onWidgetHeightChanged = onWidgetHeightChanged,
                        onOpenDockSettings = { showDockSettings = true },
                        onOpenLockScreenSettings = { showLockScreenSettings = true },
                        iconAppearance = iconAppearance,
                        onIconAppearanceChanged = onIconAppearanceChanged,
                        settingsTheme = settingsTheme,
                        onSettingsThemeChanged = onSettingsThemeChanged,
                        onMotionSettingsChanged = { reduce, speed ->
                            reduceMotionSetting = reduce
                            animationSpeedSetting = speed
                        },
                        liteMode = liteModeSetting,
                        onLiteModeChanged = { enabled ->
                            liteModeSetting = enabled
                            animationPrefs.edit().putBoolean("lite_performance_mode", enabled).apply()
                        },
                        appVersion = appVersion,
                        updateState = updateState,
                        dynamicIslandEnabled = dynamicIslandEnabled,
                        iosStatusBarEnabled = iosStatusBarEnabled,
                        onIosStatusBarEnabledChanged = { enabled ->
                            iosStatusBarEnabled = enabled
                            animationPrefs.edit().putBoolean("ios_status_bar_enabled", enabled).apply()
                        },
                        onBack = { showSettings = false },
                        onOpenDynamicIsland = { showDynamicIslandSettings = true },
                        onOpenCustomizeIcons = { showCustomizeIcons = true },
                        onCheckUpdates = onCheckUpdates,
                        onDownloadUpdate = onDownloadUpdate,
                        onInstallUpdate = onInstallUpdate,
                        onChooseBuiltinWallpaper = onChooseBuiltinWallpaper,
                        onPickWallpaper = onPickWallpaper,
                        onResetWallpaper = onResetWallpaper,
                        onPickLockWallpaper = onPickLockWallpaper,
                        onResetLockWallpaper = onResetLockWallpaper,
                        onApplyLockScreenWallpaper = onApplyLockScreenWallpaper,
                        onOpenCursed000 = { showSettings = false; showCursed000 = true },
                        onRerunSetup = { showSettings = false; onRerunSetup() }
                    )
                    else -> Unit
                }
            }
        }

        // Smooth 1:1 Control Centre pull-down + spring settle (zero snapping on finger release!)
        val ccTargetProgress = if (showControlCentre) 1f else liveControlCentreDrag.coerceIn(0f, 1f)
        val smoothControlCentreProgress by animateFloatAsState(
            targetValue = ccTargetProgress,
            animationSpec = if (liveControlCentreDrag > 0.005f && !showControlCentre) {
                androidx.compose.animation.core.snap()
            } else if (reduceMotionSetting) {
                tween(1)
            } else {
                WippixSprings.controlCenter()
            },
            label = "control-centre-smooth-swipe"
        )
        if (smoothControlCentreProgress > 0.005f || showControlCentre) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .graphicsLayer {
                        val p = smoothControlCentreProgress.coerceIn(0f, 1f)
                        alpha = p
                        val s = 0.94f + p * 0.06f
                        scaleX = s
                        scaleY = s
                        translationY = (1f - p) * (-120.dp.toPx())
                    }
            ) {
                ControlCentreScreen(
                    mediaTitle = islandMediaTitle,
                    mediaArtist = islandMediaArtist,
                    mediaPackage = islandMediaPackage,
                    mediaPlaying = islandMediaPlaying,
                    onOpenMediaApp = { packageName -> launchFromLauncher(packageName, null) },
                    onOpenWippixSettings = { showControlCentre = false; liveControlCentreDrag = 0f; showSettings = true },
                    onBack = { showControlCentre = false; liveControlCentreDrag = 0f }
                )
            }
        }

        // Interactive Notification Centre overlay (tracks top-edge pull 1:1 + spring settle)
        AnimatedVisibility(
            visible = showNotificationCentre || liveNotificationDrag > 0.02f,
            enter = slideInVertically(initialOffsetY = { -it / 3 }, animationSpec = WippixSprings.sheet()) + fadeIn(tween(180)),
            exit = slideOutVertically(targetOffsetY = { -it / 3 }, animationSpec = WippixSprings.sheet()) + fadeOut(tween(150))
        ) {
            val dragProgress = if (showNotificationCentre) 1f else liveNotificationDrag.coerceIn(0f, 1f)
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = dragProgress
                        translationY = (1f - dragProgress) * (-180.dp.toPx())
                    }
            ) {
                NotificationCentreScreen(
                    notificationJson = notificationSnapshot,
                    lockWallpaper = lockWallpaper ?: wallpaper,
                    onBack = { showNotificationCentre = false; liveNotificationDrag = 0f },
                    onCustomizeLockScreen = {
                        showNotificationCentre = false
                        liveNotificationDrag = 0f
                        showLockScreenSettings = true
                    },
                    onPickLockWallpaper = onPickLockWallpaper,
                    onOpenApp = { appPackage ->
                        launchFromLauncher(appPackage, null)
                        showNotificationCentre = false
                        liveNotificationDrag = 0f
                    }
                )
            }
        }
        // iOS 27 Siri-inspired Wippix AI overlay (emerging from Dynamic Island)
        AnimatedVisibility(
            visible = showWippixAI,
            enter = fadeIn(tween(170)) + scaleIn(initialScale = 0.94f, animationSpec = WippixSprings.bouncyPop()),
            exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.96f, animationSpec = WippixSprings.sheet())
        ) {
            WippixAIOverlay(
                apps = apps,
                onLaunchApp = { pkg -> launchFromLauncher(pkg, null) },
                onOpenSettings = { showWippixAI = false; showSettings = true },
                onOpenCursed000 = { showWippixAI = false; showCursed000 = true },
                onDismiss = { showWippixAI = false }
            )
        }
        // Hidden Easter Egg: Wippix 0.0.0 (Cursed Edition) + Playable Minecraft 0.0.0
        AnimatedVisibility(
            visible = showCursed000,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(150))
        ) {
            WippixCursedZeroZeroZeroOverlay(
                currentVersion = appVersion,
                onExit = { showCursed000 = false }
            )
        }
        }
        if (!showNotificationCentre && !showControlCentre && !showWippixAI && !setupRequired) {
            Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(32.dp)) {
                // Left 65%: Smooth Notification Centre pull-down
                Box(Modifier.weight(0.65f).fillMaxHeight()
                    .pointerInput(Unit) {
                        var drag = 0f
                        detectVerticalDragGestures(
                            onVerticalDrag = { change, amount ->
                                drag = (drag + amount).coerceAtLeast(0f)
                                liveNotificationDrag = (drag / 140.dp.toPx()).coerceIn(0f, 1f)
                                change.consume()
                            },
                            onDragEnd = {
                                if (drag > 42.dp.toPx()) {
                                    WippixHaptics.confirm(view)
                                    showNotificationCentre = true
                                }
                                liveNotificationDrag = 0f
                                drag = 0f
                            },
                            onDragCancel = {
                                liveNotificationDrag = 0f
                                drag = 0f
                            }
                        )
                    })
                // Right 35%: Smooth 1:1 Control Centre pull-down from top-right corner
                Box(Modifier.weight(0.35f).fillMaxHeight()
                    .pointerInput(Unit) {
                        var drag = 0f
                        detectVerticalDragGestures(
                            onVerticalDrag = { change, amount ->
                                drag = (drag + amount).coerceAtLeast(0f)
                                liveControlCentreDrag = (drag / 160.dp.toPx()).coerceIn(0f, 1f)
                                change.consume()
                            },
                            onDragEnd = {
                                if (drag > 44.dp.toPx()) {
                                    WippixHaptics.confirm(view)
                                    showControlCentre = true
                                }
                                liveControlCentreDrag = 0f
                                drag = 0f
                            },
                            onDragCancel = {
                                liveControlCentreDrag = 0f
                                drag = 0f
                            }
                        )
                    })
            }
        }
        // Persistent root iOS 27 Dynamic Island: ALWAYS visible across Home, Edit Mode, Settings,
        // Dynamic Island Settings, App Library, Control Centre, and Lock Screen — and NEVER duplicates
        // when WippixIslandOverlayService is active (refreshes immediately on ON_RESUME too!).
        var accessibilityRefreshTick by remember { mutableIntStateOf(0) }
        val rootLifecycleOwner = context as? androidx.lifecycle.LifecycleOwner
        DisposableEffect(rootLifecycleOwner) {
            val obs = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) accessibilityRefreshTick++
            }
            rootLifecycleOwner?.lifecycle?.addObserver(obs)
            onDispose { rootLifecycleOwner?.lifecycle?.removeObserver(obs) }
        }
        val rootSystemIslandActive = remember(context, dynamicIslandEnabled, activeScreen, accessibilityRefreshTick) {
            runCatching {
                val enabledServices = Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                ).orEmpty()
                enabledServices.contains("WippixIslandOverlayService", ignoreCase = true)
            }.getOrDefault(false)
        }
        if (dynamicIslandEnabled && !setupRequired && !showCursed000 && !showWippixAI) {
            IOS27InteractiveDynamicIsland(
                mediaTitle = islandMediaTitle,
                mediaArtist = islandMediaArtist,
                mediaPackage = islandMediaPackage,
                mediaPlaying = islandMediaPlaying,
                hasSystemOverlay = rootSystemIslandActive,
                idleWidthDp = islandWidthDp,
                idleHeightDp = islandHeightDp,
                offsetXDp = islandOffsetXDp,
                offsetYDp = islandOffsetYDp,
                onOpenWippixAI = { showWippixAI = true },
                onOpenMediaApp = { pkg -> launchFromLauncher(pkg, null) },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 6.dp, start = 10.dp, end = 10.dp)
            )
        }
        WippixChargingBurstOverlay(
            visible = showChargingBurst && !setupRequired,
            batteryPct = liveChargePct,
            onDismiss = { showChargingBurst = false }
        )
        CompositionLocalProvider(
            LocalWippixWallpaper provides wallpaper,
            LocalWippixIconAppearance provides iconAppearance,
            LocalWippixNotificationBadges provides notificationBadges,
            LocalWippixSettingsDark provides settingsDark,
            LocalWippixReduceMotion provides reduceMotionSetting
        ) {
            if (setupRequired) {
                SetupWizardOverlay(
                    version = appVersion,
                    onPickWallpaper = onPickWallpaper,
                    onChooseBuiltinWallpaper = onChooseBuiltinWallpaper,
                    onKeepCurrentWallpaper = onResetWallpaper,
                    onFinished = onSetupFinished
                )
            }
            if (showUpdateWelcome && !setupRequired) {
                WippixUpdateWelcome(
                    version = appVersion,
                    previousVersion = updateWelcomeFromVersion,
                    onContinue = onDismissUpdateWelcome
                )
            }
            if (updateState.updateFlowActive) {
                WippixUpdateExperience(
                    updateState = updateState,
                    onDone = onDismissUpdateExperience,
                    onInstallUpdate = onInstallUpdate
                )
            }
        }
    }
}

@Composable
private fun IOSHomeScreen(
    apps: List<LauncherApp>, onLaunch: (String, androidx.compose.ui.geometry.Rect?) -> Unit,
    protectedAppPackages: Set<String>, onAppProtectionChanged: (String, Boolean) -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenSpotlight: () -> Unit, onOpenSettings: () -> Unit, onOpenControlCentre: () -> Unit, onOpenCustomizeIcons: () -> Unit,
    onIconAppearanceChanged: (String) -> Unit = {},
    onOpenWippixAI: () -> Unit = {},
    onSpotlightDragProgress: (Float) -> Unit = {},
    onControlCentreDragProgress: (Float) -> Unit = {},
    onLibraryDragProgress: (Float) -> Unit = {},
    onWallpaperParallax: (Float) -> Unit = {},
    dynamicIslandEnabled: Boolean,
    useIosStatusBar: Boolean,
    islandNotificationTitle: String, islandNotificationText: String,
    islandMediaTitle: String, islandMediaArtist: String, islandMediaPackage: String, islandMediaPlaying: Boolean,
    islandWidthDp: Float, islandHeightDp: Float,
    islandExpandedWidthDp: Float, islandExpandedHeightDp: Float,
    islandOffsetXDp: Float, islandOffsetYDp: Float,
    appOrder: List<String>, dockPackages: List<String>, homeFolders: List<HomeFolder>,
    homePageCount: Int, homePageAssignments: Map<String, Int>, homeWidgetHeightDp: Float,
    appWidgetHost: AppWidgetHost, homeWidgetIds: List<Int>,
    onAddWidget: () -> Unit, onRemoveWidget: (Int) -> Unit,
    onWidgetOrderChanged: (List<Int>) -> Unit,
    onAppOrderChanged: (List<String>) -> Unit,
    onDockPackagesChanged: (List<String>) -> Unit,
    onHomeFoldersChanged: (List<HomeFolder>) -> Unit,
    onHomePageCountChanged: (Int) -> Unit,
    onHomePageAssignmentsChanged: (Map<String, Int>) -> Unit
) {
    var editing by remember { mutableStateOf(false) }
    var showEditMenu by remember { mutableStateOf(false) }
    var showQuickCustomizeSheet by remember { mutableStateOf(false) }
    var showPageManager by remember { mutableStateOf(false) }
    var openedFolderId by remember { mutableStateOf<String?>(null) }
    var selectedHomeApp by remember { mutableStateOf<LauncherApp?>(null) }
    var selectedDockApp by remember { mutableStateOf<LauncherApp?>(null) }
    var showGridSettings by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val view = LocalView.current
    val gridPrefs = remember(context) { context.getSharedPreferences("wippix_settings", android.content.Context.MODE_PRIVATE) }
    var dockIconSize by remember { mutableFloatStateOf(gridPrefs.getFloat("dock_icon_size", 57f).coerceIn(42f, 58f)) }
    var dockSpacing by remember { mutableFloatStateOf(gridPrefs.getFloat("dock_spacing", 5f).coerceIn(0f, 10f)) }
    var dockOpacity by remember { mutableFloatStateOf(gridPrefs.getFloat("dock_opacity", 0.92f).coerceIn(0.55f, 1f)) }
    var dockCorner by remember { mutableFloatStateOf(gridPrefs.getFloat("dock_corner", 34f).coerceIn(22f, 40f)) }
    var glassOpacity by remember { mutableFloatStateOf(gridPrefs.getFloat("glass_opacity", 0.88f).coerceIn(0.35f, 1f)) }
    var glassTint by remember { mutableStateOf(gridPrefs.getString("glass_tint", "warm").orEmpty().ifBlank { "warm" }) }
    var hideHomeLabels by remember { mutableStateOf(gridPrefs.getBoolean("home_hide_labels", false)) }
    var gridColumns by remember { mutableIntStateOf(gridPrefs.getInt("home_grid_columns", 4).coerceIn(3, 6)) }
    var gridRows by remember { mutableIntStateOf(gridPrefs.getInt("home_grid_rows", 4).coerceIn(3, 6)) }
    var hiddenHomeApps by remember { mutableStateOf(gridPrefs.getString("home_hidden_apps", "").orEmpty().split("|").filter { it.isNotBlank() }.toSet()) }
    val appBounds = remember { mutableStateMapOf<String, androidx.compose.ui.geometry.Rect>() }
    var dockBounds by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    var homeGridBounds by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    val visibleHomeApps = remember(apps, hiddenHomeApps) { apps.filterNot { it.packageName in hiddenHomeApps } }
    val orderedApps = remember(visibleHomeApps, appOrder) {
        val byPackage = visibleHomeApps.associateBy { it.packageName }
        appOrder.mapNotNull { byPackage[it] } + visibleHomeApps.filterNot { it.packageName in appOrder }
    }
    // Page zero reserves one compact widget row, like the iOS Home Screen.
    // Later pages use the full grid.
    val folderPackages = homeFolders.flatMap { it.packages }.toSet()
    val gridEntries = remember(orderedApps, homeFolders) {
        val foldersByAnchor = homeFolders.associateBy { it.id }
        orderedApps.filter { it.packageName !in folderPackages || foldersByAnchor.containsKey(it.packageName) }
            .map { app -> foldersByAnchor[app.packageName]?.let { HomeGridEntry(folder = it) } ?: HomeGridEntry(app = app) }
    }
    val firstPageCapacity = gridColumns * gridRows
    val laterPageRows = (gridRows + 2).coerceAtLeast(5)
    val laterPageCapacity = gridColumns * laterPageRows
    fun entryKey(entry: HomeGridEntry): String = entry.app?.packageName ?: "folder:${entry.folder!!.id}"
    val effectivePageAssignments = remember(gridEntries, homePageAssignments, gridColumns, gridRows) {
        gridEntries.mapIndexed { index, entry ->
            val key = entryKey(entry)
            key to (homePageAssignments[key] ?: if (index < firstPageCapacity) 0
                else 1 + ((index - firstPageCapacity) / laterPageCapacity))
        }.toMap()
    }

    // Keep persisted page assignments aligned with the apps and folders that
    // still exist, and prevent stale assignments from pointing past the page list.
    LaunchedEffect(gridEntries, homePageAssignments, homePageCount) {
        val validKeys = gridEntries.mapTo(HashSet()) { entryKey(it) }
        val lastAvailablePage = (homePageCount - 1).coerceAtLeast(0)
        val cleanedAssignments = homePageAssignments
            .filterKeys { it in validKeys }
            .mapValues { (_, assignedPage) -> assignedPage.coerceIn(0, lastAvailablePage) }
        if (cleanedAssignments != homePageAssignments) {
            onHomePageAssignmentsChanged(cleanedAssignments)
        }
    }
    val entriesByPage = remember(gridEntries, effectivePageAssignments) {
        gridEntries.groupBy { entry -> effectivePageAssignments[entryKey(entry)] ?: 0 }
    }
    val contentPageCount = maxOf(1, (effectivePageAssignments.values.maxOrNull() ?: 0) + 1)
    val pageCount = maxOf(contentPageCount, homePageCount.coerceAtLeast(1))
    val pagerState = androidx.compose.foundation.pager.rememberPagerState(pageCount = { pageCount })
    val homePagerFling = androidx.compose.foundation.pager.PagerDefaults.flingBehavior(
        state = pagerState,
        pagerSnapDistance = androidx.compose.foundation.pager.PagerSnapDistance.atMost(1),
        snapAnimationSpec = WippixSprings.pageSnap()
    )
    val page = pagerState.currentPage
    var lastSettledHomePage by remember { mutableIntStateOf(0) }
    LaunchedEffect(pagerState.settledPage) {
        if (pagerState.settledPage != lastSettledHomePage) {
            lastSettledHomePage = pagerState.settledPage
            WippixHaptics.tick(view)
        }
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage + pagerState.currentPageOffsetFraction }
            .collect { offset -> onWallpaperParallax(offset) }
    }
    LaunchedEffect(page) {
        appBounds.keys.filter { !it.startsWith("dock:") && !it.startsWith("page:") }
            .forEach { appBounds.remove(it) }
    }
    val dockApps = dockPackages.mapNotNull { pkg -> apps.firstOrNull { it.packageName == pkg } }.take(4)

    fun moveHomeEntryToPage(key: String, destinationPage: Int) {
        val target = gridEntries.firstOrNull { entryKey(it) == key } ?: return
        val currentPage = effectivePageAssignments[key] ?: 0
        if (currentPage == destinationPage || destinationPage !in 0 until pageCount) return
        val capacity = if (destinationPage == 0) firstPageCapacity else laterPageCapacity
        val occupied = entriesByPage[destinationPage].orEmpty().count { entryKey(it) != key }
        if (occupied >= capacity) return
        val updated = effectivePageAssignments.toMutableMap()
        updated[key] = destinationPage
        onHomePageAssignmentsChanged(updated)
    }

    fun removeEmptyPage(pageIndex: Int) {
        if (pageIndex <= 0 || pageIndex >= pageCount) return
        if (entriesByPage[pageIndex].orEmpty().isNotEmpty()) return
        val updated = effectivePageAssignments.mapValues { (_, assignedPage) ->
            if (assignedPage > pageIndex) assignedPage - 1 else assignedPage
        }
        onHomePageAssignmentsChanged(updated)
        onHomePageCountChanged((pageCount - 1).coerceAtLeast(1))
    }

    fun finishDockAppMove(packageName: String, delta: Offset) {
        val source = appBounds["dock:$packageName"] ?: return
        val dropPoint = source.center + delta
        if (dockBounds.contains(dropPoint)) {
            val targetPackage = appBounds.entries.firstOrNull {
                it.key.startsWith("dock:") && it.key != "dock:$packageName" && it.value.contains(dropPoint)
            }?.key?.removePrefix("dock:")
            val reordered = dockPackages.toMutableList()
            val from = reordered.indexOf(packageName)
            if (from < 0) return
            reordered.removeAt(from)
            val target = targetPackage?.let { reordered.indexOf(it) } ?: -1
            if (target >= 0) reordered.add(target, packageName) else reordered.add(packageName)
            if (reordered != dockPackages) {
                WippixHaptics.confirm(view)
                onDockPackagesChanged(reordered.take(4))
            }
        } else if (homeGridBounds.contains(dropPoint)) {
            WippixHaptics.confirm(view)
            onDockPackagesChanged(dockPackages.filterNot { it == packageName })
        }
    }

    fun finishHomeFolderMove(folderId: String, delta: Offset) {
        val source = appBounds["folder:$folderId"] ?: return
        val dropPoint = source.center + delta
        val pageTarget = appBounds.entries.firstOrNull {
            it.key.startsWith("page:") && it.value.contains(dropPoint)
        }?.key?.removePrefix("page:")?.toIntOrNull()
        if (pageTarget != null) {
            moveHomeEntryToPage("folder:$folderId", pageTarget)
        }
    }

    fun finishHomeAppMove(packageName: String, delta: Offset) {
        val source = appBounds[packageName] ?: return
        val dropPoint = source.center + delta
        val pageTarget = appBounds.entries.firstOrNull {
            it.key.startsWith("page:") && it.value.contains(dropPoint)
        }?.key?.removePrefix("page:")?.toIntOrNull()
        if (pageTarget != null) {
            moveHomeEntryToPage(packageName, pageTarget)
            return
        }
        if (dockBounds != androidx.compose.ui.geometry.Rect.Zero && dockBounds.inflate(36f).contains(dropPoint)) {
            val dockEntries = appBounds.entries.filter { it.key.startsWith("dock:") }
            val closestDockPackage = dockEntries.minByOrNull { (_, rect) ->
                kotlin.math.abs(rect.center.x - dropPoint.x)
            }?.key?.removePrefix("dock:")
            val updatedDock = dockPackages.toMutableList()
            if (packageName !in updatedDock) {
                if (updatedDock.size < 4) {
                    val insertIdx = closestDockPackage?.let { updatedDock.indexOf(it) } ?: updatedDock.size
                    updatedDock.add(insertIdx.coerceIn(0, updatedDock.size), packageName)
                } else if (closestDockPackage != null) {
                    // Authentic iOS 27 swap: dropping a Home Screen app onto a full Dock replaces the icon under your finger
                    val targetIndex = updatedDock.indexOf(closestDockPackage)
                    if (targetIndex >= 0) updatedDock[targetIndex] = packageName
                }
            } else if (closestDockPackage != null && closestDockPackage != packageName) {
                val from = updatedDock.indexOf(packageName)
                val to = updatedDock.indexOf(closestDockPackage)
                if (from >= 0 && to >= 0) {
                    updatedDock.removeAt(from)
                    updatedDock.add(to.coerceIn(0, updatedDock.size), packageName)
                }
            }
            if (updatedDock != dockPackages) {
                WippixHaptics.confirm(view)
                onDockPackagesChanged(updatedDock.take(4))
            }
            return
        }
        val folderTarget = appBounds.entries.firstOrNull {
            it.key.startsWith("folder:") && it.value.contains(dropPoint)
        }?.key?.removePrefix("folder:")
        if (folderTarget != null) {
            val folder = homeFolders.firstOrNull { it.id == folderTarget } ?: return
            if (packageName !in folder.packages) {
                WippixHaptics.confirm(view)
                onHomeFoldersChanged(homeFolders.map { if (it.id == folder.id) it.copy(packages = it.packages + packageName) else it })
            }
            return
        }
        val targetKey = appBounds.entries.firstOrNull {
            it.key != packageName && !it.key.startsWith("dock:") && it.value.contains(dropPoint)
        }?.key ?: return
        if (targetKey.startsWith("folder:")) return
        val targetPackage = targetKey
        if (targetPackage != packageName && targetPackage !in folderPackages) {
            WippixHaptics.confirm(view)
            val folder = HomeFolder(targetPackage, "Folder", listOf(targetPackage, packageName).distinct())
            onHomeFoldersChanged(homeFolders + folder)
            return
        }
        val reordered = orderedApps.toMutableList()
        val from = reordered.indexOfFirst { it.packageName == packageName }
        val to = reordered.indexOfFirst { it.packageName == targetPackage }
        if (from >= 0 && to >= 0 && from != to) {
            WippixHaptics.confirm(view)
            val moved = reordered.removeAt(from)
            reordered.add(to.coerceIn(0, reordered.size), moved)
            onAppOrderChanged(reordered.map { it.packageName })
        }
    }

    var pendingRemoveApp by remember { mutableStateOf<LauncherApp?>(null) }

    fun removeAppFromHome(packageName: String) {
        runCatching {
            hiddenHomeApps = hiddenHomeApps + packageName
            gridPrefs.edit().putString("home_hidden_apps", hiddenHomeApps.joinToString("|")).apply()
            onHomeFoldersChanged(homeFolders.mapNotNull { folder ->
                val remaining = folder.packages - packageName
                if (remaining.size >= 2) folder.copy(packages = remaining) else null
            })
        }
    }

    fun uninstallAppSafely(packageName: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            runCatching {
                val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
            }.onFailure {
                Toast.makeText(context, "Couldn't open uninstall screen", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val appToRemove = pendingRemoveApp
    if (appToRemove != null) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { pendingRemoveApp = null }) {
            LiquidGlassPanel(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                dockStyle = true,
                cornerRadiusDp = 26f,
                tintOverride = Color(0xFF141824),
                tintAlphaOverride = 0.78f
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Remove \"${appToRemove.label}\"?",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Removing from Home Screen keeps the app in your App Library, or you can uninstall it completely.",
                        color = Color.White.copy(alpha = 0.74f),
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(2.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFFFF3B30))
                            .clickable {
                                val pkg = appToRemove.packageName
                                pendingRemoveApp = null
                                WippixHaptics.reject(view)
                                uninstallAppSafely(pkg)
                            }
                            .padding(vertical = 13.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Delete App (Uninstall)", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                            .clickable {
                                val pkg = appToRemove.packageName
                                pendingRemoveApp = null
                                WippixHaptics.tap(view)
                                removeAppFromHome(pkg)
                            }
                            .padding(vertical = 13.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Remove from Home Screen", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Text(
                        "Cancel",
                        color = Color.White.copy(alpha = 0.68f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clickable { pendingRemoveApp = null }
                            .padding(vertical = 6.dp)
                    )
                }
            }
        }
    }

    val currentEditing by androidx.compose.runtime.rememberUpdatedState(editing)
    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(
                    onLongPress = {
                        if (!currentEditing) {
                            WippixHaptics.longPress(view)
                            editing = true
                        }
                    },
                    onTap = {
                        if (showQuickCustomizeSheet) showQuickCustomizeSheet = false
                        if (showEditMenu) showEditMenu = false
                    }
                )
            }
    ) {
    Column(
        Modifier.fillMaxSize().then(if (useIosStatusBar) Modifier else Modifier.statusBarsPadding())
            .navigationBarsPadding()
            .padding(horizontal = 18.dp)
            .pointerInput(onOpenLibrary, onOpenControlCentre, onOpenSpotlight) {
                var verticalDistance = 0f
                var startedInControlCentreCorner = false
                detectVerticalDragGestures(
                    onDragStart = { start ->
                        verticalDistance = 0f
                        startedInControlCentreCorner =
                            start.x >= size.width - 132.dp.toPx() && start.y <= 136.dp.toPx()
                    },
                    onVerticalDrag = { change, amount ->
                        verticalDistance += amount
                        val dragSpan = 160.dp.toPx()
                        if (verticalDistance > 0f) {
                            val p = (verticalDistance / dragSpan).coerceIn(0f, 1f)
                            if (startedInControlCentreCorner && gridPrefs.getBoolean("control_centre_enabled", true)) {
                                onControlCentreDragProgress(p)
                                onSpotlightDragProgress(0f)
                            } else if (!startedInControlCentreCorner) {
                                onSpotlightDragProgress(p)
                                onControlCentreDragProgress(0f)
                            }
                            onLibraryDragProgress(0f)
                        } else {
                            val p = (-verticalDistance / dragSpan).coerceIn(0f, 1f)
                            onLibraryDragProgress(p)
                            onSpotlightDragProgress(0f)
                            onControlCentreDragProgress(0f)
                        }
                        change.consume()
                    },
                    onDragEnd = {
                        val triggerPx = 56.dp.toPx()
                        if (verticalDistance > triggerPx && startedInControlCentreCorner &&
                            gridPrefs.getBoolean("control_centre_enabled", true)
                        ) {
                            WippixHaptics.confirm(view)
                            onOpenControlCentre()
                        } else if (verticalDistance < -triggerPx) {
                            WippixHaptics.confirm(view)
                            onOpenLibrary()
                        } else if (verticalDistance > triggerPx && !startedInControlCentreCorner) {
                            WippixHaptics.confirm(view)
                            onOpenSpotlight()
                        }
                        onSpotlightDragProgress(0f)
                        onControlCentreDragProgress(0f)
                        onLibraryDragProgress(0f)
                        verticalDistance = 0f
                        startedInControlCentreCorner = false
                    },
                    onDragCancel = {
                        onSpotlightDragProgress(0f)
                        onControlCentreDragProgress(0f)
                        onLibraryDragProgress(0f)
                        verticalDistance = 0f
                        startedInControlCentreCorner = false
                    }
                )
            },
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (useIosStatusBar) {
            IOSStatusBar(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .height(26.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        WippixHaptics.tap(view)
                        onOpenWippixAI()
                    }
            )
        } else {
            Spacer(Modifier.height(4.dp))
        }


        if (apps.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("Loading your apps…", color = Color.White, fontSize = 13.sp)
            }
        } else {
            val editTopInset by androidx.compose.animation.core.animateDpAsState(
                targetValue = if (editing) 38.dp else 0.dp,
                animationSpec = WippixSprings.gentle(),
                label = "edit-mode-top-inset"
            )
            androidx.compose.foundation.pager.HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(top = editTopInset.coerceAtLeast(0.dp))
                    .onGloballyPositioned { homeGridBounds = it.boundsInRoot() },
                userScrollEnabled = true,
                // Compose only visible pages to reduce layout and icon-rendering work while swiping.
                beyondViewportPageCount = 0,
                flingBehavior = homePagerFling
            ) { visiblePage ->
                val visibleEntries = entriesByPage[visiblePage].orEmpty()
                Column(
                    Modifier.fillMaxSize().graphicsLayer {
                        val pageOffset = ((pagerState.currentPage - visiblePage) + pagerState.currentPageOffsetFraction)
                            .coerceIn(-1f, 1f)
                        val absOffset = kotlin.math.abs(pageOffset)
                        val pageScale = 1f - absOffset * 0.055f
                        scaleX = pageScale
                        scaleY = pageScale
                        alpha = 1f - absOffset * 0.16f
                    },
                    verticalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    // Keep the compact widget row inside page zero so pager measurement stays stable.
                    if (visiblePage == 0) {
                        HomeWidgetsSection(
                            appWidgetHost = appWidgetHost,
                            homeWidgetIds = homeWidgetIds,
                            widgetHeightDp = homeWidgetHeightDp,
                            editing = editing,
                            onRemoveWidget = onRemoveWidget,
                            onReorderWidgets = onWidgetOrderChanged
                        )
                    }
                    // A fixed grid avoids nested lazy-scroll gesture handling inside the pager.
                    // Each page has a fixed number of rows, so horizontal swipes belong to the pager.
                    Column(
                        Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val rowCount = if (visiblePage == 0) gridRows else laterPageRows
                        repeat(rowCount) { rowIndex ->
                            Row(
                                Modifier.weight(1f).fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                repeat(gridColumns) { columnIndex ->
                                    val entry = visibleEntries.getOrNull(rowIndex * gridColumns + columnIndex)
                                    val cellKey = entry?.app?.packageName ?: entry?.folder?.id?.let { "f:$it" } ?: "e:$visiblePage:$rowIndex:$columnIndex"
                                    androidx.compose.runtime.key(cellKey) {
                                    Box(
                                        Modifier.weight(1f).fillMaxHeight(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (entry?.folder != null) {
                                            val folder = entry.folder
                                            val members = folder.packages.mapNotNull { pkg ->
                                                apps.firstOrNull { it.packageName == pkg }
                                            }
                                            IOSFolderIcon(
                                                folder, members, editing,
                                                onClick = {
                                                    WippixHaptics.tap(view)
                                                    openedFolderId = folder.id
                                                },
                                                onPosition = { appBounds["folder:${folder.id}"] = it },
                                                onMove = { delta -> finishHomeFolderMove(folder.id, delta) },
                                                onLongPress = {
                                                    WippixHaptics.longPress(view)
                                                    editing = true
                                                }
                                            )
                                        } else if (entry?.app != null) {
                                            val app = entry.app
                                            IOSAppIcon(
                                                app = app,
                                                editing = editing,
                                                hideLabel = hideHomeLabels,
                                                onClick = { if (!editing) onLaunch(app.packageName, appBounds[app.packageName]) },
                                                onPosition = { appBounds[app.packageName] = it },
                                                onMove = { delta -> finishHomeAppMove(app.packageName, delta) },
                                                onContextMenu = { selectedHomeApp = app },
                                                onRemoveFromHome = { _ ->
                                                    WippixHaptics.tap(view)
                                                    pendingRemoveApp = app
                                                }
                                            )
                                            if (selectedHomeApp?.packageName == app.packageName) {
                                                HomeAppContextMenu(
                                                    app = app,
                                                    protected = app.packageName in protectedAppPackages,
                                                    onDismiss = { selectedHomeApp = null },
                                                    onOpen = {
                                                        selectedHomeApp = null
                                                        onLaunch(app.packageName, appBounds[app.packageName])
                                                    },
                                                    onAppInfo = {
                                                        selectedHomeApp = null
                                                        runCatching {
                                                            context.startActivity(
                                                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                                    data = Uri.parse("package:${app.packageName}")
                                                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                                }
                                                            )
                                                        }
                                                    },
                                                    onToggleProtection = {
                                                        onAppProtectionChanged(
                                                            app.packageName,
                                                            app.packageName !in protectedAppPackages
                                                        )
                                                        selectedHomeApp = null
                                                    },
                                                    onEditHomeScreen = {
                                                        selectedHomeApp = null
                                                        editing = true
                                                    },
                                                    onRemoveFromHome = {
                                                        selectedHomeApp = null
                                                        pendingRemoveApp = app
                                                    }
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
            }
        }

        // Compact iOS 27 page dots + floating Liquid Glass Search pill
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (pageCount > 1) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(pageCount) { index ->
                        val active = page == index
                        val indicatorWidth by androidx.compose.animation.core.animateDpAsState(
                            targetValue = if (active) 7.dp else 6.dp,
                            animationSpec = androidx.compose.animation.core.spring(
                                dampingRatio = 0.82f, stiffness = 520f
                            ),
                            label = "home-page-indicator-width"
                        )
                        val indicatorAlpha by androidx.compose.animation.core.animateFloatAsState(
                            targetValue = if (active) 1f else 0.40f,
                            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                            label = "home-page-indicator-alpha"
                        )
                        Box(
                            Modifier.size(16.dp)
                                .onGloballyPositioned { appBounds["page:$index"] = it.boundsInRoot() },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                Modifier.width(indicatorWidth).height(6.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = indicatorAlpha))
                            )
                        }
                    }
                }
            }

            // Authentic compact centered iOS 27 Liquid Glass Search pill + Wippix AI Sparkle pill
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidGlassPanel(
                    modifier = Modifier.wrapContentWidth().height(30.dp),
                    shape = CircleShape,
                    dockStyle = true,
                    cornerRadiusDp = 15f,
                    frostStrength = 0.20f,
                    refractionStrength = 1.32f
                ) {
                    Row(
                        Modifier
                            .fillMaxHeight()
                            .clickable(onClick = onOpenSpotlight)
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null,
                            tint = Color(0xF0FFFFFF),
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            "Search",
                            color = Color(0xF0FFFFFF),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                LiquidGlassPanel(
                    modifier = Modifier.size(30.dp),
                    shape = CircleShape,
                    dockStyle = true,
                    cornerRadiusDp = 15f,
                    tintOverride = Color(0xFF10182C),
                    tintAlphaOverride = 0.26f,
                    frostStrength = 0.20f,
                    refractionStrength = 1.32f
                ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .clickable {
                                WippixHaptics.tap(view)
                                onOpenWippixAI()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.AutoAwesome,
                            contentDescription = "Open Wippix AI",
                            tint = Color(0xFF93E5FF),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }

        // Exact iOS 27 Floating Liquid Glass Dock (Image 1 & Image 3 right)
        Box(
            Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp)
                .height(92.dp)
                .onGloballyPositioned { dockBounds = it.boundsInRoot() },
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(90.dp)
                    .graphicsLayer { alpha = dockOpacity }
            ) {
                LiquidGlassPanel(
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(36.dp),
                    dockStyle = true,
                    cornerRadiusDp = 36f,
                    tintOverride = Color(0xFFF8F8F8),
                    tintAlphaOverride = 0.06f,
                    frostStrength = 0.16f,
                    refractionStrength = 1.42f
                ) {
                    Row(
                        Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (dockApps.isEmpty()) {
                            Text(
                                "Drag any app here",
                                color = Color(0xAAFFFFFF),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        } else {
                            dockApps.forEach { app ->
                                Box(Modifier.wrapContentSize()) {
                                    IOSDockApp(
                                        app = app,
                                        onLaunch = { pkg -> onLaunch(pkg, appBounds["dock:$pkg"]) },
                                        onPosition = { appBounds["dock:" + app.packageName] = it },
                                        onMove = { delta -> finishDockAppMove(app.packageName, delta) },
                                        editing = editing,
                                        onContextMenu = { selectedDockApp = app },
                                        onRemoveFromDock = {
                                            onDockPackagesChanged(dockPackages.filterNot { it == app.packageName })
                                        },
                                        iconSize = dockIconSize.coerceAtLeast(58f)
                                    )
                                    if (selectedDockApp?.packageName == app.packageName) {
                                        DockAppContextMenu(
                                            app = app,
                                            protected = app.packageName in protectedAppPackages,
                                            onDismiss = { selectedDockApp = null },
                                            onOpen = {
                                                selectedDockApp = null
                                                onLaunch(app.packageName, appBounds["dock:${app.packageName}"])
                                            },
                                            onAppInfo = {
                                                selectedDockApp = null
                                                runCatching {
                                                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                        data = Uri.parse("package:${app.packageName}")
                                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    })
                                                }
                                            },
                                            onToggleProtection = {
                                                onAppProtectionChanged(app.packageName, app.packageName !in protectedAppPackages)
                                                selectedDockApp = null
                                            },
                                            onRearrange = {
                                                selectedDockApp = null
                                                editing = true
                                            },
                                            onRemoveFromDock = {
                                                selectedDockApp = null
                                                onDockPackagesChanged(dockPackages.filterNot { it == app.packageName })
                                            }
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

    // Dynamic Island is now rendered at the root of WippixLauncherApp so it stays visible across
    // Home, Edit Mode, Settings, App Library, Control Centre, and Lock Screen!

    // Floating iOS 27 Edit Mode top overlay (Edit pill top-left, Done pill top-right)
    // Overlaid so entering Edit Mode NEVER crushes or squashes the icon grid!
    if (editing) {
        Column(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .then(if (useIosStatusBar) Modifier.padding(top = 34.dp) else Modifier.statusBarsPadding().padding(top = 6.dp))
                .padding(horizontal = 18.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    Modifier
                        .height(36.dp)
                        .clip(CircleShape)
                        .background(Color(0x88181C24))
                        .border(0.9.dp, Color(0x55FFFFFF), CircleShape)
                        .clickable {
                            WippixHaptics.tick(view)
                            showEditMenu = !showEditMenu
                        }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Edit", tint = Color.White, modifier = Modifier.size(16.dp))
                    Text("Edit", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }

                Box(
                    Modifier
                        .height(36.dp)
                        .clip(CircleShape)
                        .background(Color(0xDD0A84FF))
                        .border(0.9.dp, Color(0x70FFFFFF), CircleShape)
                        .clickable {
                            WippixHaptics.confirm(view)
                            showEditMenu = false
                            showQuickCustomizeSheet = false
                            selectedHomeApp = null
                            selectedDockApp = null
                            editing = false
                        }
                        .padding(horizontal = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Done", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            AnimatedVisibility(
                visible = showEditMenu,
                modifier = Modifier.padding(top = 8.dp),
                enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.92f, animationSpec = tween(160)),
                exit = fadeOut(tween(100)) + scaleOut(targetScale = 0.94f, animationSpec = tween(120))
            ) {
                LiquidGlassPanel(
                    modifier = Modifier.width(216.dp),
                    shape = RoundedCornerShape(20.dp),
                    dockStyle = true,
                    cornerRadiusDp = 20f,
                    tintOverride = Color(0xFF141822),
                    tintAlphaOverride = 0.42f
                ) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        @Composable
                        fun EditMenuRow(label: String, icon: ImageVector, onClick: () -> Unit) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showEditMenu = false
                                        onClick()
                                    }
                                    .padding(horizontal = 16.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Icon(icon, contentDescription = null, tint = Color(0xE8FFFFFF), modifier = Modifier.size(18.dp))
                            }
                        }
                        EditMenuRow("Wippix Settings & Updates", Icons.Default.Settings, onOpenSettings)
                        Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(0.5.dp).background(Color(0x28FFFFFF)))
                        EditMenuRow("Add Widget", Icons.Default.AddCircleOutline, onAddWidget)
                        Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(0.5.dp).background(Color(0x28FFFFFF)))
                        EditMenuRow("Customize", Icons.Default.Palette) { showQuickCustomizeSheet = true }
                        Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(0.5.dp).background(Color(0x28FFFFFF)))
                        EditMenuRow("Grid & Liquid Glass", Icons.Default.GridView) { showGridSettings = true }
                        Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(0.5.dp).background(Color(0x28FFFFFF)))
                        EditMenuRow("Edit Pages", Icons.Default.ViewCarousel) { showPageManager = true }
                    }
                }
            }
        }
    }

    // Authentic Apple iOS 27 Live Floating Customize Bottom Sheet (updates Home icons & Liquid Glass LIVE!)
    AnimatedVisibility(
        visible = showQuickCustomizeSheet,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        enter = fadeIn(tween(160)) + slideInVertically(WippixSprings.bouncyPop()) { it / 2 },
        exit = fadeOut(tween(130)) + slideOutVertically(WippixSprings.sheet()) { it / 2 }
    ) {
        val currentAppearance = LocalWippixIconAppearance.current
        LiquidGlassPanel(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(30.dp),
            dockStyle = true,
            cornerRadiusDp = 30f,
            tintOverride = Color(0xFF101522),
            tintAlphaOverride = 0.62f,
            frostStrength = 0.28f
        ) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Customize", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Custom PNGs",
                            color = Color(0xFF7DD3FC),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0x22FFFFFF))
                                .clickable {
                                    showQuickCustomizeSheet = false
                                    onOpenCustomizeIcons()
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                        Box(
                            Modifier
                                .clip(CircleShape)
                                .background(Color(0xFF0A84FF))
                                .clickable {
                                    WippixHaptics.confirm(view)
                                    showQuickCustomizeSheet = false
                                }
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            Text("Done", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Icon Style Selector (Default / Dark / Clear / Tinted)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "iOS 27 Glass" to "Default",
                        "Dark Icons" to "Dark",
                        "Clear Glass" to "Clear",
                        "Tinted · Blue" to "Tinted"
                    ).forEach { (value, label) ->
                        val active = if (value.startsWith("Tinted")) currentAppearance.startsWith("Tinted") else currentAppearance == value
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(13.dp))
                                .background(if (active) Color(0xE8FFFFFF) else Color(0x22FFFFFF))
                                .clickable {
                                    WippixHaptics.confirm(view)
                                    onIconAppearanceChanged(value)
                                }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                label,
                                color = if (active) Color(0xFF111216) else Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // Tinted color swatches when Tinted is active
                if (currentAppearance.startsWith("Tinted")) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        listOf(
                            "Tinted · Blue" to Color(0xFF4BA3FF),
                            "Tinted · Violet" to Color(0xFFA882FF),
                            "Tinted · Mint" to Color(0xFF4BE0B8),
                            "Tinted · Rose" to Color(0xFFFF7FA3),
                            "Tinted · Gold" to Color(0xFFFFC45E)
                        ).forEach { (opt, swatch) ->
                            val picked = currentAppearance == opt
                            Box(
                                Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(if (picked) 2.5.dp else 1.dp, Color.White, CircleShape)
                                    .clickable {
                                        WippixHaptics.tick(view)
                                        onIconAppearanceChanged(opt)
                                    }
                            )
                        }
                    }
                }

                // Icon Size (Small vs Large) + Liquid Glass Finish row
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(13.dp))
                            .background(if (!hideHomeLabels) Color(0xE8FFFFFF) else Color(0x22FFFFFF))
                            .clickable {
                                WippixHaptics.tick(view)
                                hideHomeLabels = false
                                gridPrefs.edit().putBoolean("home_hide_labels", false).apply()
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Small Icons", color = if (!hideHomeLabels) Color(0xFF111216) else Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(13.dp))
                            .background(if (hideHomeLabels) Color(0xE8FFFFFF) else Color(0x22FFFFFF))
                            .clickable {
                                WippixHaptics.tick(view)
                                hideHomeLabels = true
                                gridPrefs.edit().putBoolean("home_hide_labels", true).apply()
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Large (No Labels)", color = if (hideHomeLabels) Color(0xFF111216) else Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
    }

    if (showGridSettings) {
        Dialog(onDismissRequest = { showGridSettings = false }) {
            LiquidGlassPanel(Modifier.fillMaxWidth(), RoundedCornerShape(26.dp)) {
            Column(Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(15.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("YOUR SPACE", color = Color(0xCDEEF2F8), fontSize = 9.sp,
                            fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp)
                        Text("Home Screen Grid", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    }
                    IOSCircleButton(Icons.Default.Close, "Close grid settings") { showGridSettings = false }
                }
                Text("Choose how many app icons fit on each page. Your first page keeps room for two square widgets.",
                    color = Color(0xDDEEF2F8), fontSize = 12.sp, lineHeight = 17.sp)
                Text("LIQUID GLASS", color = Color(0xCDEEF2F8), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("clear" to "Clear", "warm" to "Pearl", "cool" to "Cool", "frosted" to "Frosted").forEach { (value, label) ->
                        val selected = glassTint == value
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .background(if (selected) Color(0xFF1677F8) else Color(0x28FFFFFF))
                            .border(1.dp, if (selected) Color(0xAAFFFFFF) else Color(0x30FFFFFF), RoundedCornerShape(12.dp))
                            .clickable {
                                glassTint = value
                                glassOpacity = when (value) {
                                    "clear" -> 0.48f
                                    "frosted" -> 1f
                                    else -> 0.82f
                                }
                                gridPrefs.edit().putString("glass_tint", value).putFloat("glass_opacity", glassOpacity).apply()
                            }.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                            Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Glass opacity", color = Color.White, fontSize = 12.sp)
                    Text("${(glassOpacity * 100).toInt()}%", color = Color(0xDDEEF2F8), fontSize = 12.sp)
                }
                val gridSliderColors = androidx.compose.material3.SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color(0xFF007AFF),
                    inactiveTrackColor = Color(0x38FFFFFF)
                )
                Slider(value = glassOpacity, onValueChange = {
                    glassOpacity = it
                    gridPrefs.edit().putFloat("glass_opacity", it).apply()
                }, valueRange = 0.35f..1f, colors = gridSliderColors)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Large icons", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text("Hide app labels on the Home Screen", color = Color(0xBFFFFFFF), fontSize = 10.sp)
                    }
                    IOSSettingsSwitch(checked = hideHomeLabels, onCheckedChange = {
                        hideHomeLabels = it
                        gridPrefs.edit().putBoolean("home_hide_labels", it).apply()
                    })
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x30FFFFFF)))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Columns", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("$gridColumns", color = Color(0xDDEEF2F8), fontSize = 13.sp)
                }
                Slider(value = gridColumns.toFloat(), onValueChange = {
                    gridColumns = it.toInt().coerceIn(3, 6)
                    gridPrefs.edit().putInt("home_grid_columns", gridColumns).apply()
                }, valueRange = 3f..6f, steps = 2, colors = gridSliderColors)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Rows", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("$gridRows", color = Color(0xDDEEF2F8), fontSize = 13.sp)
                }
                Slider(value = gridRows.toFloat(), onValueChange = {
                    gridRows = it.toInt().coerceIn(3, 6)
                    gridPrefs.edit().putInt("home_grid_rows", gridRows).apply()
                }, valueRange = 3f..6f, steps = 2, colors = gridSliderColors)
                Row(Modifier.fillMaxWidth().clip(CircleShape).background(Color(0xFF0A84FF))
                    .clickable { showGridSettings = false }.padding(vertical = 11.dp),
                    horizontalArrangement = Arrangement.Center) {
                    Text("Done", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            }
        }
    }

    if (showPageManager) {
        Dialog(onDismissRequest = { showPageManager = false }) {
            LiquidGlassPanel(Modifier.fillMaxWidth().heightIn(max = 590.dp), RoundedCornerShape(26.dp)) {
            Column(Modifier.fillMaxWidth().padding(17.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("YOUR SPACE", color = Color(0xCDEEF2F8), fontSize = 9.sp,
                            fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp)
                        Text("Manage Pages", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    }
                    IOSCircleButton(Icons.Default.Close, "Close page manager") { showPageManager = false }
                }
                Text("Add pages, then choose where each app belongs. Changes save automatically.",
                    color = Color(0xDDEEF2F8), fontSize = 12.sp, lineHeight = 17.sp)
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF0A84FF))
                    .clickable { onHomePageCountChanged(pageCount + 1) }.padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                        Text("Add Home Page", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Text("PAGES", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                repeat(pageCount) { pageIndex ->
                    val count = entriesByPage[pageIndex].orEmpty().size
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(Color(0x28FFFFFF))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Page ${pageIndex + 1}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text("$count ${if (count == 1) "item" else "items"}", color = Color(0xCDEEF2F8), fontSize = 10.sp)
                        }
                        if (pageIndex > 0 && count == 0) {
                            Text("Remove", color = Color(0xFFFFB4AB), fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { removeEmptyPage(pageIndex) }.padding(7.dp))
                        }
                    }
                }
                Text("MOVE APPS & FOLDERS", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                gridEntries.forEach { entry ->
                    val key = entryKey(entry)
                    val app = entry.app
                    val folder = entry.folder
                    val itemName = app?.label ?: folder?.name ?: "Folder"
                    val currentPage = effectivePageAssignments[key] ?: 0
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(Color(0x22FFFFFF))
                        .padding(horizontal = 10.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            if (app != null) {
                                Image(bitmap = app.icon, contentDescription = app.label, modifier = Modifier.size(32.dp),
                                    colorFilter = wippixIconColorFilter(LocalWippixIconAppearance.current))
                            } else {
                                Box(Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(Color(0x30FFFFFF)),
                                    contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Folder, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
                                }
                            }
                            Text(itemName, color = Color.White, fontSize = 12.sp, maxLines = 1,
                                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text("Page ${currentPage + 1}", color = Color(0xDDEEF2F8), fontSize = 10.sp)
                        }
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            repeat(pageCount) { destination ->
                                val full = entriesByPage[destination].orEmpty().size >=
                                    (if (destination == 0) firstPageCapacity else laterPageCapacity) && destination != currentPage
                                Box(Modifier.clip(CircleShape)
                                    .background(if (destination == currentPage) Color(0xFF0A84FF) else Color(0x35FFFFFF))
                                    .border(1.dp, if (destination == currentPage) Color(0xFF80B8FF) else Color(0x40FFFFFF), CircleShape)
                                    .clickable(enabled = !full) { moveHomeEntryToPage(key, destination) }
                                    .padding(horizontal = 11.dp, vertical = 6.dp)) {
                                    Text("${destination + 1}", color = if (full) Color(0x66FFFFFF) else Color.White,
                                        fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
                Text("Pages have fixed icon capacity to keep the home screen from scrolling. Move apps off a page before removing it.",
                    color = Color(0xBDEEF2F8), fontSize = 10.sp, lineHeight = 15.sp)
            }
            }
        }
    }

    val openedFolder = homeFolders.firstOrNull { it.id == openedFolderId }
    if (openedFolder != null) {
        var folderNameDraft by remember(openedFolder.id) { mutableStateOf(openedFolder.name) }
        Dialog(onDismissRequest = { openedFolderId = null }) {
            LiquidGlassPanel(Modifier.fillMaxWidth().heightIn(max = 460.dp).animateContentSize(), RoundedCornerShape(28.dp)) {
            Column(Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (editing) {
                        BasicTextField(
                            value = folderNameDraft,
                            onValueChange = { folderNameDraft = it.take(24) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
                            cursorBrush = SolidColor(Color.White),
                            decorationBox = { inner ->
                                if (folderNameDraft.isBlank()) Text("Folder name", color = Color(0x99FFFFFF), fontSize = 20.sp)
                                inner()
                            }
                        )
                        Text("Save", color = Color(0xFF80B8FF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable {
                                val name = folderNameDraft.trim().ifBlank { "Folder" }
                                onHomeFoldersChanged(homeFolders.map { if (it.id == openedFolder.id) it.copy(name = name) else it })
                            }.padding(6.dp))
                    } else {
                        Text(openedFolder.name, color = Color.White, fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    }
                    IOSCircleButton(Icons.Default.Close, "Close folder") { openedFolderId = null }
                }
                if (editing) {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp))
                        .background(Color(0x28FF453A)).clickable {
                            onHomeFoldersChanged(homeFolders.filterNot { it.id == openedFolder.id })
                            openedFolderId = null
                        }.padding(vertical = 10.dp), horizontalArrangement = Arrangement.Center) {
                        Text("Remove Folder · Keep Apps on Home Screen", color = Color(0xFFFFB4AB),
                            fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                androidx.compose.animation.AnimatedContent(
                    targetState = openedFolder.packages,
                    transitionSpec = {
                        (fadeIn(tween(160)) + scaleIn(initialScale = 0.96f, animationSpec = tween(190))) togetherWith
                            (fadeOut(tween(120)) + scaleOut(targetScale = 0.98f, animationSpec = tween(150)))
                    },
                    label = "folder-content-transition"
                ) { folderPackages ->
                val members = folderPackages.mapNotNull { pkg -> apps.firstOrNull { it.packageName == pkg } }
                LazyVerticalGrid(columns = GridCells.Fixed(3), modifier = Modifier.fillMaxWidth().heightIn(max = 340.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(members, key = { it.packageName }) { member ->
                        Column(Modifier.fillMaxWidth().clickable {
                            WippixHaptics.tap(view)
                            openedFolderId = null
                            onLaunch(member.packageName, appBounds["folder:${openedFolder.id}"])
                        }.padding(vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            IOS27AppIconTile(
                                bitmap = member.icon,
                                packageName = member.packageName,
                                label = member.label,
                                size = 50.dp,
                                appearance = LocalWippixIconAppearance.current
                            )
                            Text(member.label, color = Color.White, fontSize = 10.sp, maxLines = 1,
                                overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                            if (editing) {
                                Text("Remove", color = Color(0xFFFFB4AB), fontSize = 10.sp,
                                    modifier = Modifier.clickable {
                                        val updated = openedFolder.packages - member.packageName
                                        val remaining = homeFolders.filterNot { it.id == openedFolder.id } +
                                            if (updated.size >= 2) listOf(openedFolder.copy(packages = updated)) else emptyList()
                                        onHomeFoldersChanged(remaining)
                                        if (updated.size < 2) openedFolderId = null
                                    })
                            }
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
private fun IOSStatusBar(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val connectivityManager = remember(context) {
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    }
    val batteryManager = remember(context) {
        context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    }
    var statusTime by remember {
        mutableStateOf(android.text.format.DateFormat.getTimeFormat(context).format(Date()))
    }
    var batteryPercent by remember {
        mutableIntStateOf(batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).takeIf { it in 0..100 } ?: -1)
    }
    var charging by remember { mutableStateOf(batteryManager.isCharging) }
    var wifiConnected by remember { mutableStateOf(false) }
    val cellularAvailable = remember(context) {
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
    }

    LaunchedEffect(context, batteryManager) {
        while (true) {
            statusTime = android.text.format.DateFormat.getTimeFormat(context).format(Date())
            batteryPercent = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                .takeIf { it in 0..100 } ?: -1
            charging = batteryManager.isCharging
            delay(60_000L)
        }
    }

    DisposableEffect(connectivityManager) {
        fun updateTransport(capabilities: NetworkCapabilities?) {
            wifiConnected = capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        }
        fun refreshTransport() {
            updateTransport(connectivityManager.getNetworkCapabilities(connectivityManager.activeNetwork))
        }
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = refreshTransport()
            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                updateTransport(networkCapabilities)
            }
            override fun onLost(network: Network) = refreshTransport()
        }
        connectivityManager.registerDefaultNetworkCallback(callback, Handler(Looper.getMainLooper()))
        refreshTransport()
        onDispose { connectivityManager.unregisterNetworkCallback(callback) }
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            statusTime,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.2).sp
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            if (cellularAvailable) {
                androidx.compose.foundation.Canvas(Modifier.size(width = 16.dp, height = 11.dp)) {
                    val gap = 1.6.dp.toPx()
                    val barWidth = (size.width - gap * 3f) / 4f
                    repeat(4) { index ->
                        val height = size.height * (0.35f + 0.65f * (index + 1) / 4f)
                        drawRoundRect(
                            Color.White,
                            topLeft = Offset(index * (barWidth + gap), size.height - height),
                            size = androidx.compose.ui.geometry.Size(barWidth, height),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth / 2f)
                        )
                    }
                }
            }
            Icon(
                if (wifiConnected) Icons.Default.Wifi else Icons.Default.WifiOff,
                contentDescription = if (wifiConnected) "Wi-Fi connected" else "Wi-Fi disconnected",
                tint = Color.White,
                modifier = Modifier.size(15.dp)
            )
            // Authentic iOS 27 rounded-pill battery icon with terminal nub
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                if (batteryPercent >= 0) {
                    Text(
                        "$batteryPercent%",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                androidx.compose.foundation.Canvas(Modifier.size(width = 25.dp, height = 12.dp)) {
                    val bodyW = size.width - 2.6.dp.toPx()
                    val bodyH = size.height
                    val r = 3.5.dp.toPx()
                    val strokeW = 1.1.dp.toPx()
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.45f),
                        topLeft = Offset(strokeW / 2f, strokeW / 2f),
                        size = androidx.compose.ui.geometry.Size(bodyW - strokeW, bodyH - strokeW),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeW)
                    )
                    val level = (batteryPercent.coerceIn(0, 100)) / 100f
                    val fillColor = when {
                        charging -> Color(0xFF34C759)
                        batteryPercent in 0..20 -> Color(0xFFFF453A)
                        else -> Color.White
                    }
                    val pad = 2.dp.toPx()
                    val fillW = ((bodyW - pad * 2f) * level).coerceAtLeast(2.dp.toPx())
                    drawRoundRect(
                        color = fillColor,
                        topLeft = Offset(pad, pad),
                        size = androidx.compose.ui.geometry.Size(fillW, bodyH - pad * 2f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    )
                    // Right battery terminal nub
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.55f),
                        topLeft = Offset(bodyW + 1.dp.toPx(), bodyH * 0.30f),
                        size = androidx.compose.ui.geometry.Size(1.6.dp.toPx(), bodyH * 0.40f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.dp.toPx(), 1.dp.toPx())
                    )
                }
            }
        }
    }
}

@Composable
private fun WippixIconFinish(
    bitmap: ImageBitmap,
    contentDescription: String?,
    size: androidx.compose.ui.unit.Dp,
    cornerRadius: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    colorFilter: androidx.compose.ui.graphics.ColorFilter? = null,
    contentScale: androidx.compose.ui.layout.ContentScale = androidx.compose.ui.layout.ContentScale.Crop,
    imageScale: Float = 1f
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier.size(size).clip(shape).drawWithContent {
            drawContent()
            val iconBounds = this.size
            val reflectionY = iconBounds.height - 1.dp.toPx()
            drawRect(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.16f),
                    0.34f to Color.White.copy(alpha = 0.035f),
                    0.72f to Color.Transparent,
                    0.88f to Color(0x2479C8FF),
                    1f to Color(0x4A08121E)
                )
            )
            drawLine(
                brush = Brush.horizontalGradient(
                    listOf(
                        Color.Transparent,
                        Color(0x4478C8FF),
                        Color(0xA6E5F6FF),
                        Color(0x4478C8FF),
                        Color.Transparent
                    )
                ),
                start = Offset(cornerRadius.toPx(), reflectionY),
                end = Offset(iconBounds.width - cornerRadius.toPx(), reflectionY),
                strokeWidth = 1.dp.toPx()
            )
            drawRoundRect(
                brush = Brush.linearGradient(
                    listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.035f))
                ),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(cornerRadius.toPx()),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.7.dp.toPx())
            )
        }
    ) {
        Image(
            bitmap = bitmap,
            contentDescription = contentDescription,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = imageScale
                scaleY = imageScale
            },
            contentScale = contentScale,
            colorFilter = colorFilter
        )
    }
}

@Composable
private fun IOSFolderIcon(
    folder: HomeFolder,
    apps: List<LauncherApp>,
    editing: Boolean,
    onClick: () -> Unit,
    onPosition: (androidx.compose.ui.geometry.Rect) -> Unit,
    onMove: (Offset) -> Unit = {},
    onLongPress: () -> Unit = {}
) {
    var dragDelta by remember(folder.id) { mutableStateOf(Offset.Zero) }
    val currentOnMove by rememberUpdatedState(onMove)
    val currentOnLongPress by rememberUpdatedState(onLongPress)
    val wobbleAngle = rememberWippixWobble(editing, "folder-wobble")
    val dragScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (dragDelta != Offset.Zero) 1.07f else 1f,
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
            stiffness = androidx.compose.animation.core.Spring.StiffnessMedium
        ),
        label = "folder-drag-scale"
    )
    Column(Modifier.fillMaxWidth()
        .onGloballyPositioned { onPosition(it.boundsInRoot()) }
        .clickable(enabled = !editing, onClick = onClick)
        .pointerInput(folder.id) {
            detectDragGesturesAfterLongPress(
                onDragStart = { currentOnLongPress() },
                onDragEnd = {
                    if (dragDelta != Offset.Zero) currentOnMove(dragDelta)
                    dragDelta = Offset.Zero
                },
                onDragCancel = { dragDelta = Offset.Zero },
                onDrag = { change, amount ->
                    dragDelta += amount
                    change.consume()
                }
            )
        }
        .graphicsLayer {
            translationX = dragDelta.x
            translationY = dragDelta.y
            scaleX = dragScale
            scaleY = dragScale
            rotationZ = if (editing) wobbleAngle else 0f
        }
        .clip(RoundedCornerShape(17.dp)).padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        LiquidGlassPanel(
            modifier = Modifier.size(56.dp),
            shape = RoundedCornerShape(14.dp),
            dockStyle = true,
            cornerRadiusDp = 14f,
            frostStrength = 0.26f
        ) {
            Box(Modifier.fillMaxSize().padding(6.dp)) {
                val preview = apps.take(4)
                preview.forEachIndexed { index, app ->
                    val x = if (index % 2 == 0) 0.dp else 23.dp
                    val y = if (index < 2) 0.dp else 23.dp
                    IOS27AppIconTile(
                        bitmap = app.icon,
                        packageName = app.packageName,
                        label = app.label,
                        size = 20.dp,
                        appearance = LocalWippixIconAppearance.current,
                        modifier = Modifier.offset(x = x, y = y)
                    )
                }
            }
        }
        Text(
            folder.name,
            color = Color.White,
            fontSize = 11.sp,
            lineHeight = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            style = TextStyle(shadow = Shadow(Color(0x99000000), Offset(0f, 1f), 3f))
        )
    }
}


@Composable
private fun EditTrayAction(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    LiquidGlassPanel(modifier.fillMaxHeight().padding(horizontal = 2.dp).clickable(onClick = onClick),
        RoundedCornerShape(15.dp), dockStyle = true) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center) {
            Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(17.dp))
            Spacer(Modifier.height(3.dp))
            Text(label, color = Color(0xF2FFFFFF), fontSize = 9.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun rememberWippixWobble(enabled: Boolean, label: String): Float {
    val target = if (enabled) {
        if ((label.hashCode() and 1) == 0) 1.4f else -1.4f
    } else 0f
    val angle by animateFloatAsState(
        targetValue = target,
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.55f, stiffness = 360f),
        label = "wobble-$label"
    )
    return angle
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun HomeWidgetsSection(
    appWidgetHost: AppWidgetHost,
    homeWidgetIds: List<Int>,
    widgetHeightDp: Float,
    editing: Boolean,
    onRemoveWidget: (Int) -> Unit,
    onReorderWidgets: (List<Int>) -> Unit
) {
    if (homeWidgetIds.isEmpty()) {
        WippixInteractiveWidgetDeck(
            weatherSlot = { mod -> WeatherWidgetCard(mod) },
            calendarSlot = { mod -> InteractiveCalendarWidgetCard(mod) }
        )
        return
    }

    val context = LocalContext.current
    val widgetManager = remember(context) { AppWidgetManager.getInstance(context) }
    val prefs = remember(context) { context.getSharedPreferences("wippix_settings", Context.MODE_PRIVATE) }
    val availableWidthDp = (context.resources.configuration.screenWidthDp - 38).coerceAtLeast(160)
    val smallWidgetWidthDp = ((availableWidthDp - 21) / 2).coerceAtLeast(140)
    val fullWidgetWidthDp = (availableWidthDp - 6).coerceAtLeast(140)
    val sizeOptions = listOf("Small" to 110f, "Medium" to 160f, "Large" to 220f)
    val widgetBounds = remember { mutableStateMapOf<Int, androidx.compose.ui.geometry.Rect>() }
    val currentWidgetIds by rememberUpdatedState(homeWidgetIds)
    val currentOnReorderWidgets by rememberUpdatedState(onReorderWidgets)
    val widgetSizes = remember(homeWidgetIds, widgetHeightDp) {
        mutableStateMapOf<Int, String?>().apply {
            homeWidgetIds.forEach { widgetId ->
                put(widgetId, prefs.getString("home_widget_size_$widgetId", null))
            }
        }
    }
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        homeWidgetIds.forEach { widgetId ->
            val info = remember(widgetId) { widgetManager.getAppWidgetInfo(widgetId) }
            val preferredWidth = (info?.minWidth ?: 170).coerceAtLeast(160)
            val selectedSize = widgetSizes[widgetId]
            val requestedHeight = sizeOptions.firstOrNull { it.first == selectedSize }?.second ?: widgetHeightDp
            val isSmall = selectedSize == "Small" || selectedSize == null && widgetHeightDp <= 120f
            val widthDp = when (selectedSize) {
                "Small" -> maxOf(smallWidgetWidthDp, preferredWidth)
                "Medium", "Large" -> maxOf(fullWidgetWidthDp, preferredWidth)
                else -> maxOf(if (isSmall) smallWidgetWidthDp else fullWidgetWidthDp, preferredWidth)
            }
            val width = widthDp.dp
            val height = maxOf(requestedHeight, (info?.minHeight ?: 0).toFloat()).dp
            var dragDelta by remember(widgetId) { mutableStateOf(Offset.Zero) }
            var dragOrigin by remember(widgetId) { mutableStateOf(Offset.Zero) }
            LaunchedEffect(widgetId, width, height, info) {
                if (info != null) {
                    widgetManager.updateAppWidgetOptions(widgetId, android.os.Bundle().apply {
                        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, width.value.toInt())
                        putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, width.value.toInt())
                        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, height.value.toInt())
                        putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, height.value.toInt())
                    })
                }
            }
            Box(
                Modifier.width(width + 6.dp).height(height + 6.dp)
                    .onGloballyPositioned { widgetBounds[widgetId] = it.boundsInRoot() }
                    .graphicsLayer {
                        translationX = dragDelta.x
                        translationY = dragDelta.y
                        scaleX = if (dragDelta != Offset.Zero) 1.03f else 1f
                        scaleY = if (dragDelta != Offset.Zero) 1.03f else 1f
                    }
            ) {
                LiquidGlassPanel(Modifier.fillMaxSize(), RoundedCornerShape(21.dp), dockStyle = true) {
                    if (info != null) {
                        androidx.compose.runtime.key(widgetId) {
                            AndroidView(
                                factory = { ctx ->
                                    runCatching { appWidgetHost.createView(ctx, widgetId, info) }
                                        .getOrElse { android.widget.FrameLayout(ctx) }
                                },
                                modifier = Modifier.fillMaxSize().padding(3.dp)
                                    .clip(RoundedCornerShape(17.dp))
                            )
                        }
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Widget unavailable", color = Color(0xDDEEF2F8), fontSize = 11.sp)
                        }
                    }
                }
                if (editing) {
                    Box(
                        Modifier.align(Alignment.TopStart).padding(5.dp).size(27.dp)
                            .clip(CircleShape).background(Color(0xD9151820))
                            .pointerInput(widgetId, editing) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        dragOrigin = widgetBounds[widgetId]?.center ?: Offset.Zero
                                    },
                                    onDragEnd = {
                                        val ids = currentWidgetIds
                                        val targetPoint = dragOrigin + dragDelta
                                        val targetId = widgetBounds.entries.firstOrNull { (otherId, bounds) ->
                                            otherId != widgetId && bounds.contains(targetPoint)
                                        }?.key
                                        val from = ids.indexOf(widgetId)
                                        val to = ids.indexOf(targetId)
                                        if (from >= 0 && to >= 0 && from != to) {
                                            val reordered = ids.toMutableList()
                                            val moved = reordered.removeAt(from)
                                            reordered.add(to.coerceIn(0, reordered.size), moved)
                                            currentOnReorderWidgets(reordered)
                                        }
                                        dragDelta = Offset.Zero
                                        dragOrigin = Offset.Zero
                                    },
                                    onDragCancel = {
                                        dragDelta = Offset.Zero
                                        dragOrigin = Offset.Zero
                                    },
                                    onDrag = { change, amount ->
                                        dragDelta += amount
                                        change.consume()
                                    }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            repeat(3) {
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    repeat(2) {
                                        Box(Modifier.size(3.dp).clip(CircleShape).background(Color.White))
                                    }
                                }
                            }
                        }
                    }
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(5.dp).size(27.dp)
                            .clip(CircleShape).background(Color(0xDDFF453A))
                            .clickable {
                                prefs.edit().remove("home_widget_size_$widgetId").apply()
                                onRemoveWidget(widgetId)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Close, "Remove widget", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
                if (editing) {
                    Row(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                            .padding(horizontal = 5.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xD9151820))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        (sizeOptions.map { it.first } + "Default").forEach { size ->
                            val isSelected = if (size == "Default") selectedSize == null else selectedSize == size
                            Box(
                                Modifier.weight(1f).clip(RoundedCornerShape(9.dp))
                                    .background(if (isSelected) Color(0xCC1677F8) else Color.Transparent)
                                    .clickable {
                                        val updatedSize = size.takeUnless { it == "Default" }
                                        widgetSizes[widgetId] = updatedSize
                                        prefs.edit().apply {
                                            if (updatedSize == null) remove("home_widget_size_$widgetId")
                                            else putString("home_widget_size_$widgetId", updatedSize)
                                        }.apply()
                                    }
                                    .padding(horizontal = 2.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    when (size) {
                                        "Medium" -> "Med"
                                        "Default" -> "Auto"
                                        else -> size
                                    },
                                    color = Color.White,
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeAppAction(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
        Text(
            label,
            color = tint,
            fontSize = 15.sp,
            fontWeight = FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

private class HomeContextMenuPositionProvider(
    private val gapPx: Int,
    private val marginPx: Int
) : androidx.compose.ui.window.PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: androidx.compose.ui.unit.IntRect,
        windowSize: androidx.compose.ui.unit.IntSize,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        popupContentSize: androidx.compose.ui.unit.IntSize
    ): androidx.compose.ui.unit.IntOffset {
        val maxX = (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(marginPx)
        val maxY = (windowSize.height - popupContentSize.height - marginPx).coerceAtLeast(marginPx)
        val leftOfAnchor = anchorBounds.left - popupContentSize.width - gapPx
        val rightOfAnchor = anchorBounds.right + gapPx
        val centeredX = (anchorBounds.left + anchorBounds.right - popupContentSize.width) / 2
        val x = when {
            leftOfAnchor >= marginPx -> leftOfAnchor
            rightOfAnchor + popupContentSize.width <= windowSize.width - marginPx -> rightOfAnchor
            else -> centeredX
        }.coerceIn(marginPx, maxX)

        val aboveAnchor = anchorBounds.top - popupContentSize.height - gapPx
        val belowAnchor = anchorBounds.bottom + gapPx
        val centeredY = (anchorBounds.top + anchorBounds.bottom - popupContentSize.height) / 2
        val y = when {
            aboveAnchor >= marginPx -> aboveAnchor
            belowAnchor <= maxY -> belowAnchor
            else -> centeredY
        }.coerceIn(marginPx, maxY)
        return androidx.compose.ui.unit.IntOffset(x, y)
    }
}

@Composable
private fun HomeAppContextMenu(
    app: LauncherApp,
    protected: Boolean,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onAppInfo: () -> Unit,
    onToggleProtection: () -> Unit,
    onEditHomeScreen: () -> Unit,
    onRemoveFromHome: () -> Unit
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val positionProvider = remember(density) {
        with(density) {
            HomeContextMenuPositionProvider(gapPx = 8.dp.roundToPx(), marginPx = 12.dp.roundToPx())
        }
    }
    val menuVisibleState = remember { MutableTransitionState(false).apply { targetState = true } }
    androidx.compose.ui.window.Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.PopupProperties(focusable = true)
    ) {
        AnimatedVisibility(
            visibleState = menuVisibleState,
            enter = fadeIn(tween(110)) + scaleIn(
                initialScale = 0.86f,
                animationSpec = WippixSprings.bouncyPop()
            )
        ) {
            AppActionMenuCard(
                app = app,
                surfaceLabel = "Home Screen",
                protected = protected,
                editLabel = "Edit Home Screen",
                removeLabel = "Remove from Home Screen",
                onDismiss = onDismiss,
                onOpen = onOpen,
                onAppInfo = onAppInfo,
                onToggleProtection = onToggleProtection,
                onEdit = onEditHomeScreen,
                onRemove = onRemoveFromHome
            )
        }
    }
}

@Composable
private fun DockAppContextMenu(
    app: LauncherApp,
    protected: Boolean,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onAppInfo: () -> Unit,
    onToggleProtection: () -> Unit,
    onRearrange: () -> Unit,
    onRemoveFromDock: () -> Unit
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val positionProvider = remember(density) {
        with(density) {
            HomeContextMenuPositionProvider(gapPx = 8.dp.roundToPx(), marginPx = 12.dp.roundToPx())
        }
    }
    val dockMenuVisibleState = remember { MutableTransitionState(false).apply { targetState = true } }
    androidx.compose.ui.window.Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.PopupProperties(focusable = true)
    ) {
        AnimatedVisibility(
            visibleState = dockMenuVisibleState,
            enter = fadeIn(tween(110)) + scaleIn(
                initialScale = 0.86f,
                animationSpec = WippixSprings.bouncyPop()
            )
        ) {
            AppActionMenuCard(
                app = app,
                surfaceLabel = "Dock",
                protected = protected,
                editLabel = "Rearrange Dock",
                removeLabel = "Remove from Dock",
                onDismiss = onDismiss,
                onOpen = onOpen,
                onAppInfo = onAppInfo,
                onToggleProtection = onToggleProtection,
                onEdit = onRearrange,
                onRemove = onRemoveFromDock
            )
        }
    }
}

@Composable
private fun AppActionMenuCard(
    app: LauncherApp,
    surfaceLabel: String,
    protected: Boolean,
    editLabel: String,
    removeLabel: String,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onAppInfo: () -> Unit,
    onToggleProtection: () -> Unit,
    onEdit: () -> Unit,
    onRemove: () -> Unit
) {
    // Matches official iOS 27 Light Frosted Liquid Glass Context Menu (Image 1)
    val shape = RoundedCornerShape(24.dp)
    val ink = Color(0xFF14151A)
    LiquidGlassPanel(
        modifier = Modifier.width(248.dp),
        shape = shape,
        dockStyle = true,
        cornerRadiusDp = 24f,
        tintOverride = Color(0xFFF3F5FA),
        tintAlphaOverride = 0.84f,
        frostStrength = 0.34f,
        refractionStrength = 1.05f
    ) {
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            HomeAppAction(Icons.Default.RemoveCircleOutline, removeLabel, Color(0xFFFF3B30), onRemove)
            HomeAppAction(
                Icons.Default.Fingerprint,
                if (protected) "Don't Require Face ID" else "Require Face ID",
                ink,
                onToggleProtection
            )
            HomeAppAction(Icons.Default.PhoneIphone, editLabel, ink, onEdit)
            HomeAppAction(Icons.Default.OpenInNew, "Open ${app.label}", ink, onOpen)
            HomeAppAction(Icons.Default.Info, "App Info", ink, onAppInfo)

            // Bottom iOS 27 widget-size preview icon strip
            Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp).height(0.5.dp).background(Color(0x1C000000)))
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x1A000000))
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.GridView, contentDescription = "App Icon", tint = ink, modifier = Modifier.size(18.dp))
                }
                Icon(Icons.Default.CropSquare, contentDescription = "Small widget", tint = Color(0xAA14151A),
                    modifier = Modifier.size(20.dp).clickable(onClick = onEdit))
                Icon(Icons.Default.Crop169, contentDescription = "Medium widget", tint = Color(0xAA14151A),
                    modifier = Modifier.size(20.dp).clickable(onClick = onEdit))
                Icon(Icons.Default.WebAsset, contentDescription = "Large widget", tint = Color(0xAA14151A),
                    modifier = Modifier.size(20.dp).clickable(onClick = onEdit))
            }
        }
    }
}

private data class WippixWeather(val temperature: Int, val feelsLike: Int, val humidity: Int, val condition: String, val location: String)

private suspend fun loadWippixWeather(context: Context): WippixWeather? = withContext(Dispatchers.IO) {
    runCatching {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val location = manager.getProviders(true).mapNotNull { provider ->
            runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
        }.maxByOrNull { it.time } ?: return@withContext null
        val url = URL("https://api.open-meteo.com/v1/forecast?latitude=" + location.latitude + "&longitude=" + location.longitude + "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code&timezone=auto")
        val connection = (url.openConnection() as HttpURLConnection).apply { connectTimeout = 8000; readTimeout = 8000 }
        val json = try { JSONObject(connection.inputStream.bufferedReader().use { it.readText() }) } finally { connection.disconnect() }
        val current = json.getJSONObject("current")
        val condition = when (current.optInt("weather_code")) {
            0 -> "Clear sky"; 1, 2 -> "Mostly clear"; 3 -> "Cloudy"; 45, 48 -> "Fog"
            51, 53, 55, 56, 57 -> "Drizzle"; 61, 63, 65, 66, 67 -> "Rain"
            71, 73, 75, 77 -> "Snow"; 80, 81, 82 -> "Showers"; 85, 86 -> "Snow showers"
            95, 96, 99 -> "Thunderstorm"; else -> "Current conditions"
        }
        val city = runCatching {
            android.location.Geocoder(context, Locale.getDefault()).getFromLocation(location.latitude, location.longitude, 1)?.firstOrNull()?.locality
        }.getOrNull().orEmpty().ifBlank { "Local weather" }
        val temp = current.optDouble("temperature_2m").toInt()
        context.getSharedPreferences("wippix_settings", Context.MODE_PRIVATE).edit()
            .putString("weather_location", city)
            .putInt("weather_temp", temp)
            .putString("weather_condition", condition)
            .apply()
        WippixWeather(temp, current.optDouble("apparent_temperature").toInt(),
            current.optInt("relative_humidity_2m"), condition, city)
    }.getOrNull()
}

@Composable
private fun WeatherWidgetCard(modifier: Modifier) {
    val context = LocalContext.current
    var locationAllowed by remember {
        mutableStateOf(androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)
    }
    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        locationAllowed = result.values.any { it }
    }
    var weather by remember { mutableStateOf<WippixWeather?>(null) }
    var loading by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(locationAllowed, refresh) {
        if (locationAllowed) { loading = true; weather = loadWippixWeather(context); loading = false }
    }
    val isDarkWidget = LocalWippixSettingsDark.current
    val shape = RoundedCornerShape(24.dp)
    LiquidGlassPanel(
        modifier = modifier.aspectRatio(1f).clickable {
            if (!locationAllowed) askLocation.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
            else refresh++
        },
        shape = shape,
        dockStyle = true,
        cornerRadiusDp = 24f,
        tintOverride = if (isDarkWidget) Color(0xFF0A1428) else Color(0xFF0B53B8),
        tintAlphaOverride = if (isDarkWidget) 0.72f else 0.76f,
        frostStrength = 0.28f,
        refractionStrength = 1.05f
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        if (isDarkWidget) {
                            listOf(
                                Color(0xCC091224),
                                Color(0xBB10203E),
                                Color(0xAA17315E)
                            )
                        } else {
                            listOf(
                                Color(0xDD0047AB),
                                Color(0xCC1565C0),
                                Color(0xBB2E86DE)
                            )
                        }
                    )
                )
                .padding(14.dp)
        ) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            weather?.location?.takeIf { it.isNotBlank() } ?: "Weather",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            Icons.Default.NearMe,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.9f),
                            modifier = Modifier.size(11.dp)
                        )
                    }
                    Text(
                        weather?.let { "${it.temperature}°" } ?: if (loading) "…" else "—°",
                        color = Color.White,
                        fontSize = 44.sp,
                        fontWeight = FontWeight.Light,
                        letterSpacing = (-2).sp,
                        lineHeight = 46.sp
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val weatherIcon = when {
                        weather?.condition?.contains("Rain", true) == true ||
                            weather?.condition?.contains("Shower", true) == true -> Icons.Default.WaterDrop
                        weather?.condition?.contains("Cloud", true) == true -> Icons.Default.Cloud
                        weather?.condition?.contains("Snow", true) == true -> Icons.Default.AcUnit
                        else -> Icons.Default.WbSunny
                    }
                    val iconTint = if (weatherIcon == Icons.Default.WbSunny) Color(0xFFFFE259) else Color.White
                    Icon(weatherIcon, null, tint = iconTint, modifier = Modifier.size(16.dp))
                    Text(
                        weather?.condition ?: if (!locationAllowed) "Tap to enable" else "Local Forecast",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        weather?.let { "H:${it.temperature + 3}°  L:${it.temperature - 3}°" }
                        ?: if (!locationAllowed) "Location required" else "Tap to refresh",
                        color = Color(0xE0FFFFFF),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun InteractiveCalendarWidgetCard(modifier: Modifier) {
    val context = LocalContext.current
    val today = remember { Calendar.getInstance() }
    val weekday = remember { SimpleDateFormat("EEEE", Locale.getDefault()).format(Date()) }
    val dayNumber = today.get(Calendar.DAY_OF_MONTH)
    val isDarkWidget = LocalWippixSettingsDark.current
    val shape = RoundedCornerShape(24.dp)
    val monthName = remember { SimpleDateFormat("MMMM", Locale.getDefault()).format(Date()) }
    LiquidGlassPanel(
        modifier = modifier.aspectRatio(1f).clickable {
            runCatching {
                context.startActivity(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR))
            }
        },
        shape = shape,
        dockStyle = true,
        cornerRadiusDp = 24f,
        tintOverride = if (isDarkWidget) Color(0xFF161820) else Color(0xFFFAFAFD),
        tintAlphaOverride = if (isDarkWidget) 0.78f else 0.86f,
        frostStrength = 0.30f,
        refractionStrength = 1.0f
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        if (isDarkWidget) listOf(Color(0xCC1C1E28), Color(0xCC12141C))
                        else listOf(Color(0xE6FFFFFF), Color(0xD9F4F6FA))
                    ),
                    shape
                )
                .padding(14.dp)
        ) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    Text(
                        weekday.uppercase(Locale.getDefault()),
                        color = if (isDarkWidget) Color(0xFFFF453A) else Color(0xFFFF3B30),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    )
                    Text(
                        dayNumber.toString(),
                        color = if (isDarkWidget) Color.White else Color(0xFF111216),
                        fontSize = 44.sp,
                        fontWeight = FontWeight.Light,
                        letterSpacing = (-1.8).sp,
                        lineHeight = 46.sp
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        monthName,
                        color = if (isDarkWidget) Color(0xFFE6EAF2) else Color(0xFF3A3C44),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "No events today",
                        color = if (isDarkWidget) Color(0xFF98A0B2) else Color(0xFF787B86),
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun SmartWidgetCard(
    modifier: Modifier,
    initialWidget: String,
    widgets: List<String>,
    onOpen: (String) -> Unit
) {
    var selectedIndex by remember(initialWidget) {
        mutableIntStateOf(widgets.indexOf(initialWidget).coerceAtLeast(0))
    }
    val selected = widgets[selectedIndex.coerceIn(widgets.indices)]
    val context = LocalContext.current
    val batteryPercent = remember {
        runCatching {
            val battery = context.getSystemService(Context.BATTERY_SERVICE) as android.os.BatteryManager
            battery.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)
        }.getOrDefault(-1)
    }
    val today = remember {
        SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(Date())
    }
    LiquidGlassPanel(
        modifier.height(112.dp).pointerInput(selectedIndex) {
            var distance = 0f
            detectVerticalDragGestures(
                onVerticalDrag = { change, amount -> distance += amount; change.consume() },
                onDragEnd = {
                    if (distance > 18.dp.toPx()) selectedIndex = (selectedIndex + 1) % widgets.size
                    else if (distance < -18.dp.toPx()) selectedIndex = (selectedIndex - 1 + widgets.size) % widgets.size
                    distance = 0f
                },
                onDragCancel = { distance = 0f }
            )
        }.clickable { onOpen(selected) },
        RoundedCornerShape(22.dp), dockStyle = true
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                AnimatedContent(targetState = selected, label = "smart-widget-icon") { item ->
                    Icon(
                        when (item) {
                            "Weather" -> Icons.Default.WbSunny
                            "Maps" -> Icons.Default.Map
                            "Calendar" -> Icons.Default.CalendarToday
                            else -> Icons.Default.BatteryChargingFull
                        },
                        contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp)
                    )
                }
                if (initialWidget == "Smart Stack") Text("SMART STACK", color = Color(0xDFFFFFFF), fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                Text("${selectedIndex + 1}/${widgets.size}", color = Color(0xBFFFFFFF),
                    fontSize = 9.sp, fontWeight = FontWeight.Medium)
            }
            AnimatedContent(
                targetState = selected,
                transitionSpec = {
                    val movingForward = widgets.indexOf(targetState) >= widgets.indexOf(initialState)
                    val incomingOffset: (Int) -> Int = { height -> if (movingForward) height / 3 else -height / 3 }
                    val outgoingOffset: (Int) -> Int = { height -> if (movingForward) -height / 4 else height / 4 }
                    (fadeIn(tween(170, easing = FastOutSlowInEasing)) +
                        slideInVertically(
                            animationSpec = androidx.compose.animation.core.spring(
                                dampingRatio = 0.9f, stiffness = 460f
                            ),
                            initialOffsetY = incomingOffset
                        )) togetherWith
                        (fadeOut(tween(125, easing = FastOutSlowInEasing)) +
                            slideOutVertically(
                                animationSpec = tween(155, easing = FastOutSlowInEasing),
                                targetOffsetY = outgoingOffset
                            ))
                },
                label = "smart-widget-content"
            ) { item ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    when (item) {
                        "Weather" -> {
                            Text("Weather", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text("Tap for local forecast", color = Color(0xDDEEF2F8), fontSize = 9.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        "Maps" -> {
                            Text("Nearby places", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text("Google Maps", color = Color(0xDDEEF2F8), fontSize = 9.sp)
                        }
                        "Calendar" -> {
                            Text(today, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text("Open your calendar", color = Color(0xDDEEF2F8), fontSize = 9.sp)
                        }
                        else -> {
                            Text(if (batteryPercent in 0..100) "$batteryPercent% battery" else "Battery",
                                color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text("Device status", color = Color(0xDDEEF2F8), fontSize = 9.sp)
                        }
                    }
                }
            }
        }
    }
}

private fun openSmartWidget(context: Context, widget: String) {
    val intent = when (widget) {
        "Maps" -> Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=nearby"))
            .setPackage("com.google.android.apps.maps")
        "Calendar" -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR)
        "Battery" -> Intent(Intent.ACTION_POWER_USAGE_SUMMARY)
        else -> Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=weather"))
    }
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
        val fallback = when (widget) {
            "Maps" -> Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=nearby"))
            "Calendar" -> Intent(Intent.ACTION_VIEW, Uri.parse("content://com.android.calendar/time"))
            else -> Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=weather"))
        }
        runCatching { context.startActivity(fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

@Composable
private fun IOSMiniWidget(
    modifier: Modifier, eyebrow: String, title: String, subtitle: String, icon: ImageVector, heightDp: Float, onClick: () -> Unit
) {
    LiquidGlassPanel(modifier.height(heightDp.dp).clickable(onClick = onClick), RoundedCornerShape(23.dp)) {
        Column(Modifier.fillMaxSize().padding(horizontal = 13.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Color(0xDDEEF2F8), fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        }
    }
}

@Composable
private fun IOSCircleButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    val settingsDark = LocalWippixSettingsDark.current
    LiquidGlassPanel(Modifier.size(39.dp).clickable(onClick = onClick), CircleShape) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Icon(
            icon,
            contentDescription = label,
            tint = if (settingsDark) Color.White else Color(0xFF17181C),
            modifier = Modifier.size(19.dp)
        )
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun IOSAppIcon(
    app: LauncherApp,
    editing: Boolean = false,
    hideLabel: Boolean = false,
    onClick: () -> Unit,
    onPosition: (androidx.compose.ui.geometry.Rect) -> Unit = {},
    onMove: (Offset) -> Unit = {},
    onContextMenu: () -> Unit = {},
    onRemoveFromHome: (String) -> Unit = {}
) {
    val iconAppearance = LocalWippixIconAppearance.current
    val iOSInspiredIcons = true
    val iconColorFilter = wippixIconColorFilter(iconAppearance)
    val context = LocalContext.current
    val view = LocalView.current
    val customBitmap = remember(app.customIconUri) { runCatching { app.customIconUri?.let { context.contentResolver.openInputStream(Uri.parse(it))?.use { stream -> BitmapFactory.decodeStream(stream)?.asImageBitmap() } } }.getOrNull() }
    var dragDelta by remember(app.packageName) { mutableStateOf(Offset.Zero) }
    val pressInteraction = remember { MutableInteractionSource() }
    val pressed by pressInteraction.collectIsPressedAsState()
    val iconPressScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = WippixSprings.iconPress(),
        label = "home-icon-press-scale"
    )
    val currentOnMove by rememberUpdatedState(onMove)
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnContextMenu by rememberUpdatedState(onContextMenu)
    val currentEditing by rememberUpdatedState(editing)
    val wobbleAngle = rememberWippixWobble(editing, "home-icon-wobble")
    val animatedDragScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (dragDelta != Offset.Zero) 1.09f else 1f,
        animationSpec = WippixSprings.bouncyPop(),
        label = "home-icon-drag-scale"
    )
    Column(
        Modifier.fillMaxWidth()
            .combinedClickable(
                enabled = !editing,
                interactionSource = pressInteraction,
                indication = null,
                onClick = {
                    WippixHaptics.tap(view)
                    currentOnClick()
                },
                onLongClick = {
                    WippixHaptics.longPress(view)
                    currentOnContextMenu()
                }
            )
            .pointerInput(app.packageName, editing) {
                if (editing) {
                    detectDragGesturesAfterLongPress(
                        onDragEnd = {
                            if (dragDelta != Offset.Zero) currentOnMove(dragDelta)
                            dragDelta = Offset.Zero
                        },
                        onDragCancel = { dragDelta = Offset.Zero },
                        onDrag = { change, amount ->
                            dragDelta += amount
                            change.consume()
                        }
                    )
                }
            }
            .graphicsLayer {
                translationX = dragDelta.x
                translationY = dragDelta.y
                scaleX = animatedDragScale * iconPressScale
                scaleY = animatedDragScale * iconPressScale
                rotationZ = if (editing) wobbleAngle else 0f
            }
            .clip(RoundedCornerShape(17.dp))
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(Modifier.onGloballyPositioned { onPosition(it.boundsInRoot()) }) {
            val homeIconSize = if (hideLabel) 62.dp else 58.dp
            IOS27AppIconTile(
                bitmap = customBitmap ?: app.icon,
                packageName = app.packageName,
                label = app.label,
                size = homeIconSize,
                appearance = iconAppearance,
                hasCustomBitmap = customBitmap != null
            )
            if (editing) {
                // Authentic iOS 27 frosted glass minus badge
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .offset(x = (-6).dp, y = (-6).dp)
                        .size(22.dp)
                        .shadow(4.dp, CircleShape)
                        .clip(CircleShape)
                        .background(Color(0xD6E4E7F0))
                        .border(0.8.dp, Color(0xE8FFFFFF), CircleShape)
                        .clickable { onRemoveFromHome(app.packageName) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Remove,
                        contentDescription = "Remove ${app.label} from Home Screen",
                        tint = Color(0xFF1C1D22),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
        if (!hideLabel) Text(
            app.label,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            style = TextStyle(shadow = Shadow(Color(0x99000000), Offset(0f, 1f), 4f))
        )
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun IOSDockApp(
    app: LauncherApp,
    onLaunch: (String) -> Unit,
    onPosition: (androidx.compose.ui.geometry.Rect) -> Unit,
    onMove: (Offset) -> Unit,
    editing: Boolean,
    onContextMenu: () -> Unit,
    onRemoveFromDock: () -> Unit = {},
    iconSize: Float = 60f
) {
    val iconAppearance = LocalWippixIconAppearance.current
    val context = LocalContext.current
    val view = LocalView.current
    val customBitmap = remember(app.customIconUri) { runCatching { app.customIconUri?.let { context.contentResolver.openInputStream(Uri.parse(it))?.use { stream -> BitmapFactory.decodeStream(stream)?.asImageBitmap() } } }.getOrNull() }
    var dragDelta by remember(app.packageName) { mutableStateOf(Offset.Zero) }
    val currentLaunch by rememberUpdatedState(onLaunch)
    val currentMove by rememberUpdatedState(onMove)
    val currentContextMenu by rememberUpdatedState(onContextMenu)
    val wobbleAngle = rememberWippixWobble(editing, "dock-icon-wobble")
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val animatedDragScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = when {
            dragDelta != Offset.Zero -> 1.15f
            pressed -> 0.90f
            else -> 1f
        },
        animationSpec = WippixSprings.iconPress(),
        label = "dock-icon-press-and-drag-scale"
    )
    val dockGestureModifier = if (editing) {
        Modifier.pointerInput(app.packageName, editing) {
            detectDragGesturesAfterLongPress(
                onDragStart = { WippixHaptics.longPress(view) },
                onDragEnd = {
                    if (dragDelta != Offset.Zero) currentMove(dragDelta)
                    dragDelta = Offset.Zero
                },
                onDragCancel = { dragDelta = Offset.Zero },
                onDrag = { change, amount ->
                    dragDelta += amount
                    change.consume()
                }
            )
        }
    } else {
        Modifier.combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = {
                WippixHaptics.tap(view)
                currentLaunch(app.packageName)
            },
            onLongClick = {
                WippixHaptics.longPress(view)
                currentContextMenu()
            }
        )
    }
    Box(
        Modifier.size((iconSize + 10f).dp)
            .onGloballyPositioned { onPosition(it.boundsInRoot()) }
            .then(dockGestureModifier)
            .graphicsLayer {
                translationX = dragDelta.x
                translationY = dragDelta.y
                scaleX = animatedDragScale
                scaleY = animatedDragScale
                rotationZ = if (editing) wobbleAngle else 0f
            },
        contentAlignment = Alignment.Center
    ) {
        IOS27AppIconTile(
            bitmap = customBitmap ?: app.icon,
            packageName = app.packageName,
            label = app.label,
            size = iconSize.dp,
            appearance = iconAppearance,
            hasCustomBitmap = customBitmap != null
        )
        if (editing) {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .offset(x = (-2).dp, y = (-2).dp)
                    .size(21.dp)
                    .shadow(4.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color(0xD6E4E7F0))
                    .border(0.8.dp, Color(0xE8FFFFFF), CircleShape)
                    .clickable(onClick = onRemoveFromDock),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Remove,
                    contentDescription = "Remove ${app.label} from Dock",
                    tint = Color(0xFF1C1D22),
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}

@Composable
private fun CustomizeIconsScreen(
    apps: List<LauncherApp>, customIconUris: Map<String, String>, iconAppearance: String,
    onIconAppearanceChanged: (String) -> Unit, onCustomIconUriChanged: (String, String?) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val dark = LocalWippixSettingsDark.current
    val primary = if (dark) Color.White else Color(0xFF17181C)
    val secondary = if (dark) Color(0xDDEEF2F8) else Color(0xFF666872)
    var draftAppearance by remember(iconAppearance) { mutableStateOf(iconAppearance) }
    var selectedPackage by remember { mutableStateOf<String?>(null) }
    var search by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val pkg = selectedPackage
        if (uri != null && pkg != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            onCustomIconUriChanged(pkg, uri.toString())
        }
        selectedPackage = null
    }
    Column(Modifier.fillMaxSize().background(if (dark) Color(0xFF101216) else Color(0xFFF2F2F7))
        .statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 21.dp),
        verticalArrangement = Arrangement.spacedBy(15.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IOSCircleButton(Icons.Default.ChevronLeft, "Back", onBack)
            Spacer(Modifier.width(13.dp))
            Column {
                Text("HOME SCREEN", color = secondary, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Text("Customize Icons", color = primary, fontSize = 27.sp, fontWeight = FontWeight.Bold)
            }
        }
        Text("Choose a style for your app icons, or give individual apps your own image.", color = secondary, fontSize = 12.sp)
        IOSSettingsGroup {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("ICON STYLE", color = secondary, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                listOf("iOS 27 Glass", "Clear Glass", "Dark Icons", "Light Icons",
                    "Tinted · Blue", "Tinted · Violet", "Tinted · Mint", "Tinted · Rose", "Tinted · Gold",
                    "Keep Current Icons").forEach { option ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                        WippixHaptics.tick(view)
                        draftAppearance = option
                    }.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(option, color = primary, modifier = Modifier.weight(1f), fontSize = 13.sp)
                        if (draftAppearance == option) Icon(Icons.Default.CheckCircle, null, tint = Color(0xFF1677F8))
                    }
                }
                Spacer(Modifier.height(4.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0A84FF))
                        .clickable {
                            WippixHaptics.confirm(view)
                            onIconAppearanceChanged(draftAppearance)
                            android.widget.Toast.makeText(
                                context,
                                "Applied \"$draftAppearance\" icons to Home Screen & Dock",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                            onBack()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Apply \"$draftAppearance\" Icons",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        Text("CUSTOM APP ICONS", color = secondary, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(if (dark) Color(0x24FFFFFF) else Color.White)
            .padding(horizontal = 12.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Search, null, tint = secondary)
            Spacer(Modifier.width(8.dp))
            BasicTextField(search, { search = it }, modifier = Modifier.weight(1f),
                textStyle = TextStyle(color = primary, fontSize = 13.sp),
                decorationBox = { inner -> if (search.isEmpty()) Text("Search apps", color = secondary, fontSize = 13.sp); inner() })
        }
        IOSSettingsGroup {
            Column {
                apps.filter { it.label.contains(search, true) || it.packageName.contains(search, true) }
                    .forEachIndexed { index, app ->
                        val uri = customIconUris[app.packageName]
                        val customBitmap = remember(uri) { runCatching {
                            uri?.let { context.contentResolver.openInputStream(Uri.parse(it))?.use { stream -> BitmapFactory.decodeStream(stream)?.asImageBitmap() } }
                        }.getOrNull() }
                        Row(Modifier.fillMaxWidth().clickable {
                            selectedPackage = app.packageName
                            picker.launch(arrayOf("image/*"))
                        }.padding(horizontal = 13.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                            if (customBitmap != null) Image(customBitmap, null, Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)))
                            else Image(app.icon, app.label, Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)))
                            Column(Modifier.weight(1f)) {
                                Text(app.label, color = primary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text(if (uri != null) "Custom image applied · Tap to replace" else "Use a custom image",
                                    color = secondary, fontSize = 10.sp)
                            }
                            Icon(Icons.Default.AddPhotoAlternate, null, tint = secondary)
                        }
                        if (index < apps.size - 1) Box(Modifier.fillMaxWidth().height(1.dp)
                            .background(if (dark) Color(0x28FFFFFF) else Color(0xFFD9DAE0)))
                    }
            }
        }
        Text("Custom images are saved per app and used on both the Home Screen and dock. Select a square image for the cleanest result.",
            color = secondary, fontSize = 10.sp, lineHeight = 15.sp)
    }
}

@Composable
private fun WippixUpdateWelcome(
    version: String,
    previousVersion: String,
    onContinue: () -> Unit
) {
    val reduceMotion = LocalWippixReduceMotion.current
    val view = LocalView.current
    val infinite = rememberInfiniteTransition(label = "update-welcome-v2")
    val auroraPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(11000, easing = LinearEasing)),
        label = "welcome-aurora"
    )
    val ringAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing)),
        label = "welcome-ring"
    )
    val emblemBreath by infinite.animateFloat(
        initialValue = 0.97f,
        targetValue = 1.035f,
        animationSpec = infiniteRepeatable(tween(1900, easing = FastOutSlowInEasing), repeatMode = RepeatMode.Reverse),
        label = "welcome-breath"
    )

    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { revealed = true }

    val entranceScale by animateFloatAsState(
        targetValue = if (revealed) 1f else 0.78f,
        animationSpec = if (reduceMotion) tween(1) else WippixSprings.bouncyPop(),
        label = "welcome-entrance-scale"
    )
    val entranceAlpha by animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = tween(if (reduceMotion) 1 else 420),
        label = "welcome-entrance-alpha"
    )

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF050812))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            ),
        contentAlignment = Alignment.Center
    ) {
        // Pure GPU-accelerated Liquid Aurora canvas (0ms blur overhead, 120fps)
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawRect(Brush.verticalGradient(listOf(Color(0xFF050914), Color(0xFF0B1730), Color(0xFF04070F))))
            val p = if (reduceMotion) 0f else auroraPhase
            val c1 = Offset(w * (0.28f + 0.14f * kotlin.math.cos(p)), h * (0.22f + 0.08f * kotlin.math.sin(p)))
            val c2 = Offset(w * (0.76f + 0.12f * kotlin.math.sin(p)), h * (0.76f + 0.08f * kotlin.math.cos(p)))
            drawCircle(
                Brush.radialGradient(listOf(Color(0x5538B6FF), Color.Transparent), center = c1, radius = w * 0.85f),
                radius = w * 0.85f,
                center = c1
            )
            drawCircle(
                Brush.radialGradient(listOf(Color(0x489B5DE5), Color.Transparent), center = c2, radius = w * 0.88f),
                radius = w * 0.88f,
                center = c2
            )
        }

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 28.dp, vertical = 24.dp)
                .graphicsLayer {
                    alpha = entranceAlpha
                    scaleX = entranceScale
                    scaleY = entranceScale
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(Modifier.size(168.dp), contentAlignment = Alignment.Center) {
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    val outerStroke = 4.dp.toPx()
                    val innerStroke = 2.dp.toPx()
                    val rOuter = size.minDimension * 0.45f
                    val rInner = size.minDimension * 0.38f

                    drawCircle(Color.White.copy(alpha = 0.08f), rOuter, style = androidx.compose.ui.graphics.drawscope.Stroke(outerStroke))
                    drawArc(
                        Brush.sweepGradient(listOf(Color.Transparent, Color(0xFF4FACFE), Color(0xFF00F2FE), Color(0xFFB388FF), Color.Transparent)),
                        startAngle = if (reduceMotion) -90f else ringAngle,
                        sweepAngle = 210f,
                        useCenter = false,
                        topLeft = Offset(center.x - rOuter, center.y - rOuter),
                        size = androidx.compose.ui.geometry.Size(rOuter * 2, rOuter * 2),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(outerStroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    )
                    drawArc(
                        Brush.sweepGradient(listOf(Color.Transparent, Color(0xAA00F2FE), Color(0xAA64E6B1), Color.Transparent)),
                        startAngle = if (reduceMotion) 90f else -ringAngle * 1.35f,
                        sweepAngle = 140f,
                        useCenter = false,
                        topLeft = Offset(center.x - rInner, center.y - rInner),
                        size = androidx.compose.ui.geometry.Size(rInner * 2, rInner * 2),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(innerStroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    )
                }

                Box(
                    Modifier
                        .size(104.dp)
                        .graphicsLayer {
                            val b = if (reduceMotion) 1f else emblemBreath
                            scaleX = b
                            scaleY = b
                        }
                        .clip(RoundedCornerShape(32.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFF4FACFE), Color(0xFF2F80ED), Color(0xFF8E54E9))))
                        .border(1.5.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(32.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(R.drawable.wippix_logo),
                        contentDescription = "Wippix logo",
                        modifier = Modifier.size(74.dp),
                        contentScale = androidx.compose.ui.layout.ContentScale.Fit
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            Box(
                Modifier
                    .clip(CircleShape)
                    .background(Color(0xFF00F2FE).copy(alpha = 0.14f))
                    .border(1.dp, Color(0xFF66D1FF).copy(alpha = 0.45f), CircleShape)
                    .padding(horizontal = 14.dp, vertical = 5.dp)
            ) {
                Text(
                    "UPDATE COMPLETE",
                    color = Color(0xFF9BE7FF),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp
                )
            }

            Spacer(Modifier.height(10.dp))

            Text(
                "Wippix $version",
                color = Color.White,
                fontSize = 38.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-1.4).sp,
                style = TextStyle(shadow = Shadow(Color(0x994FACFE), Offset.Zero, 26f))
            )

            Spacer(Modifier.height(8.dp))

            Text(
                "Updated smoothly from $previousVersion. All your apps, widgets, and settings are ready.",
                color = Color.White.copy(alpha = 0.74f),
                fontSize = 14.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(28.dp))

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0xFF4FACFE), Color(0xFF00F2FE))))
                    .border(1.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(22.dp))
                    .clickable {
                        WippixHaptics.confirm(view)
                        onContinue()
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("Continue to Home", color = Color(0xFF04111D), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
private fun WippixUpdateExperience(
    updateState: UpdateUiState,
    onDone: () -> Unit,
    onInstallUpdate: () -> Unit
) {
    val reduceMotion = LocalWippixReduceMotion.current
    val view = LocalView.current
    val progress by animateFloatAsState(
        targetValue = updateState.downloadProgress.coerceIn(0, 100) / 100f,
        animationSpec = if (reduceMotion) tween(1) else WippixSprings.updateMorph(),
        label = "update-progress-v2"
    )
    val isReady = updateState.downloadedFilePath != null && !updateState.isBusy
    val isVerifying = updateState.downloadProgress >= 100 && updateState.isBusy

    val infinite = rememberInfiniteTransition(label = "wippix-update-v2")
    val orbitAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing)),
        label = "update-orbit-v2"
    )
    val shimmer by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing)),
        label = "update-shimmer-v2"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.965f,
        targetValue = 1.035f,
        animationSpec = infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), repeatMode = RepeatMode.Reverse),
        label = "update-pulse-v2"
    )

    val statusTitle = when {
        isReady -> "Ready to Install"
        isVerifying -> "Verifying Package"
        updateState.downloadProgress > 0 -> "Downloading Update"
        else -> "Preparing Update"
    }
    val statusDetail = when {
        isReady -> "Verified · Tap Install Now to finish"
        isVerifying -> "Checking integrity before handoff"
        updateState.downloadProgress > 0 -> "${updateState.downloadProgress}% complete"
        else -> "Connecting to Wippix releases..."
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF040710))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            ),
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawRect(Brush.verticalGradient(listOf(Color(0xFF040814), Color(0xFF0C1833), Color(0xFF04070F))))
            val rad = Math.toRadians((if (reduceMotion) 0f else orbitAngle).toDouble())
            val glowCenter = Offset(
                w * 0.5f + kotlin.math.cos(rad).toFloat() * w * 0.14f,
                h * 0.36f + kotlin.math.sin(rad).toFloat() * h * 0.06f
            )
            drawCircle(
                Brush.radialGradient(
                    listOf(if (isReady) Color(0x4434C759) else Color(0x484FACFE), Color.Transparent),
                    center = glowCenter,
                    radius = w * 0.78f
                ),
                radius = w * 0.78f,
                center = glowCenter
            )
        }

        Column(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Box(Modifier.size(176.dp), contentAlignment = Alignment.Center) {
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    val stroke = 6.dp.toPx()
                    val r = size.minDimension * 0.44f
                    val topLeft = Offset(center.x - r, center.y - r)
                    val arcSize = androidx.compose.ui.geometry.Size(r * 2, r * 2)

                    drawCircle(Color.White.copy(alpha = 0.09f), r, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))

                    val sweep = when {
                        isReady -> 360f
                        progress > 0f -> (360f * progress).coerceAtLeast(12f)
                        updateState.isBusy -> 125f
                        else -> 0f
                    }
                    val start = if (progress > 0f || isReady) -90f else orbitAngle - 90f
                    if (sweep > 0f) {
                        val arcColors = if (isReady) {
                            listOf(Color(0xFF34C759), Color(0xFF63E6BE), Color(0xFF00F2FE), Color(0xFF34C759))
                        } else {
                            listOf(Color(0xFF4FACFE), Color(0xFF00F2FE), Color(0xFF9B5DE5), Color(0xFF4FACFE))
                        }
                        drawArc(
                            Brush.sweepGradient(arcColors),
                            startAngle = start,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        )
                    }
                }

                Box(
                    Modifier
                        .size(100.dp)
                        .graphicsLayer {
                            val s = if (reduceMotion || isReady) 1f else pulse
                            scaleX = s
                            scaleY = s
                        }
                        .clip(RoundedCornerShape(30.dp))
                        .background(
                            Brush.linearGradient(
                                if (isReady) listOf(Color(0xFF00B894), Color(0xFF34C759))
                                else listOf(Color(0xFF4FACFE), Color(0xFF2F80ED), Color(0xFF8E54E9))
                            )
                        )
                        .border(1.5.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(30.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(R.drawable.wippix_logo),
                        contentDescription = "Wippix logo",
                        modifier = Modifier.size(70.dp),
                        contentScale = androidx.compose.ui.layout.ContentScale.Fit
                    )
                    this@Column.AnimatedVisibility(
                        visible = isReady,
                        modifier = Modifier.align(Alignment.BottomEnd).offset(x = 4.dp, y = 4.dp),
                        enter = fadeIn(tween(200)) + scaleIn(initialScale = 0.5f, animationSpec = WippixSprings.bouncyPop())
                    ) {
                        Box(
                            Modifier.size(28.dp).clip(CircleShape).background(Color(0xFF34C759))
                                .border(2.dp, Color(0xFF07111F), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Check, contentDescription = "Verified", tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            Box(
                Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                    .padding(horizontal = 14.dp, vertical = 5.dp)
            ) {
                Text(
                    "WIPPIX ${updateState.availableVersionName ?: "0.9.18.2"}",
                    color = if (isReady) Color(0xFF63E6BE) else Color(0xFF66D1FF),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.8.sp
                )
            }

            androidx.compose.animation.AnimatedContent(
                targetState = statusTitle,
                transitionSpec = {
                    (fadeIn(tween(220)) + scaleIn(initialScale = 0.94f, animationSpec = WippixSprings.updateMorph())) togetherWith
                        (fadeOut(tween(150)) + scaleOut(targetScale = 1.04f))
                },
                label = "update-title-v2"
            ) { title ->
                Text(
                    title,
                    color = Color.White,
                    fontSize = 27.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.8).sp,
                    textAlign = TextAlign.Center
                )
            }

            Text(
                statusDetail,
                color = if (isReady) Color(0xFF8CE99A) else Color.White.copy(alpha = 0.75f),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )

            // Sleek pill progress bar with animated shimmer
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.11f))
            ) {
                if (progress > 0f || isReady) {
                    val fillFraction = if (isReady) 1f else progress
                    Box(
                        Modifier
                            .fillMaxWidth(fillFraction)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(
                                Brush.horizontalGradient(
                                    if (isReady) listOf(Color(0xFF34C759), Color(0xFF63E6BE))
                                    else listOf(Color(0xFF4FACFE), Color(0xFF00F2FE), Color(0xFF9B5DE5))
                                )
                            )
                    )
                } else if (updateState.isBusy && !reduceMotion) {
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        val segW = maxWidth * 0.30f
                        val travel = (maxWidth - segW).coerceAtLeast(0.dp)
                        Box(
                            Modifier
                                .width(segW)
                                .offset(x = travel * shimmer)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(Brush.horizontalGradient(listOf(Color.Transparent, Color(0xFF66D1FF), Color.Transparent)))
                        )
                    }
                }
            }

            if (updateState.message.isNotBlank()) {
                Text(
                    updateState.message,
                    color = Color.White.copy(alpha = 0.62f),
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
            }

            AnimatedVisibility(
                visible = isReady,
                enter = fadeIn(tween(260)) + scaleIn(initialScale = 0.92f, animationSpec = WippixSprings.bouncyPop()),
                exit = fadeOut(tween(150))
            ) {
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        Modifier
                            .weight(1f)
                            .height(52.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color.White.copy(alpha = 0.10f))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(20.dp))
                            .clickable {
                                WippixHaptics.tick(view)
                                onDone()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Later", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Box(
                        Modifier
                            .weight(1.4f)
                            .height(52.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Brush.horizontalGradient(listOf(Color(0xFF4FACFE), Color(0xFF00F2FE))))
                            .border(1.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                            .clickable {
                                WippixHaptics.confirm(view)
                                onInstallUpdate()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Install Now", color = Color(0xFF04111D), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun IOS27NavRow(
    icon: ImageVector,
    iconBg: Color,
    title: String,
    value: String = "",
    badgeCount: Int = 0,
    showDivider: Boolean = false,
    onClick: () -> Unit
) {
    val dark = LocalWippixSettingsDark.current
    val primary = if (dark) Color.White else Color(0xFF17181C)
    val secondary = if (dark) Color(0xDDEEF2F8) else Color(0xFF666872)
    val divider = if (dark) Color(0x35FFFFFF) else Color(0xFFD9DAE0)
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 15.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            Box(
                Modifier
                    .size(31.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            }
            Text(
                title,
                color = primary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Normal,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (badgeCount > 0) {
                Box(
                    Modifier
                        .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFF3B30))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("$badgeCount", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            } else if (value.isNotBlank()) {
                Text(
                    value,
                    color = secondary,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                Icons.Default.ChevronRight,
                contentDescription = null,
                tint = secondary.copy(alpha = 0.65f),
                modifier = Modifier.size(18.dp)
            )
        }
        if (showDivider) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 59.dp)
                    .height(0.6.dp)
                    .background(divider)
            )
        }
    }
}

@Composable
private fun IOS27SubHeader(title: String, onBackToRoot: () -> Unit) {
    val dark = LocalWippixSettingsDark.current
    val primary = if (dark) Color.White else Color(0xFF17181C)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            Modifier
                .clip(CircleShape)
                .clickable(onClick = onBackToRoot)
                .padding(vertical = 6.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.ChevronLeft,
                contentDescription = "Settings",
                tint = Color(0xFF007AFF),
                modifier = Modifier.size(26.dp)
            )
            Text(
                "Settings",
                color = Color(0xFF007AFF),
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium
            )
        }
        Spacer(Modifier.weight(1f))
        Text(
            title,
            color = primary,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.width(72.dp))
    }
}

@Composable
private fun IOS27HeroCard(icon: ImageVector, iconBg: Color, title: String, subtitle: String) {
    val dark = LocalWippixSettingsDark.current
    val primary = if (dark) Color.White else Color(0xFF17181C)
    val secondary = if (dark) Color(0xDDEEF2F8) else Color(0xFF666872)
    IOSSettingsGroup {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
            }
            Text(title, color = primary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Text(
                subtitle,
                color = secondary,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}

@Composable
private fun SettingsScreen(
    apps: List<LauncherApp>,
    dockPackages: List<String>,
    homeWidgetHeightDp: Float,
    onWidgetHeightChanged: (Float) -> Unit,
    onOpenDockSettings: () -> Unit,
    onOpenLockScreenSettings: () -> Unit,
    iconAppearance: String,
    onIconAppearanceChanged: (String) -> Unit,
    settingsTheme: String,
    onSettingsThemeChanged: (String) -> Unit,
    onMotionSettingsChanged: (Boolean, Float) -> Unit,
    liteMode: Boolean = false,
    onLiteModeChanged: (Boolean) -> Unit = {},
    appVersion: String,
    updateState: UpdateUiState,
    dynamicIslandEnabled: Boolean,
    iosStatusBarEnabled: Boolean,
    onIosStatusBarEnabledChanged: (Boolean) -> Unit,
    onBack: () -> Unit,
    onOpenDynamicIsland: () -> Unit,
    onOpenCustomizeIcons: () -> Unit = {},
    onCheckUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onChooseBuiltinWallpaper: () -> Unit,
    onPickWallpaper: () -> Unit,
    onResetWallpaper: () -> Unit,
    onPickLockWallpaper: () -> Unit = {},
    onResetLockWallpaper: () -> Unit = {},
    onApplyLockScreenWallpaper: () -> Unit,
    onOpenCursed000: () -> Unit = {},
    onRerunSetup: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = context as? androidx.lifecycle.LifecycleOwner
    var permissionsRefresh by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permissionsRefresh++
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose { lifecycleOwner?.lifecycle?.removeObserver(observer) }
    }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { permissionsRefresh++ }
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissionsRefresh++ }
    val settingsDark = LocalWippixSettingsDark.current
    val settingsPrimary = if (settingsDark) Color.White else Color(0xFF17181C)
    val settingsSecondary = if (settingsDark) Color(0xDDEEF2F8) else Color(0xFF666872)
    val settingsTile = if (settingsDark) Color(0x24FFFFFF) else Color(0xFFE9EAF0)
    val settingsDivider = if (settingsDark) Color(0x35FFFFFF) else Color(0xFFD9DAE0)
    var showUpdatesPage by remember { mutableStateOf(false) }
    var archivedBuilds by remember { mutableStateOf<List<ArchivedBuild>>(emptyList()) }
    var archiveLoading by remember { mutableStateOf(false) }
    var timeMachineOldestFirst by remember { mutableStateOf(false) }
    var pendingDowngradeBuild by remember { mutableStateOf<ArchivedBuild?>(null) }
    var downgradeDownloaded by remember { mutableStateOf(false) }
    var settingsSearch by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var backupStatus by remember { mutableStateOf("") }
    val settingsPrefs = remember { context.getSharedPreferences("wippix_settings", Context.MODE_PRIVATE) }

    fun exportWippixBackup() {
        runCatching {
            val all = settingsPrefs.all
            val obj = JSONObject()
            all.forEach { (k, v) ->
                when (v) {
                    is Boolean -> obj.put(k, v)
                    is Int -> obj.put(k, v)
                    is Float -> obj.put(k, v.toDouble())
                    is Long -> obj.put(k, v)
                    is String -> obj.put(k, v)
                }
            }
            java.io.File(context.filesDir, "wippix_setup_backup.json").writeText(obj.toString())
            backupStatus = "Setup saved ✓"
        }.onFailure { backupStatus = "Save failed" }
    }

    fun restoreWippixBackup() {
        runCatching {
            val file = java.io.File(context.filesDir, "wippix_setup_backup.json")
            if (!file.exists()) {
                backupStatus = "No backup yet"
                return
            }
            val obj = JSONObject(file.readText())
            val editor = settingsPrefs.edit()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.opt(k)
                when (v) {
                    is Boolean -> editor.putBoolean(k, v)
                    is Int -> editor.putInt(k, v)
                    is Double -> editor.putFloat(k, v.toFloat())
                    is Long -> editor.putLong(k, v)
                    is String -> editor.putString(k, v)
                }
            }
            editor.apply()
            backupStatus = "Restored ✓"
        }.onFailure { backupStatus = "Restore failed" }
    }

    LaunchedEffect(showUpdatesPage) {
        if (showUpdatesPage && archivedBuilds.isEmpty() && !archiveLoading) {
            archiveLoading = true
            archivedBuilds = withContext(Dispatchers.IO) {
                runCatching {
                    val connection = (URL("https://api.github.com/repos/Dnl24x/Wippix-Launcher/releases?per_page=100")
                        .openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 12000
                        readTimeout = 12000
                        setRequestProperty("User-Agent", "Wippix-Launcher-Android")
                        setRequestProperty("Accept", "application/vnd.github+json")
                    }
                    try {
                        if (connection.responseCode !in 200..299) throw IllegalStateException("Release archive unavailable")
                        val releases = JSONArray(connection.inputStream.bufferedReader().use { it.readText() })
                        val seenVersions = HashSet<String>()
                        (0 until releases.length()).mapNotNull { index ->
                            val release = releases.optJSONObject(index) ?: return@mapNotNull null
                            val tag = release.optString("tag_name")
                            val cleanVer = tag.removePrefix("v")
                                .substringBefore("-archive")
                                .substringBefore("-build-")
                                .trim()
                            if (cleanVer.isBlank() || !seenVersions.add(cleanVer)) return@mapNotNull null
                            val assets = release.optJSONArray("assets") ?: JSONArray()
                            val apk = (0 until assets.length()).mapNotNull { assets.optJSONObject(it) }
                                .firstOrNull { it.optString("name").endsWith(".apk", ignoreCase = true) }
                                ?: return@mapNotNull null
                            ArchivedBuild(cleanVer, apk.optString("browser_download_url"), release.optString("published_at"))
                        }.sortedWith { a, b -> compareWippixVersions(b.versionName, a.versionName) }
                    } finally {
                        connection.disconnect()
                    }
                }.getOrDefault(emptyList())
            }
            archiveLoading = false
        }
    }
    fun categoryForSection(section: String): String = when (section) {
        "PERSONALISATION", "APPEARANCE", "HOME SCREEN" -> "Look & Feel"
        "STATUS BAR", "LOCK SCREEN", "CONTROL CENTRE" -> "Island & Lock"
        else -> "System"
    }
    fun matchesSettingsSection(section: String, keywords: String): Boolean {
        if (settingsSearch.isNotBlank()) {
            return (section + " " + keywords).contains(settingsSearch.trim(), ignoreCase = true)
        }
        return selectedCategory == "All" || categoryForSection(section) == selectedCategory
    }
    val searchableSettingsSections = listOf(
        "PERSONALISATION" to "dock apps application icons dynamic island island settings",
        "APPEARANCE" to "theme light dark wallpaper background colour color",
        "STATUS BAR" to "status bar wifi wi-fi mobile cellular battery ios icons",
        "PERMISSIONS" to "permissions access notification accessibility camera location brightness focus do not disturb",
        "LOCK SCREEN" to "lock clock notifications notification preview widgets shortcuts wallpaper",
        "CONTROL CENTRE" to "control centre controls quick settings swipe up",
        "HOME SCREEN" to "home widgets size layout calendar weather",
        "ANIMATIONS & MOTION" to "animations motion reduce motion speed transitions screen navigation",
        "ACCOUNT" to "account discord sign in",
        "DIAGNOSTICS" to "diagnostics logs notifications bug report version android permissions",
        "SYSTEM" to "system default launcher installed apps updates",
        "ABOUT" to "about version maker developer"
    )
    val hasSettingsSearchResults = settingsSearch.isBlank() || searchableSettingsSections.any { (section, keywords) ->
        matchesSettingsSection(section, keywords)
    }
    var reduceMotion by remember { mutableStateOf(settingsPrefs.getBoolean("reduce_motion", false)) }
    var animationSpeed by remember { mutableFloatStateOf(settingsPrefs.getFloat("animation_speed", 1f).coerceIn(0.5f, 1.5f)) }
    var showDiagnostics by remember { mutableStateOf(false) }
    var lockScreenFeatureEnabled by remember { mutableStateOf(settingsPrefs.getBoolean("lock_screen_feature_enabled", true)) }
    var controlCentreFeatureEnabled by remember { mutableStateOf(settingsPrefs.getBoolean("control_centre_enabled", true)) }
    val notificationGroups = remember(showDiagnostics) {
        val history = runCatching { JSONArray(settingsPrefs.getString("notification_history", "[]")) }
            .getOrDefault(JSONArray())
        val items = (0 until history.length()).mapNotNull { history.optJSONObject(it) }
        items.groupBy { it.optString("app").ifBlank { "Other" } }
            .toList()
            .sortedByDescending { (_, group) -> group.maxOfOrNull { it.optLong("posted_at") } ?: 0L }
    }
    val offeredVersion = updateState.availableVersionName ?: appVersion
    val actionLabel = when {
        updateState.isBusy -> "Checking for updates…"
        updateState.updateAvailable && updateState.downloadedFilePath != null -> "Install Wippix $offeredVersion"
        updateState.updateAvailable -> "Download & Install Wippix $offeredVersion"
        else -> "Check for Updates"
    }
    val action = when {
        updateState.updateAvailable && updateState.downloadedFilePath != null -> onInstallUpdate
        updateState.updateAvailable -> onDownloadUpdate
        else -> onCheckUpdates
    }
    val notificationAccessEnabled = remember(context, permissionsRefresh) {
        val serviceId = android.content.ComponentName(context, WippixNotificationListenerService::class.java)
            .flattenToString()
        Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
            .orEmpty().split(':').contains(serviceId)
    }
    val accessibilityAccessEnabled = remember(context, permissionsRefresh) {
        val serviceId = android.content.ComponentName(context, WippixIslandOverlayService::class.java)
            .flattenToString()
        Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            .orEmpty().split(':').contains(serviceId)
    }
    val notificationPolicyEnabled = remember(context, permissionsRefresh) {
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .isNotificationPolicyAccessGranted
    }
    val modifySettingsEnabled = remember(context, permissionsRefresh) {
        Settings.System.canWrite(context)
    }
    val cameraPermissionEnabled = remember(context, permissionsRefresh) {
        context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    }
    val locationPermissionEnabled = remember(context, permissionsRefresh) {
        context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    // Translucent frosted Settings backdrop so Liquid Glass works smoothly with EVERY wallpaper (including system wallpaper!)
    Box(
        Modifier
            .fillMaxSize()
            .background(if (settingsDark) Color(0x6E0B0F18) else Color(0x78EEF2F8))
    ) {
        if (showUpdatesPage) {
            Column(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                    .verticalScroll(rememberScrollState()).padding(horizontal = 21.dp),
                verticalArrangement = Arrangement.spacedBy(19.dp)
            ) {
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    IOSCircleButton(Icons.Default.ChevronLeft, "Back to Settings") { showUpdatesPage = false }
                    Spacer(Modifier.width(13.dp))
                    Text("Updates", color = settingsPrimary, fontSize = 30.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = (-1.1).sp)
                }
                IOSSettingsGroup {
                    Row(
                        Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            Modifier.size(62.dp).clip(CircleShape)
                                .background(Brush.linearGradient(listOf(Color(0xFF16233D), Color(0xFF0A0D15)))),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(R.drawable.wippix_logo),
                                contentDescription = "Wippix logo",
                                modifier = Modifier.size(48.dp),
                                contentScale = androidx.compose.ui.layout.ContentScale.Fit
                            )
                        }
                        var secretTaps by remember { mutableIntStateOf(0) }
                        Column(
                            modifier = Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                secretTaps++
                                if (secretTaps in 4..6) {
                                    val left = 7 - secretTaps
                                    android.widget.Toast.makeText(
                                        context,
                                        "$left taps away from a forbidden 0.0.0 build…",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                } else if (secretTaps >= 7) {
                                    secretTaps = 0
                                    onOpenCursed000()
                                }
                            },
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text("Wippix for Android", color = settingsPrimary, fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold)
                            Text("Installed version $appVersion", color = settingsSecondary, fontSize = 11.sp)
                            Text("Updates are verified before Android is asked to install them.",
                                color = settingsSecondary, fontSize = 10.sp, lineHeight = 14.sp)
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("SOFTWARE UPDATE", color = settingsSecondary, fontSize = 10.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                    IOSSettingsGroup {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                            val updateFailed = updateState.message.startsWith("Update check failed:", ignoreCase = true) ||
                                updateState.message.startsWith("Couldn't", ignoreCase = true) ||
                                updateState.message.contains("couldn't be downloaded", ignoreCase = true)
                            val updateTitle = when {
                                updateState.isBusy && updateState.downloadProgress > 0 -> "Downloading Wippix $offeredVersion"
                                updateState.isBusy -> "Checking for updates"
                                updateFailed -> "Update check failed"
                                updateState.downloadedFilePath != null -> "Update ready to install"
                                updateState.updateAvailable -> "Wippix $offeredVersion is available"
                                updateState.message.startsWith("You're already on the latest", ignoreCase = true) -> "Your software is up to date"
                                else -> "Keep Wippix up to date"
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                Icon(
                                    when {
                                        updateFailed -> Icons.Default.ErrorOutline
                                        updateState.downloadedFilePath != null -> Icons.Default.CheckCircle
                                        updateState.updateAvailable -> Icons.Default.SystemUpdate
                                        else -> Icons.Default.SystemUpdateAlt
                                    },
                                    contentDescription = null,
                                    tint = when {
                                        updateFailed -> Color(0xFFFF6961)
                                        updateState.downloadedFilePath != null -> Color(0xFF34C759)
                                        else -> Color(0xFF1677F8)
                                    },
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(updateTitle, color = settingsPrimary, fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold)
                            }
                            Text(
                                if (updateState.updateAvailable) "Version $offeredVersion"
                                else "Current version $appVersion",
                                color = settingsSecondary, fontSize = 12.sp
                            )
                            if (updateState.isBusy) {
                                Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape)
                                    .background(if (settingsDark) Color(0xFF343945) else Color(0xFFD8DCE5))) {
                                    if (updateState.downloadProgress > 0) {
                                        Box(Modifier.fillMaxWidth(updateState.downloadProgress.coerceIn(0, 100) / 100f)
                                            .fillMaxHeight().clip(CircleShape)
                                            .background(Color(0xFF1677F8)))
                                    }
                                }
                            }
                            if (updateState.message != "Check GitHub for the latest Wippix version.") {
                                Text(updateState.message,
                                    color = if (updateFailed) Color(0xFFFF6961) else settingsSecondary,
                                    fontSize = 11.sp, lineHeight = 16.sp)
                            } else {
                                Text("Check the latest release, review the package integrity result, then choose when to download.",
                                    color = settingsSecondary, fontSize = 11.sp, lineHeight = 16.sp)
                            }
                            if (updateState.updateAvailable || updateState.downloadedFilePath != null) {
                                Row(verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Default.Security, contentDescription = null,
                                        tint = if (updateState.downloadedFilePath != null) Color(0xFF34C759) else settingsSecondary,
                                        modifier = Modifier.size(15.dp))
                                    Text(
                                        if (updateState.downloadedFilePath != null)
                                            "Verified package · Android will confirm installation"
                                        else
                                            "Package integrity is checked before installation",
                                        color = settingsSecondary, fontSize = 10.sp
                                    )
                                }
                            }
                            Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(14.dp))
                                .background(if (updateState.isBusy) Color(0xFF64738D) else Color(0xFF1677F8))
                                .clickable(enabled = !updateState.isBusy, onClick = action),
                                contentAlignment = Alignment.Center) {
                                Text(actionLabel, color = Color.White, fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val orderedBuilds = remember(archivedBuilds, timeMachineOldestFirst) {
                        if (timeMachineOldestFirst) archivedBuilds.reversed() else archivedBuilds
                    }
                    val latestBuild = archivedBuilds.firstOrNull()
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("TIME MACHINE · VERSION HISTORY", color = settingsSecondary, fontSize = 10.sp,
                            fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (timeMachineOldestFirst) "0.1.0 → Latest" else "Latest → 0.1.0",
                                color = settingsSecondary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (settingsDark) Color(0x24FFFFFF) else Color(0x14000000))
                                    .clickable { timeMachineOldestFirst = !timeMachineOldestFirst }
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                            if (latestBuild != null && compareWippixVersions(latestBuild.versionName, appVersion) > 0) {
                                Text(
                                    "Return to Latest",
                                    color = Color(0xFF0A84FF),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(latestBuild.apkUrl)))
                                            }
                                        }
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    IOSSettingsGroup {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 8.dp)) {
                            when {
                                archiveLoading -> Text("Scanning Wippix Time Machine releases…", color = settingsSecondary,
                                    fontSize = 12.sp, modifier = Modifier.padding(vertical = 12.dp))
                                orderedBuilds.isEmpty() -> Text(
                                    "No published Wippix builds found yet. Run the release or historical archive workflow on GitHub to populate Time Machine.",
                                    color = settingsSecondary, fontSize = 12.sp, lineHeight = 17.sp,
                                    modifier = Modifier.padding(vertical = 12.dp)
                                )
                                else -> orderedBuilds.forEachIndexed { index, build ->
                                    val cmp = compareWippixVersions(build.versionName, appVersion)
                                    val isCurrent = cmp == 0
                                    val isOlder = cmp < 0
                                    val isLatest = latestBuild?.versionName == build.versionName
                                    Row(
                                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                if (isOlder) {
                                                    downgradeDownloaded = false
                                                    pendingDowngradeBuild = build
                                                } else {
                                                    runCatching {
                                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(build.apkUrl)))
                                                    }
                                                }
                                            }.padding(vertical = 11.dp, horizontal = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(11.dp)
                                    ) {
                                        Box(
                                            Modifier.size(34.dp).clip(CircleShape)
                                                .background(
                                                    when {
                                                        isCurrent -> Color(0x3334C759)
                                                        isOlder -> Color(0x28FF9F0A)
                                                        else -> Color(0x241677F8)
                                                    }
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                when {
                                                    isCurrent -> Icons.Default.CheckCircle
                                                    isOlder -> Icons.Default.History
                                                    else -> Icons.Default.SystemUpdate
                                                },
                                                contentDescription = null,
                                                tint = when {
                                                    isCurrent -> Color(0xFF34C759)
                                                    isOlder -> Color(0xFFFF9F0A)
                                                    else -> Color(0xFF438DF2)
                                                },
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text("Wippix " + build.versionName,
                                                    color = settingsPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                                if (isCurrent) {
                                                    Text("CURRENT", color = Color(0xFF34C759), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                                } else if (isLatest) {
                                                    Text("LATEST", color = Color(0xFF0A84FF), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                            Text(
                                                when {
                                                    isCurrent -> "Currently installed on this device"
                                                    isOlder -> "Older build · tap Downgrade to install cleanly"
                                                    else -> "Newer build · installs directly over current version"
                                                },
                                                color = settingsSecondary, fontSize = 10.sp
                                            )
                                        }
                                        if (!isCurrent) {
                                            Box(
                                                Modifier
                                                    .clip(CircleShape)
                                                    .background(if (isOlder) Color(0x28FF9F0A) else Color(0x240A84FF))
                                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                                            ) {
                                                Text(
                                                    if (isOlder) "Downgrade" else "Update",
                                                    color = if (isOlder) Color(0xFFFF9F0A) else Color(0xFF0A84FF),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                    if (index != orderedBuilds.lastIndex) {
                                        Box(Modifier.fillMaxWidth().padding(start = 46.dp).height(1.dp)
                                            .background(settingsDivider))
                                    }
                                }
                            }
                        }
                    }
                    Text("Time Machine sorts every release from 0.1.0 to latest. Older builds use a guided 2-step Downgrade (download APK → uninstall current → open APK in Downloads); returning to Latest always installs directly.",
                        color = settingsSecondary, fontSize = 10.sp, lineHeight = 14.sp)
                }

                // Guided 2-Step Downgrade Dialog (solves Android's package downgrade block cleanly!)
                val downgradeTarget = pendingDowngradeBuild
                if (downgradeTarget != null) {
                    Dialog(onDismissRequest = { pendingDowngradeBuild = null }) {
                        LiquidGlassPanel(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(28.dp),
                            dockStyle = true,
                            cornerRadiusDp = 28f,
                            tintOverride = Color(0xFF121622),
                            tintAlphaOverride = 0.72f
                        ) {
                            Column(
                                Modifier.fillMaxWidth().padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("TIME MACHINE DOWNGRADE", color = Color(0xFFFF9F0A), fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                                        Text("Switch to Wippix ${downgradeTarget.versionName}", color = Color.White,
                                            fontSize = 19.sp, fontWeight = FontWeight.Bold)
                                    }
                                    IOSCircleButton(Icons.Default.Close, "Close") { pendingDowngradeBuild = null }
                                }
                                Text(
                                    "Android blocks installing an older version directly over a newer one. Follow these 2 quick steps:",
                                    color = Color(0xD8EEF2F8),
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp
                                )
                                // Step 1: Download APK to Downloads
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(46.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (downgradeDownloaded) Color(0xFF34C759) else Color(0xFF0A84FF))
                                        .clickable {
                                            downgradeDownloaded = true
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(downgradeTarget.apkUrl)))
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        if (downgradeDownloaded) "1. APK Downloaded ✓ (Tap to re-download)" else "1. Download Wippix ${downgradeTarget.versionName} APK",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                // Step 2: Uninstall current Wippix so the older APK installs cleanly
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(46.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFFFF9F0A))
                                        .clickable {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Intent.ACTION_DELETE, Uri.parse("package:${context.packageName}"))
                                                )
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "2. Uninstall Current ($appVersion) to Downgrade",
                                        color = Color(0xFF14151A),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    "After uninstalling, open your Downloads folder and tap Wippix-Launcher.apk to install v${downgradeTarget.versionName}.",
                                    color = Color(0xB8EEF2F8),
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp
                                )
                            }
                        }
                    }
                }
            }
        } else {
            var subPage by remember { mutableStateOf<String?>(null) }
            androidx.activity.compose.BackHandler(enabled = subPage != null) {
                subPage = null
            }
            var glassOpacityPref by remember {
                mutableFloatStateOf(settingsPrefs.getFloat("glass_opacity", 0.88f).coerceIn(0.35f, 1f))
            }
            var glassTintPref by remember {
                mutableStateOf(settingsPrefs.getString("glass_tint", "clear").orEmpty().ifBlank { "clear" })
            }
            var lockOnUnlock by remember {
                mutableStateOf(settingsPrefs.getBoolean("lock_screen_on_unlock", true))
            }
            var controlCentreAnywhere by remember {
                mutableStateOf(settingsPrefs.getBoolean("control_centre_anywhere", true))
            }
            val grantedPermCount = listOf(
                notificationAccessEnabled,
                accessibilityAccessEnabled,
                notificationPolicyEnabled,
                modifySettingsEnabled,
                cameraPermissionEnabled,
                locationPermissionEnabled
            ).count { it }
            val iosBlueSlider = androidx.compose.material3.SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color(0xFF007AFF),
                inactiveTrackColor = if (settingsDark) Color(0x38FFFFFF) else Color(0x24000000)
            )

            AnimatedContent(
                targetState = subPage,
                transitionSpec = {
                    if (targetState != null) {
                        (slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { it / 3 } + fadeIn(tween(180))) togetherWith
                            (androidx.compose.animation.slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 5 } + fadeOut(tween(140)))
                    } else {
                        (slideInHorizontally(tween(230, easing = FastOutSlowInEasing)) { -it / 4 } + fadeIn(tween(180))) togetherWith
                            (androidx.compose.animation.slideOutHorizontally(tween(210, easing = FastOutSlowInEasing)) { it / 3 } + fadeOut(tween(130)))
                    }
                },
                label = "ios27-settings-push"
            ) { activeSubPage ->
                when (activeSubPage) {
                    null -> {
                        val q = settingsSearch.trim()
                        fun matchRow(keywords: String): Boolean =
                            q.isBlank() || keywords.contains(q, ignoreCase = true)

                        Column(
                            Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                                .navigationBarsPadding()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            // Top Bar: < Home pill + Large iOS 27 "Settings" title
                            Column(
                                Modifier.fillMaxWidth().padding(top = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    Modifier
                                        .clip(CircleShape)
                                        .clickable(onClick = onBack)
                                        .padding(vertical = 4.dp, horizontal = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.ChevronLeft,
                                        contentDescription = "Home",
                                        tint = Color(0xFF007AFF),
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Text("Home", color = Color(0xFF007AFF), fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                }
                                Text(
                                    "Settings",
                                    color = settingsPrimary,
                                    fontSize = 34.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.8).sp
                                )
                            }

                            // Authentic iOS 27 Frosted Pill Search Capsule
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(42.dp)
                                    .clip(CircleShape)
                                    .background(if (settingsDark) Color(0x481E2536) else Color(0xB8FFFFFF))
                                    .border(0.7.dp, if (settingsDark) Color(0x30FFFFFF) else Color(0x18000000), CircleShape)
                                    .padding(horizontal = 14.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.Search, contentDescription = "Search", tint = settingsSecondary, modifier = Modifier.size(18.dp))
                                    BasicTextField(
                                        value = settingsSearch,
                                        onValueChange = { settingsSearch = it },
                                        modifier = Modifier.weight(1f),
                                        singleLine = true,
                                        textStyle = TextStyle(color = settingsPrimary, fontSize = 15.sp),
                                        cursorBrush = SolidColor(Color(0xFF007AFF)),
                                        decorationBox = { inner ->
                                            if (settingsSearch.isEmpty()) {
                                                Text("Search", color = settingsSecondary, fontSize = 15.sp)
                                            }
                                            inner()
                                        }
                                    )
                                    if (settingsSearch.isNotEmpty()) {
                                        Icon(
                                            Icons.Default.Cancel,
                                            contentDescription = "Clear",
                                            tint = settingsSecondary,
                                            modifier = Modifier.size(18.dp).clickable { settingsSearch = "" }
                                        )
                                    }
                                }
                            }

                            // Discord Account & "Wippix Desktop" Server Role Card (iOS Profile Banner Style)
                            if (matchRow("discord account profile role wippix desktop sign in setup wizard")) {
                                val discordState by DiscordAuthManager.state.collectAsState()
                                LaunchedEffect(Unit) { DiscordAuthManager.loadCachedProfile(context) }
                                LiquidGlassPanel(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(22.dp),
                                    cornerRadiusDp = 22f
                                ) {
                                    Column(
                                        Modifier.fillMaxWidth().padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Box(
                                                Modifier
                                                    .size(46.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFF5865F2)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = if (discordState.isSignedIn && discordState.username.isNotBlank()) {
                                                        (discordState.username.firstOrNull()?.uppercase() ?: "D")
                                                    } else "D",
                                                    color = Color.White,
                                                    fontSize = 19.sp,
                                                    fontWeight = FontWeight.ExtraBold
                                                )
                                            }
                                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    text = if (discordState.isSignedIn) discordState.displayName else "Sign in with Discord",
                                                    color = settingsPrimary,
                                                    fontSize = 16.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = if (discordState.isSignedIn) {
                                                        "@${discordState.username} · Wippix Desktop"
                                                    } else {
                                                        "Connect to show your Wippix Desktop role"
                                                    },
                                                    color = settingsSecondary,
                                                    fontSize = 12.sp
                                                )
                                            }
                                        }

                                        if (discordState.isSignedIn) {
                                            val roleColor = Color(discordState.roleColorArgb)
                                            Row(
                                                Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(roleColor.copy(alpha = 0.16f))
                                                    .border(1.dp, roleColor.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column {
                                                    Text(
                                                        "WIPPIX DESKTOP ROLE",
                                                        color = settingsSecondary,
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        letterSpacing = 1.sp
                                                    )
                                                    Text(
                                                        discordState.roleName,
                                                        color = settingsPrimary,
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                    Text(
                                                        "Refresh",
                                                        color = Color(0xFF0A84FF),
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        modifier = Modifier.clickable { DiscordAuthManager.refreshRole(context) }
                                                    )
                                                    Text(
                                                        "Sign Out",
                                                        color = Color(0xFFFF453A),
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        modifier = Modifier.clickable { DiscordAuthManager.signOut(context) }
                                                    )
                                                }
                                            }
                                        } else {
                                            Box(
                                                Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(Color(0xFF5865F2))
                                                    .clickable { DiscordAuthManager.startSignIn(context) }
                                                    .padding(vertical = 11.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    if (discordState.isLoading) "Connecting..." else "Sign in with Discord",
                                                    color = Color.White,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }

                                        if (discordState.statusMessage.isNotBlank()) {
                                            Text(
                                                discordState.statusMessage,
                                                color = if (discordState.isError) Color(0xFFFF6961) else Color(0xFF34C759),
                                                fontSize = 11.sp
                                            )
                                        }

                                        Box(Modifier.fillMaxWidth().height(1.dp).background(settingsDivider))

                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .clickable(onClick = onRerunSetup)
                                                .padding(vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                "Run Fullscreen Setup Wizard",
                                                color = Color(0xFF0A84FF),
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Icon(
                                                Icons.Default.ChevronRight,
                                                contentDescription = null,
                                                tint = settingsSecondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // Apple ID-Style Wippix OS Profile Card
                            if (matchRow("wippix account profile update time machine version $appVersion")) {
                                IOSSettingsGroup {
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .clickable { showUpdatesPage = true }
                                            .padding(horizontal = 15.dp, vertical = 13.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        Box(
                                            Modifier
                                                .size(58.dp)
                                                .clip(CircleShape)
                                                .background(Brush.linearGradient(listOf(Color(0xFF1D4ED8), Color(0xFF0F172A))))
                                                .border(1.dp, Color(0x48FFFFFF), CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Image(
                                                painter = painterResource(R.drawable.wippix_logo),
                                                contentDescription = "Wippix OS",
                                                modifier = Modifier.size(42.dp),
                                                contentScale = androidx.compose.ui.layout.ContentScale.Fit
                                            )
                                        }
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text("Wippix OS", color = settingsPrimary, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                if (updateState.updateAvailable) "Software Update Ready · v${updateState.availableVersionName}"
                                                else "Wippix $appVersion · Updates & Time Machine",
                                                color = settingsSecondary,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (updateState.updateAvailable) {
                                            Box(
                                                Modifier
                                                    .size(22.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFFFF3B30)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text("1", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = settingsSecondary.copy(alpha = 0.65f), modifier = Modifier.size(18.dp))
                                    }
                                }
                            }

                            // GROUP 1: Personalization & Liquid Glass
                            val g1Display = matchRow("display appearance light dark theme liquid glass transparency refraction clear frosted")
                            val g1Wallpaper = matchRow("wallpaper background pearl photo lock home")
                            val g1Home = matchRow("home screen dock widgets grid size layout apps")
                            val g1Icons = matchRow("icons badges dark clear tinted custom figma ios 26 27")
                            if (g1Display || g1Wallpaper || g1Home || g1Icons) {
                                IOSSettingsGroup {
                                    if (g1Display) {
                                        IOS27NavRow(
                                            icon = Icons.Default.Brightness6,
                                            iconBg = Color(0xFF007AFF),
                                            title = "Display & Liquid Glass",
                                            value = settingsTheme,
                                            showDivider = g1Wallpaper || g1Home || g1Icons
                                        ) { subPage = "display" }
                                    }
                                    if (g1Wallpaper) {
                                        IOS27NavRow(
                                            icon = Icons.Default.Wallpaper,
                                            iconBg = Color(0xFF32ADE6),
                                            title = "Wallpaper",
                                            value = if (LocalWippixWallpaper.current != null) "Custom" else "System",
                                            showDivider = g1Home || g1Icons
                                        ) { subPage = "wallpaper" }
                                    }
                                    if (g1Home) {
                                        IOS27NavRow(
                                            icon = Icons.Default.Apps,
                                            iconBg = Color(0xFF5856D6),
                                            title = "Home Screen & Dock",
                                            value = "${dockPackages.size} Dock",
                                            showDivider = g1Icons
                                        ) { subPage = "home" }
                                    }
                                    if (g1Icons) {
                                        IOS27NavRow(
                                            icon = Icons.Default.Palette,
                                            iconBg = Color(0xFFAF52DE),
                                            title = "Icons & Badges",
                                            value = iconAppearance.substringBefore(" ·"),
                                            showDivider = false,
                                            onClick = onOpenCustomizeIcons
                                        )
                                    }
                                }
                            }

                            // GROUP 2: System Surfaces & Overlays
                            val g2Island = matchRow("dynamic island notch cutout camera pill live activities")
                            val g2CC = matchRow("control centre center quick settings swipe apps anywhere")
                            val g2Lock = matchRow("lock screen clock notifications unlock switcher cards")
                            val g2Status = matchRow("status bar battery wifi time carrier ios")
                            if (g2Island || g2CC || g2Lock || g2Status) {
                                IOSSettingsGroup {
                                    if (g2Island) {
                                        IOS27NavRow(
                                            icon = Icons.Default.CenterFocusStrong,
                                            iconBg = Color(0xFF1C1C1E),
                                            title = "Dynamic Island",
                                            value = if (dynamicIslandEnabled) "On" else "Off",
                                            showDivider = g2CC || g2Lock || g2Status,
                                            onClick = onOpenDynamicIsland
                                        )
                                    }
                                    if (g2CC) {
                                        IOS27NavRow(
                                            icon = Icons.Default.Tune,
                                            iconBg = Color(0xFF0A84FF),
                                            title = "Control Centre",
                                            value = if (controlCentreFeatureEnabled && controlCentreAnywhere) "Everywhere" else if (controlCentreFeatureEnabled) "Home" else "Off",
                                            showDivider = g2Lock || g2Status
                                        ) { subPage = "control_centre" }
                                    }
                                    if (g2Lock) {
                                        IOS27NavRow(
                                            icon = Icons.Default.Lock,
                                            iconBg = Color(0xFFFF2D55),
                                            title = "Lock Screen",
                                            value = if (lockOnUnlock) "On Unlock" else "Swipe Down",
                                            showDivider = g2Status
                                        ) { subPage = "lock_screen" }
                                    }
                                    if (g2Status) {
                                        IOS27NavRow(
                                            icon = Icons.Default.SignalCellularAlt,
                                            iconBg = Color(0xFF34C759),
                                            title = "Status Bar",
                                            value = if (iosStatusBarEnabled) "iOS 27" else "Android",
                                            showDivider = false
                                        ) { subPage = "status_bar" }
                                    }
                                }
                            }

                            // GROUP 3: Performance & Privacy
                            val g3Perf = matchRow("battery performance lite boost fps lag smooth motion animations speed")
                            val g3Perm = matchRow("privacy permissions notification accessibility camera location focus brightness")
                            if (g3Perf || g3Perm) {
                                IOSSettingsGroup {
                                    if (g3Perf) {
                                        IOS27NavRow(
                                            icon = Icons.Default.Bolt,
                                            iconBg = Color(0xFF34C759),
                                            title = "Battery & Performance",
                                            value = if (liteMode) "Lite Boost" else "120Hz Glass",
                                            showDivider = g3Perm
                                        ) { subPage = "performance" }
                                    }
                                    if (g3Perm) {
                                        IOS27NavRow(
                                            icon = Icons.Default.VerifiedUser,
                                            iconBg = Color(0xFF007AFF),
                                            title = "Privacy & Permissions",
                                            value = "$grantedPermCount/6 Active",
                                            showDivider = false
                                        ) { subPage = "permissions" }
                                    }
                                }
                            }

                            // GROUP 4: General, Updates & Backup
                            val g4Update = matchRow("software update time machine downgrade versions history")
                            val g4Backup = matchRow("backup restore export save layout setup")
                            val g4General = matchRow("general default launcher home installed apps diagnostics logs bug about version")
                            if (g4Update || g4Backup || g4General) {
                                IOSSettingsGroup {
                                    if (g4Update) {
                                        IOS27NavRow(
                                            icon = Icons.Default.SystemUpdate,
                                            iconBg = Color(0xFF8E8E93),
                                            title = "Software Update",
                                            value = "v$appVersion",
                                            badgeCount = if (updateState.updateAvailable) 1 else 0,
                                            showDivider = g4Backup || g4General
                                        ) { showUpdatesPage = true }
                                    }
                                    if (g4Backup) {
                                        IOS27NavRow(
                                            icon = Icons.Default.Backup,
                                            iconBg = Color(0xFF5856D6),
                                            title = "Backup & Restore",
                                            value = backupStatus,
                                            showDivider = g4General
                                        ) { subPage = "backup" }
                                    }
                                    if (g4General) {
                                        IOS27NavRow(
                                            icon = Icons.Default.Settings,
                                            iconBg = Color(0xFF636366),
                                            title = "General & About",
                                            value = "",
                                            showDivider = false
                                        ) { subPage = "general" }
                                    }
                                }
                            }

                            Spacer(Modifier.height(20.dp))
                        }
                    }

                    "display" -> {
                        Column(
                            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                                .verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            IOS27SubHeader("Display & Glass") { subPage = null }
                            // Authentic Apple Visual Light / Dark / Automatic Phone Appearance Picker
                            Text("APPEARANCE", color = settingsSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp)
                            IOSSettingsGroup {
                                Row(
                                    Modifier.fillMaxWidth().padding(16.dp),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    listOf(
                                        Triple("Light", Color(0xFFF2F5FA), Color(0xFF1A1D24)),
                                        Triple("Dark", Color(0xFF121620), Color.White),
                                        Triple("System", Color(0xFF3B4861), Color.White)
                                    ).forEach { (mode, phoneBg, fg) ->
                                        val selected = settingsTheme == mode
                                        Column(
                                            Modifier
                                                .clip(RoundedCornerShape(14.dp))
                                                .clickable { onSettingsThemeChanged(mode) }
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                Modifier
                                                    .width(62.dp)
                                                    .height(108.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(phoneBg)
                                                    .border(
                                                        width = if (selected) 2.2.dp else 1.dp,
                                                        color = if (selected) Color(0xFF007AFF) else settingsDivider,
                                                        shape = RoundedCornerShape(14.dp)
                                                    )
                                                    .padding(7.dp)
                                            ) {
                                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                                    Box(Modifier.align(Alignment.CenterHorizontally).width(20.dp).height(5.dp).clip(CircleShape).background(Color.Black))
                                                    Spacer(Modifier.height(4.dp))
                                                    Box(Modifier.fillMaxWidth().height(16.dp).clip(RoundedCornerShape(5.dp)).background(fg.copy(alpha = 0.18f)))
                                                    Box(Modifier.fillMaxWidth().height(16.dp).clip(RoundedCornerShape(5.dp)).background(fg.copy(alpha = 0.14f)))
                                                    Spacer(Modifier.weight(1f))
                                                    Box(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(fg.copy(alpha = 0.22f)))
                                                }
                                            }
                                            Text(mode, color = settingsPrimary, fontSize = 13.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                                            Icon(
                                                if (selected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                                contentDescription = null,
                                                tint = if (selected) Color(0xFF007AFF) else settingsSecondary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // Authentic iOS 27 Liquid Glass Transparency & Material Slider!
                            Text("LIQUID GLASS MATERIAL", color = settingsSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp)
                            IOSSettingsGroup {
                                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        DesktopLiquidGlassSample(LocalWippixWallpaper.current)
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text("iOS 27 Liquid Glass", color = settingsPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                            Text("Tune glass from Ultraclear refraction to high-contrast Tinted Frost.", color = settingsSecondary, fontSize = 12.sp, lineHeight = 16.sp)
                                        }
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf("clear" to "Ultraclear", "warm" to "Pearl", "cool" to "Cool", "frosted" to "Tinted Frost").forEach { (id, label) ->
                                            val sel = glassTintPref == id
                                            Box(
                                                Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(if (sel) Color(0xFF007AFF) else settingsTile)
                                                    .clickable {
                                                        glassTintPref = id
                                                        glassOpacityPref = when (id) {
                                                            "clear" -> 0.52f
                                                            "frosted" -> 0.98f
                                                            else -> 0.82f
                                                        }
                                                        settingsPrefs.edit()
                                                            .putString("glass_tint", id)
                                                            .putFloat("glass_opacity", glassOpacityPref)
                                                            .apply()
                                                    }
                                                    .padding(vertical = 8.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(label, color = if (sel) Color.White else settingsPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                            }
                                        }
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Ultraclear", color = settingsSecondary, fontSize = 11.sp)
                                        Text("${(glassOpacityPref * 100).toInt()}%", color = settingsPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        Text("Tinted", color = settingsSecondary, fontSize = 11.sp)
                                    }
                                    IOS27LiquidSlider(
                                        value = glassOpacityPref,
                                        onValueChange = {
                                            glassOpacityPref = it
                                            settingsPrefs.edit().putFloat("glass_opacity", it).apply()
                                        },
                                        valueRange = 0.35f..1f,
                                        accentColor = Color(0xFF0A84FF)
                                    )
                                }
                            }
                            Spacer(Modifier.height(20.dp))
                        }
                    }

                    "wallpaper" -> {
                        val currentWp = LocalWippixWallpaper.current
                        Column(
                            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                                .verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            IOS27SubHeader("Wallpaper") { subPage = null }
                            // Authentic iOS Side-by-Side Lock Screen & Home Screen Preview Cards
                            IOSSettingsGroup {
                                Column(
                                    Modifier.fillMaxWidth().padding(18.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally)
                                    ) {
                                        listOf("Lock Screen" to true, "Home Screen" to false).forEach { (caption, isLock) ->
                                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Box(
                                                    Modifier
                                                        .width(108.dp)
                                                        .height(196.dp)
                                                        .clip(RoundedCornerShape(22.dp))
                                                        .background(Brush.verticalGradient(listOf(Color(0xFF1D3156), Color(0xFF0D1322))))
                                                        .border(1.dp, Color(0x48FFFFFF), RoundedCornerShape(22.dp))
                                                ) {
                                                    if (currentWp != null) {
                                                        Image(
                                                            bitmap = currentWp,
                                                            contentDescription = null,
                                                            modifier = Modifier.fillMaxSize(),
                                                            contentScale = androidx.compose.ui.layout.ContentScale.Crop
                                                        )
                                                    }
                                                    if (isLock) {
                                                        Column(
                                                            Modifier.fillMaxSize().padding(top = 24.dp),
                                                            horizontalAlignment = Alignment.CenterHorizontally
                                                        ) {
                                                            Text("9:41", color = Color(0xD8FFFFFF), fontSize = 26.sp, fontWeight = FontWeight.Bold)
                                                        }
                                                    } else {
                                                        Column(
                                                            Modifier.fillMaxSize().padding(12.dp),
                                                            verticalArrangement = Arrangement.SpaceBetween
                                                        ) {
                                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                                Box(Modifier.weight(1f).height(32.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x55FFFFFF)))
                                                                Box(Modifier.weight(1f).height(32.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x55FFFFFF)))
                                                            }
                                                            Box(Modifier.fillMaxWidth().height(20.dp).clip(CircleShape).background(Color(0x48FFFFFF)))
                                                        }
                                                    }
                                                }
                                                Text(caption, color = settingsSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                            }
                                        }
                                    }
                                    Box(
                                        Modifier
                                            .clip(CircleShape)
                                            .background(Color(0xFF007AFF))
                                            .clickable(onClick = onPickWallpaper)
                                            .padding(horizontal = 20.dp, vertical = 10.dp)
                                    ) {
                                        Text("+ Add New Wallpaper", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                            IOSSettingsGroup {
                                IOS27NavRow(Icons.Default.AutoAwesome, Color(0xFFC8A98E), "Wippix Pearl Wallpaper", "Built-in", showDivider = true, onClick = onChooseBuiltinWallpaper)
                                IOS27NavRow(Icons.Default.Lock, Color(0xFF5856D6), "Choose Lock Screen Photo", "Separate", showDivider = true, onClick = onPickLockWallpaper)
                                IOS27NavRow(Icons.Default.RestartAlt, Color(0xFF8E8E93), "Use Android System Wallpaper", "Reset", showDivider = false, onClick = onResetWallpaper)
                            }
                            Spacer(Modifier.height(20.dp))
                        }
                    }

                    "home" -> {
                        Column(
                            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                                .verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            IOS27SubHeader("Home Screen & Dock") { subPage = null }
                            IOS27HeroCard(Icons.Default.Apps, Color(0xFF5856D6), "Home Screen & Dock", "Customize your Liquid Glass Dock apps, default widget dimensions, and icon layout.")
                            IOSSettingsGroup {
                                IOS27NavRow(Icons.Default.ViewCarousel, Color(0xFF007AFF), "Dock & Apps Studio", "${dockPackages.size} of 4", showDivider = true, onClick = onOpenDockSettings)
                                IOS27NavRow(Icons.Default.Palette, Color(0xFFAF52DE), "Customize Icons & Tint", iconAppearance.substringBefore(" ·"), showDivider = false, onClick = onOpenCustomizeIcons)
                            }
                            Text("WIDGET SIZE", color = settingsSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp)
                            IOSSettingsGroup {
                                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Default Widget Height", color = settingsPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                        Text("${homeWidgetHeightDp.toInt()} dp", color = settingsSecondary, fontSize = 13.sp)
                                    }
                                    IOS27LiquidSlider(value = homeWidgetHeightDp.coerceIn(100f, 230f), onValueChange = onWidgetHeightChanged, valueRange = 100f..230f, accentColor = Color(0xFF0A84FF))
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf("Small" to 110f, "Medium" to 160f, "Large" to 220f).forEach { (label, h) ->
                                            val sel = kotlin.math.abs(homeWidgetHeightDp - h) < 12f
                                            Box(
                                                Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                                                    .background(if (sel) Color(0xFF007AFF) else settingsTile)
                                                    .clickable { onWidgetHeightChanged(h) }
                                                    .padding(vertical = 8.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(label, color = if (sel) Color.White else settingsPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(20.dp))
                        }
                    }

                    "control_centre" -> {
                        Column(
                            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                                .verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            IOS27SubHeader("Control Centre") { subPage = null }
                            IOS27HeroCard(Icons.Default.Tune, Color(0xFF0A84FF), "Control Centre", "Swipe down from the top-right corner for instant Liquid Glass connectivity, audio, brightness, and focus controls.")
                            IOSSettingsGroup {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("Access on Home Screen", color = settingsPrimary, fontSize = 15.sp, modifier = Modifier.weight(1f))
                                    IOSSettingsSwitch(checked = controlCentreFeatureEnabled, onCheckedChange = { enabled ->
                                        controlCentreFeatureEnabled = enabled
                                        settingsPrefs.edit().putBoolean("control_centre_enabled", enabled).apply()
                                        context.sendBroadcast(Intent(WippixIslandOverlayService.ACTION_SETTINGS_UPDATED).setPackage(context.packageName))
                                    })
                                }
                                Box(Modifier.fillMaxWidth().padding(start = 16.dp).height(0.6.dp).background(settingsDivider))
                                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("Access Within Apps", color = settingsPrimary, fontSize = 15.sp, modifier = Modifier.weight(1f))
                                    IOSSettingsSwitch(checked = controlCentreAnywhere, onCheckedChange = { enabled ->
                                        controlCentreAnywhere = enabled
                                        settingsPrefs.edit().putBoolean("control_centre_anywhere", enabled).apply()
                                        context.sendBroadcast(Intent(WippixIslandOverlayService.ACTION_SETTINGS_UPDATED).setPackage(context.packageName))
                                    })
                                }
                            }
                            if (!accessibilityAccessEnabled) {
                                IOSSettingsGroup {
                                    IOS27NavRow(Icons.Default.Layers, Color(0xFFFF9F0A), "Enable Accessibility Overlay", "Required for in-app swipe") {
                                        runCatching { runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
                                    }
                                }
                            }
                            Spacer(Modifier.height(20.dp))
                        }
                    }

                    "lock_screen" -> {
                        Column(
                            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                                .verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            IOS27SubHeader("Lock Screen") { subPage = null }
                            IOS27HeroCard(Icons.Default.Lock, Color(0xFFFF2D55), "Lock Screen", "Touch and hold anywhere on the Wippix Lock Screen to enter Apple's card switcher carousel.")
                            IOSSettingsGroup {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("Enable Lock Screen", color = settingsPrimary, fontSize = 15.sp, modifier = Modifier.weight(1f))
                                    IOSSettingsSwitch(checked = lockScreenFeatureEnabled, onCheckedChange = { enabled ->
                                        lockScreenFeatureEnabled = enabled
                                        settingsPrefs.edit().putBoolean("lock_screen_feature_enabled", enabled).apply()
                                    })
                                }
                                Box(Modifier.fillMaxWidth().padding(start = 16.dp).height(0.6.dp).background(settingsDivider))
                                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("Show Lock Screen on Unlock", color = settingsPrimary, fontSize = 15.sp, modifier = Modifier.weight(1f))
                                    IOSSettingsSwitch(checked = lockOnUnlock, onCheckedChange = { enabled ->
                                        lockOnUnlock = enabled
                                        settingsPrefs.edit().putBoolean("lock_screen_on_unlock", enabled).apply()
                                    })
                                }
                            }
                            IOSSettingsGroup {
                                IOS27NavRow(Icons.Default.Edit, Color(0xFF007AFF), "Customize Clock & Widgets", "", showDivider = true) {
                                    if (lockScreenFeatureEnabled) onOpenLockScreenSettings()
                                }
                                IOS27NavRow(Icons.Default.Wallpaper, Color(0xFF32ADE6), "Choose Lock Screen Wallpaper", "", showDivider = true, onClick = onPickLockWallpaper)
                                IOS27NavRow(Icons.Default.Refresh, Color(0xFF8E8E93), "Match Home Screen Wallpaper", "", showDivider = true, onClick = onResetLockWallpaper)
                                IOS27NavRow(Icons.Default.PhonelinkLock, Color(0xFF34C759), "Set as Android Lock Wallpaper", "", showDivider = false, onClick = onApplyLockScreenWallpaper)
                            }
                            Spacer(Modifier.height(20.dp))
                        }
                    }

                    "status_bar" -> {
                        Column(
                            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                                .verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            IOS27SubHeader("Status Bar") { subPage = null }
                            IOS27HeroCard(Icons.Default.SignalCellularAlt, Color(0xFF34C759), "iOS 27 Status Bar", "Replaces Android's status bar on your Home Screen with clean iOS typography, signal bars, Wi-Fi, and battery.")
                            IOSSettingsGroup {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("iOS-Style Home Status Bar", color = settingsPrimary, fontSize = 15.sp, modifier = Modifier.weight(1f))
                                    IOSSettingsSwitch(checked = iosStatusBarEnabled, onCheckedChange = onIosStatusBarEnabledChanged)
                                }
                            }
                        }
                    }

                    "performance" -> {
                        Column(
                            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                                .verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            IOS27SubHeader("Performance") { subPage = null }
                            IOS27HeroCard(Icons.Default.Bolt, Color(0xFF34C759), "120Hz Glass Engine", "Hardware-accelerated Liquid Glass with zero background recompositions. Enable Lite Boost for maximum battery life.")
                            IOSSettingsGroup {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text("Lite Performance Boost", color = settingsPrimary, fontSize = 15.sp)
                                        Text("Disables per-pixel AGSL shaders for ultra-low GPU use", color = settingsSecondary, fontSize = 11.sp)
                                    }
                                    IOSSettingsSwitch(checked = liteMode, onCheckedChange = onLiteModeChanged)
                                }
                                Box(Modifier.fillMaxWidth().padding(start = 16.dp).height(0.6.dp).background(settingsDivider))
                                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("Reduce Motion", color = settingsPrimary, fontSize = 15.sp, modifier = Modifier.weight(1f))
                                    IOSSettingsSwitch(checked = reduceMotion, onCheckedChange = {
                                        reduceMotion = it
                                        settingsPrefs.edit().putBoolean("reduce_motion", it).apply()
                                        onMotionSettingsChanged(reduceMotion, animationSpeed)
                                    })
                                }
                                Box(Modifier.fillMaxWidth().padding(start = 16.dp).height(0.6.dp).background(settingsDivider))
                                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Animation Duration", color = settingsPrimary, fontSize = 14.sp)
                                        Text("${(animationSpeed * 100).toInt()}%", color = settingsSecondary, fontSize = 13.sp)
                                    }
                                    IOS27LiquidSlider(
                                        value = animationSpeed,
                                        onValueChange = {
                                            animationSpeed = it
                                            settingsPrefs.edit().putFloat("animation_speed", it).apply()
                                            onMotionSettingsChanged(reduceMotion, animationSpeed)
                                        },
                                        valueRange = 0.5f..1.5f,
                                        accentColor = Color(0xFF0A84FF)
                                    )
                                }
                                Box(Modifier.fillMaxWidth().padding(start = 16.dp).height(0.6.dp).background(settingsDivider))
                                var parallaxEnabledPref by remember { mutableStateOf(settingsPrefs.getBoolean("parallax_motion_enabled", true)) }
                                var parallaxStrengthPref by remember { mutableFloatStateOf(settingsPrefs.getFloat("parallax_strength", 1.0f).coerceIn(0.2f, 2.0f)) }
                                var standbyChargingPref by remember { mutableStateOf(settingsPrefs.getBoolean("lock_standby_charging_enabled", true)) }
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                                        Text("Home Perspective Motion", color = settingsPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                        Text("iPhone-style wallpaper & icon parallax when tilting", color = settingsSecondary, fontSize = 12.sp)
                                    }
                                    IOSSettingsSwitch(checked = parallaxEnabledPref, onCheckedChange = {
                                        parallaxEnabledPref = it
                                        settingsPrefs.edit().putBoolean("parallax_motion_enabled", it).apply()
                                    })
                                }
                                if (parallaxEnabledPref) {
                                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("Perspective Depth", color = settingsPrimary, fontSize = 14.sp)
                                            Text("${(parallaxStrengthPref * 100).toInt()}%", color = settingsSecondary, fontSize = 13.sp)
                                        }
                                        IOS27LiquidSlider(
                                            value = parallaxStrengthPref,
                                            onValueChange = {
                                                parallaxStrengthPref = it
                                                settingsPrefs.edit().putFloat("parallax_strength", it).apply()
                                            },
                                            valueRange = 0.2f..2.0f,
                                            accentColor = Color(0xFF34C759)
                                        )
                                    }
                                }
                                Box(Modifier.fillMaxWidth().padding(start = 16.dp).height(0.6.dp).background(settingsDivider))
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                                        Text("StandBy OLED Charging Screen", color = settingsPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                        Text("Pure black CometOS / iOS charging screen on Lock Screen", color = settingsSecondary, fontSize = 12.sp)
                                    }
                                    IOSSettingsSwitch(checked = standbyChargingPref, onCheckedChange = {
                                        standbyChargingPref = it
                                        settingsPrefs.edit().putBoolean("lock_standby_charging_enabled", it).apply()
                                    })
                                }
                            }
                            // Wippix Crash Guard Diagnostics Card
                            var crashLogText by remember { mutableStateOf(WippixCrashGuard.getLastCrash(context)) }
                            val crashLogTime = remember(crashLogText) { WippixCrashGuard.getLastCrashTime(context) }
                            IOSSettingsGroup {
                                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("CRASH GUARD DIAGNOSTICS", color = settingsSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                                        Box(
                                            Modifier.clip(CircleShape)
                                                .background(if (crashLogText.isBlank()) Color(0x2834C759) else Color(0x28FF9F0A))
                                                .padding(horizontal = 10.dp, vertical = 3.dp)
                                        ) {
                                            Text(
                                                if (crashLogText.isBlank()) "Healthy · 0 crashes" else "Log saved",
                                                color = if (crashLogText.isBlank()) Color(0xFF34C759) else Color(0xFFFF9F0A),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                    if (crashLogText.isBlank()) {
                                        Text("Wippix Crash Guard is active. If an unexpected error ever happens, the full trace appears here.", color = settingsSecondary, fontSize = 12.sp)
                                    } else {
                                        Text("Last captured: $crashLogTime", color = settingsPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        Text(crashLogText.take(650), color = settingsSecondary, fontSize = 10.sp, lineHeight = 14.sp, maxLines = 12, overflow = TextOverflow.Ellipsis)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Box(
                                                Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0x24FF3B30))
                                                    .clickable { WippixCrashGuard.clearLastCrash(context); crashLogText = "" }
                                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                                            ) {
                                                Text("Clear Log", color = Color(0xFFFF453A), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "permissions" -> {
                        Column(
                            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                                .verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            IOS27SubHeader("Permissions") { subPage = null }
                            IOS27HeroCard(Icons.Default.VerifiedUser, Color(0xFF007AFF), "Privacy & Permissions", "All notification, media, and weather data stays strictly on your device.")
                            IOSSettingsGroup {
                                IOSPermissionRow(Icons.Default.NotificationsActive, Color(0xFFFF3B30), "Notifications & Badges", "Live unread badges, Lock Screen & Island", notificationAccessEnabled) {
                                    runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                }
                                Box(Modifier.fillMaxWidth().padding(start = 56.dp).height(0.6.dp).background(settingsDivider))
                                IOSPermissionRow(Icons.Default.Layers, Color(0xFF1C1C1E), "Accessibility Overlay", "Dynamic Island & Control Centre in apps", accessibilityAccessEnabled) {
                                    runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                }
                                Box(Modifier.fillMaxWidth().padding(start = 56.dp).height(0.6.dp).background(settingsDivider))
                                IOSPermissionRow(Icons.Default.Bedtime, Color(0xFF5856D6), "Focus & Do Not Disturb", "Toggle Focus modes from Control Centre", notificationPolicyEnabled) {
                                    runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                }
                                Box(Modifier.fillMaxWidth().padding(start = 56.dp).height(0.6.dp).background(settingsDivider))
                                IOSPermissionRow(Icons.Default.Brightness6, Color(0xFFFF9F0A), "System Brightness", "Adjust screen brightness slider", modifySettingsEnabled) {
                                    runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                }
                                Box(Modifier.fillMaxWidth().padding(start = 56.dp).height(0.6.dp).background(settingsDivider))
                                IOSPermissionRow(Icons.Default.FlashlightOn, Color(0xFFFFCC00), "Camera & Flashlight", "Quick flashlight toggle", cameraPermissionEnabled) {
                                    if (cameraPermissionEnabled) runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                    else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                                Box(Modifier.fillMaxWidth().padding(start = 56.dp).height(0.6.dp).background(settingsDivider))
                                IOSPermissionRow(Icons.Default.LocationOn, Color(0xFF34C759), "Local Weather", "Live city temperature in widgets", locationPermissionEnabled) {
                                    if (locationPermissionEnabled) runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                    else locationPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
                                }
                            }
                            Spacer(Modifier.height(20.dp))
                        }
                    }

                    "backup" -> {
                        Column(
                            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                                .verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            IOS27SubHeader("Backup & Restore") { subPage = null }
                            IOS27HeroCard(Icons.Default.Backup, Color(0xFF5856D6), "Wippix Setup Backup", "Save your Home layout, Dock, icon theme, and Dynamic Island calibration locally before testing older builds in Time Machine.")
                            IOSSettingsGroup {
                                IOS27NavRow(Icons.Default.CloudUpload, Color(0xFF007AFF), "Back Up Current Setup", backupStatus.takeIf { it.contains("saved") }.orEmpty(), showDivider = true) {
                                    exportWippixBackup()
                                }
                                IOS27NavRow(Icons.Default.SettingsBackupRestore, Color(0xFF34C759), "Restore Saved Setup", backupStatus.takeIf { it.contains("Restored") }.orEmpty(), showDivider = false) {
                                    restoreWippixBackup()
                                }
                            }
                        }
                    }

                    else -> {
                        Column(
                            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                                .verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            IOS27SubHeader("General") { subPage = null }
                            IOSSettingsGroup {
                                IOS27NavRow(Icons.Default.Home, Color(0xFF007AFF), "Default Home App", "Android", showDivider = true) {
                                    runCatching { context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
                                }
                                IOS27NavRow(Icons.Default.Apps, Color(0xFF5856D6), "Manage Installed Apps", "${apps.size}", showDivider = true) {
                                    runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS)) }
                                }
                                IOS27NavRow(Icons.Default.SystemUpdate, Color(0xFF34C759), "Software Update & Time Machine", "v$appVersion", showDivider = false) {
                                    showUpdatesPage = true
                                }
                            }
                            IOSSettingsGroup {
                                IOS27NavRow(Icons.Default.Info, Color(0xFF30A46C), "Diagnostics & Logs", if (showDiagnostics) "Hide" else "View", showDivider = true) {
                                    showDiagnostics = !showDiagnostics
                                }
                                if (showDiagnostics) {
                                    Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("Wippix OS v$appVersion", color = settingsPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        Text("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${apps.size} apps", color = settingsSecondary, fontSize = 11.sp)
                                        Text("Active notification groups: ${notificationGroups.size}", color = settingsSecondary, fontSize = 11.sp)
                                    }
                                    Box(Modifier.fillMaxWidth().padding(start = 59.dp).height(0.6.dp).background(settingsDivider))
                                }
                                IOS27NavRow(Icons.Default.BugReport, Color(0xFFFF9F0A), "Report an Issue", "GitHub", showDivider = false) {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Dnl24x/Wippix-Launcher/issues/new")))
                                    }
                                }
                            }
                            IOSSettingsGroup {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Developer", color = settingsPrimary, fontSize = 15.sp)
                                    Text("Dnl24x", color = settingsSecondary, fontSize = 15.sp)
                                }
                                Box(Modifier.fillMaxWidth().padding(start = 16.dp).height(0.6.dp).background(settingsDivider))
                                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Version", color = settingsPrimary, fontSize = 15.sp)
                                    Text(appVersion, color = settingsSecondary, fontSize = 15.sp)
                                }
                            }
                            Spacer(Modifier.height(20.dp))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NotificationCentreScreen(
    notificationJson: String,
    lockWallpaper: ImageBitmap? = null,
    onBack: () -> Unit,
    onCustomizeLockScreen: () -> Unit = {},
    onPickLockWallpaper: () -> Unit = {},
    onOpenApp: (String) -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lockPrefs = remember(context) { context.getSharedPreferences("wippix_settings", Context.MODE_PRIVATE) }
    var switcherMode by remember { mutableStateOf(false) }
    var activePreset by remember { mutableIntStateOf(lockPrefs.getInt("lock_active_preset", 0).coerceIn(0, 3)) }
    var focusLinked by remember { mutableStateOf(lockPrefs.getBoolean("lock_focus_linked", false)) }
    val presetConfigs = remember {
        listOf(
            // (Title, ClockColor, FontWeight, FontSizeSp, ScrimTint)
            arrayOf("Liquid Glass", Color(0xD8FFFFFF), FontWeight.Bold, 90f, Color(0x18000000)),
            arrayOf("Editorial Light", Color(0xF0EEF4FF), FontWeight.Light, 96f, Color(0x220A1224)),
            arrayOf("Champagne Gold", Color(0xEAFFE3A3), FontWeight.Bold, 90f, Color(0x24261806)),
            arrayOf("Sapphire Frost", Color(0xEA8CD0FF), FontWeight.ExtraBold, 88f, Color(0x2406182E))
        )
    }
    val currentCfg = presetConfigs[activePreset.coerceIn(0, presetConfigs.lastIndex)]
    val activeClockColor = currentCfg[1] as Color
    val activeClockWeight = currentCfg[2] as FontWeight
    val activeClockSize = (currentCfg[3] as Float).sp
    val activeScrimTint = currentCfg[4] as Color
    val cameraManager = remember(context) { context.getSystemService(Context.CAMERA_SERVICE) as CameraManager }
    val batteryManager = remember(context) { context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager }
    var torchOn by remember { mutableStateOf(false) }
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = Date()
            val msIntoMinute = System.currentTimeMillis() % 60_000L
            delay((60_000L - msIntoMinute + 80L).coerceIn(250L, 60_080L))
        }
    }
    val dateLine = remember(now) { SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(now) }
    val is24h = remember(context) { android.text.format.DateFormat.is24HourFormat(context) }
    val timeLine = remember(now, is24h) {
        SimpleDateFormat(if (is24h) "HH:mm" else "h:mm", Locale.getDefault()).format(now)
    }
    val batteryPct = remember(now) {
        runCatching { batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100) }.getOrDefault(80)
    }
    var isChargingNow by remember {
        mutableStateOf(
            runCatching {
                val st = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                val status = st?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
                status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            }.getOrDefault(false)
        )
    }
    val standbyEnabled = remember(now) { lockPrefs.getBoolean("lock_standby_charging_enabled", true) }
    var standbyDismissed by remember { mutableStateOf(false) }
    var savedClockStretch by remember { mutableFloatStateOf(lockPrefs.getFloat("lock_clock_height", 1.0f).coerceIn(1.0f, 2.6f)) }
    var savedClockWeight by remember { mutableFloatStateOf(lockPrefs.getFloat("lock_clock_weight", 0.42f).coerceIn(0f, 1f)) }
    var savedClockOpacity by remember { mutableFloatStateOf(lockPrefs.getFloat("lock_clock_opacity", 0.96f).coerceIn(0.18f, 1.0f)) }
    var savedClockGlass by remember { mutableStateOf(lockPrefs.getBoolean("lock_clock_glass", false)) }
    var savedClockCompact by remember { mutableStateOf(lockPrefs.getBoolean("lock_clock_compact", false)) }
    var savedClockStyle by remember { mutableStateOf(lockPrefs.getString("lock_clock_style", "Classic").orEmpty().ifBlank { "Classic" }) }
    var savedClockColorArgb by remember { mutableIntStateOf(lockPrefs.getInt("lock_clock_color_argb", android.graphics.Color.WHITE)) }
    DisposableEffect(lockPrefs) {
        val l = android.content.SharedPreferences.OnSharedPreferenceChangeListener { sp, key ->
            when (key) {
                "lock_clock_height" -> savedClockStretch = sp.getFloat(key, 1.0f).coerceIn(1.0f, 2.6f)
                "lock_clock_weight" -> savedClockWeight = sp.getFloat(key, 0.42f).coerceIn(0f, 1f)
                "lock_clock_opacity" -> savedClockOpacity = sp.getFloat(key, 0.96f).coerceIn(0.18f, 1.0f)
                "lock_clock_glass" -> savedClockGlass = sp.getBoolean(key, false)
                "lock_clock_compact" -> savedClockCompact = sp.getBoolean(key, false)
                "lock_clock_style" -> savedClockStyle = sp.getString(key, "Classic").orEmpty().ifBlank { "Classic" }
                "lock_clock_color_argb" -> savedClockColorArgb = sp.getInt(key, android.graphics.Color.WHITE)
            }
        }
        lockPrefs.registerOnSharedPreferenceChangeListener(l)
        onDispose { lockPrefs.unregisterOnSharedPreferenceChangeListener(l) }
    }
    val savedClockFontFamily = remember(savedClockStyle) {
        when (savedClockStyle) {
            "Serif", "Editorial" -> androidx.compose.ui.text.font.FontFamily.Serif
            "Stencil", "Mono", "Technical" -> androidx.compose.ui.text.font.FontFamily.Monospace
            else -> androidx.compose.ui.text.font.FontFamily.SansSerif
        }
    }
    DisposableEffect(context) {
        val lockBatRecv = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) {
                when (i?.action) {
                    Intent.ACTION_POWER_CONNECTED -> { isChargingNow = true; standbyDismissed = false }
                    Intent.ACTION_POWER_DISCONNECTED -> { isChargingNow = false; standbyDismissed = false }
                    Intent.ACTION_BATTERY_CHANGED -> {
                        val s = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                        isChargingNow = s == BatteryManager.BATTERY_STATUS_CHARGING || s == BatteryManager.BATTERY_STATUS_FULL
                    }
                }
            }
        }
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(lockBatRecv, f, Context.RECEIVER_EXPORTED)
            else @Suppress("DEPRECATION") context.registerReceiver(lockBatRecv, f)
        }
        onDispose { runCatching { context.unregisterReceiver(lockBatRecv) } }
    }

    val groups = remember(notificationJson) {
        val history = runCatching { JSONArray(notificationJson) }.getOrDefault(JSONArray())
        (0 until history.length()).mapNotNull { history.optJSONObject(it) }
            .groupBy { it.optString("app").ifBlank { "Other" } }
            .toList().sortedByDescending { (_, items) -> items.maxOfOrNull { it.optLong("posted_at") } ?: 0L }
    }
    val expandedApps = remember { mutableStateMapOf<String, Boolean>() }

    fun toggleLockTorch() {
        runCatching {
            val id = cameraManager.cameraIdList.firstOrNull { cid ->
                cameraManager.getCameraCharacteristics(cid).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return
            cameraManager.setTorchMode(id, !torchOn)
            torchOn = !torchOn
        }
    }

    // Authentic iOS Lock Screen + Apple Long-Press Card Carousel Switcher!
    // Long-press anywhere on the Lock Screen to zoom out into Apple's classic card carousel
    // with swipeable Lock Screen faces, Focus link pill, Customize pill, and blue + Wallpaper button!
    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(switcherMode) {
                detectTapGestures(
                    onLongPress = {
                        if (!switcherMode) {
                            WippixHaptics.longPress(view)
                            switcherMode = true
                        }
                    }
                )
            }
            .pointerInput(onBack, switcherMode) {
                if (!switcherMode) {
                    var drag = 0f
                    detectVerticalDragGestures(
                        onVerticalDrag = { change, amount -> drag += amount; change.consume() },
                        onDragEnd = { if (drag < -58.dp.toPx()) onBack(); drag = 0f },
                        onDragCancel = { drag = 0f }
                    )
                }
            }
    ) {
        if (lockWallpaper != null) {
            Image(
                bitmap = lockWallpaper,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color(0x28000000),
                        0.45f to activeScrimTint,
                        1f to Color(0x48000000)
                    )
                )
        )

        if (isChargingNow && standbyEnabled && !standbyDismissed && !switcherMode) {
            WippixStandByChargingScreen(
                timeLine = timeLine,
                dateLine = dateLine,
                batteryPct = batteryPct,
                clockStretchY = savedClockStretch,
                clockFontFamily = savedClockFontFamily,
                clockFontStyle = savedClockStyle,
                onWake = { standbyDismissed = true }
            )
            return@Box
        }
        if (switcherMode) {
            // Classic Apple iOS Lock Screen Long-Press Carousel Switcher UI!
            val switcherPagerState = androidx.compose.foundation.pager.rememberPagerState(
                initialPage = activePreset.coerceIn(0, presetConfigs.size),
                pageCount = { presetConfigs.size + 1 } // +1 for Apple's "+ Add New" card at the end
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0xB8070A12))
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(Modifier.height(22.dp))
                    // Top label matching iOS switcher
                    val pageIdx = switcherPagerState.currentPage
                    Text(
                        if (pageIdx < presetConfigs.size) (presetConfigs[pageIdx][0] as String).uppercase(Locale.US)
                        else "ADD NEW WALLPAPER",
                        color = Color(0xCCFFFFFF),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.8.sp
                    )
                    Spacer(Modifier.height(12.dp))

                    // Swipeable 3D Zoomed-Out Lock Screen Cards Carousel
                    androidx.compose.foundation.pager.HorizontalPager(
                        state = switcherPagerState,
                        contentPadding = PaddingValues(horizontal = 46.dp),
                        pageSpacing = 18.dp,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) { cardIndex ->
                        val pageOffset = ((switcherPagerState.currentPage - cardIndex) + switcherPagerState.currentPageOffsetFraction)
                            .coerceIn(-1f, 1f)
                        val cardScale = 1f - kotlin.math.abs(pageOffset) * 0.08f
                        val cardShape = RoundedCornerShape(38.dp)

                        if (cardIndex < presetConfigs.size) {
                            val cfg = presetConfigs[cardIndex]
                            val cColor = cfg[1] as Color
                            val cWeight = cfg[2] as FontWeight
                            val cTint = cfg[4] as Color
                            val isSelected = cardIndex == activePreset
                            val shortDate = remember(now) { SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(now) }

                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        scaleX = cardScale
                                        scaleY = cardScale
                                    }
                                    .shadow(24.dp, cardShape, ambientColor = Color.Black, spotColor = Color.Black)
                                    .clip(cardShape)
                                    .background(Color(0xFF121724))
                                    .border(
                                        width = if (isSelected) 2.2.dp else 1.2.dp,
                                        brush = Brush.verticalGradient(
                                            if (isSelected) listOf(Color.White, Color(0x88007AFF), Color(0xAAFFFFFF))
                                            else listOf(Color(0x66FFFFFF), Color(0x22FFFFFF), Color(0x44FFFFFF))
                                        ),
                                        shape = cardShape
                                    )
                                    .clickable {
                                        WippixHaptics.confirm(view)
                                        activePreset = cardIndex
                                        lockPrefs.edit().putInt("lock_active_preset", cardIndex).apply()
                                        switcherMode = false
                                    }
                            ) {
                                if (lockWallpaper != null) {
                                    Image(
                                        bitmap = lockWallpaper,
                                        contentDescription = null,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = androidx.compose.ui.layout.ContentScale.Crop
                                    )
                                }
                                Box(Modifier.fillMaxSize().background(cTint))
                                Column(
                                    Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 18.dp, vertical = 22.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        shortDate,
                                        color = Color(0xF0FFFFFF),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        timeLine,
                                        color = cColor,
                                        fontSize = 64.sp,
                                        fontWeight = cWeight,
                                        letterSpacing = (-2.5).sp
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    // Mini 3-widget preview row inside card
                                    Row(
                                        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(Modifier.size(38.dp).clip(CircleShape).background(Color(0x33FFFFFF)), contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.WbSunny, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                        }
                                        Box(Modifier.size(38.dp).clip(CircleShape).background(Color(0x33FFFFFF)), contentAlignment = Alignment.Center) {
                                            Text("$batteryPct%", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Box(Modifier.size(38.dp).clip(CircleShape).background(Color(0x33FFFFFF)), contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.Notifications, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    Spacer(Modifier.weight(1f))
                                    // Apple Focus pill inside bottom of Lock Screen card!
                                    Box(
                                        Modifier
                                            .clip(CircleShape)
                                            .background(if (focusLinked) Color(0xCCFFFFFF) else Color(0x44000000))
                                            .border(0.8.dp, Color(0x44FFFFFF), CircleShape)
                                            .clickable {
                                                WippixHaptics.tap(view)
                                                focusLinked = !focusLinked
                                                lockPrefs.edit().putBoolean("lock_focus_linked", focusLinked).apply()
                                            }
                                            .padding(horizontal = 14.dp, vertical = 7.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Bedtime,
                                                contentDescription = null,
                                                tint = if (focusLinked) Color(0xFF5856D6) else Color.White,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                if (focusLinked) "Do Not Disturb" else "Focus",
                                                color = if (focusLinked) Color(0xFF14151A) else Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            // Final card: Apple's "+ Add New" Wallpaper Gallery Card
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        scaleX = cardScale
                                        scaleY = cardScale
                                    }
                                    .clip(cardShape)
                                    .background(Color(0x441C2436))
                                    .border(1.2.dp, Color(0x48FFFFFF), cardShape)
                                    .clickable {
                                        WippixHaptics.confirm(view)
                                        onPickLockWallpaper()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        Modifier
                                            .size(64.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF007AFF)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = "Add New", tint = Color.White, modifier = Modifier.size(32.dp))
                                    }
                                    Text("Add New Wallpaper", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                    Text("Choose from your Photos", color = Color(0xAAFFFFFF), fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // Carousel Page Dots
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        repeat(presetConfigs.size + 1) { dotIdx ->
                            val active = switcherPagerState.currentPage == dotIdx
                            Box(
                                Modifier
                                    .size(if (active) 7.dp else 6.dp)
                                    .clip(CircleShape)
                                    .background(if (active) Color.White else Color(0x55FFFFFF))
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    // Classic Apple Bottom Action Bar: Centered "Customize" Pill + Bottom-Right Blue "+" Circle Button!
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 4.dp)
                    ) {
                        if (switcherPagerState.currentPage < presetConfigs.size) {
                            Box(
                                Modifier
                                    .align(Alignment.Center)
                                    .height(44.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x48FFFFFF))
                                    .border(1.dp, Color(0x70FFFFFF), CircleShape)
                                    .clickable {
                                        WippixHaptics.confirm(view)
                                        val chosen = switcherPagerState.currentPage.coerceIn(0, presetConfigs.lastIndex)
                                        activePreset = chosen
                                        lockPrefs.edit().putInt("lock_active_preset", chosen).apply()
                                        switcherMode = false
                                        onCustomizeLockScreen()
                                    }
                                    .padding(horizontal = 30.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Customize", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        Box(
                            Modifier
                                .align(Alignment.CenterEnd)
                                .size(48.dp)
                                .shadow(10.dp, CircleShape)
                                .clip(CircleShape)
                                .background(Color(0xFF007AFF))
                                .clickable {
                                    WippixHaptics.confirm(view)
                                    onPickLockWallpaper()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Add Wallpaper", tint = Color.White, modifier = Modifier.size(26.dp))
                        }
                    }
                }
            }
            return@Box
        }
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Authentic iOS 27 Lock Screen Glass Clock + 3-Widget Row (matched to Figma 12740:35191)
            val lockCity = remember(now) { lockPrefs.getString("weather_location", "").orEmpty() }
            val lockTemp = remember(now) { lockPrefs.getInt("weather_temp", 0) }
            val lockCond = remember(now) { lockPrefs.getString("weather_condition", "Clear sky").orEmpty().ifBlank { "Clear sky" } }
            val shortDateLine = remember(now) { SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(now) }

            Spacer(Modifier.height(14.dp))
            if (savedClockCompact) {
                IOS27CompactLockClock(
                    timeText = timeLine,
                    dateText = if (lockCity.isNotBlank()) "$shortDateLine · $lockCity" else dateLine,
                    tint = Color(savedClockColorArgb)
                )
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        if (lockCity.isNotBlank()) "$shortDateLine · $lockCity" else dateLine,
                        color = Color(0xF2FFFFFF),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = TextStyle(shadow = Shadow(Color(0x66000000), Offset(0f, 1f), 6f))
                    )
                }
                Spacer(Modifier.height(4.dp))
                IOS27LiquidGlassClock(
                    timeText = timeLine,
                    stretchY = savedClockStretch,
                    weightFraction = savedClockWeight,
                    fontStyle = savedClockStyle,
                    tintColor = Color(savedClockColorArgb),
                    opacity = savedClockOpacity,
                    isGlass = savedClockGlass,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (isChargingNow) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0x3830D158))
                        .border(1.dp, Color(0x8030D158), CircleShape)
                        .clickable { standbyDismissed = false }
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Default.Bolt, null, tint = Color(0xFF5CFF8A), modifier = Modifier.size(14.dp))
                    Text(
                        "Charging · $batteryPct% · Tap for StandBy",
                        color = Color(0xFFD8FFE3),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // 3-Widget iOS 27 Lock Screen Row: Weather · Circular Battery Gauge · Liquid Glass Sunset/Notif Orb
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, start = 12.dp, end = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 1. Inline Weather summary
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.WbSunny, null, tint = Color(0xF5FFFFFF), modifier = Modifier.size(16.dp))
                        Text("${lockTemp}°", color = Color(0xF5FFFFFF), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Text(lockCond, color = Color(0xE0FFFFFF), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Text("H:${lockTemp + 4}° L:${lockTemp - 3}°", color = Color(0xCCFFFFFF), fontSize = 11.sp)
                }

                // 2. Circular Battery Gauge Ring (matches Figma 12740:35191 center gauge)
                Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                        val stroke = 4.2.dp.toPx()
                        val inset = stroke / 2f
                        val sz = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
                        drawArc(
                            color = Color(0x40FFFFFF),
                            startAngle = 135f,
                            sweepAngle = 270f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = sz,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        )
                        drawArc(
                            color = Color(0xF0FFFFFF),
                            startAngle = 135f,
                            sweepAngle = 270f * (batteryPct / 100f),
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = sz,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        )
                    }
                    Text("$batteryPct", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                }

                // 3. Circular Liquid Glass Orb (Notifications count / All Caught Up)
                LiquidGlassPanel(
                    modifier = Modifier.size(56.dp),
                    shape = CircleShape,
                    dockStyle = true,
                    cornerRadiusDp = 28f,
                    tintOverride = Color(0xFFF8F8F8),
                    tintAlphaOverride = 0.14f,
                    frostStrength = 0.24f
                ) {
                    Column(
                        Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Default.Notifications, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Text(
                            if (groups.isEmpty()) "0" else "${groups.sumOf { it.second.size }}",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            // Stacked Liquid Glass Notification Cards anchored above bottom controls (Image 2 left!)
            if (groups.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 8.dp, start = 4.dp, end = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Notification Center", color = Color(0xE8FFFFFF), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    LiquidGlassPanel(
                        modifier = Modifier.wrapContentWidth().height(28.dp).clickable {
                            context.sendBroadcast(Intent(WippixNotificationListenerService.ACTION_DISMISS_ALL).setPackage(context.packageName))
                        },
                        shape = CircleShape,
                        dockStyle = true,
                        cornerRadiusDp = 14f,
                        tintOverride = Color(0xFF1A1E2A),
                        tintAlphaOverride = 0.40f
                    ) {
                        Box(Modifier.fillMaxHeight().padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                            Text("Clear", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    groups.forEach { (appName, items) ->
                        val expanded = expandedApps[appName] ?: false
                        val orderedItems = items.sortedByDescending { it.optLong("posted_at") }
                        val latest = orderedItems.firstOrNull()
                        val showStack = !expanded && orderedItems.size > 1
                        val appPackage = items.firstOrNull()?.optString("package").orEmpty()
                        val appIcon = remember(appPackage) {
                            runCatching { context.packageManager.getApplicationIcon(appPackage) }.getOrNull()
                        }

                        // 3D Stepped Stacked Liquid Glass Notification Card (Image 2 left)
                        Box(Modifier.fillMaxWidth().padding(bottom = if (showStack) 12.dp else 0.dp)) {
                            if (showStack) {
                                // Back-most 3rd depth layer
                                LiquidGlassPanel(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp)
                                        .offset(y = 11.dp)
                                        .height(66.dp),
                                    shape = RoundedCornerShape(22.dp),
                                    dockStyle = true,
                                    cornerRadiusDp = 22f,
                                    tintOverride = Color(0xFF1A1D26),
                                    tintAlphaOverride = 0.28f
                                ) { }
                                // Middle 2nd depth layer
                                LiquidGlassPanel(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 7.dp)
                                        .offset(y = 6.dp)
                                        .height(66.dp),
                                    shape = RoundedCornerShape(23.dp),
                                    dockStyle = true,
                                    cornerRadiusDp = 23f,
                                    tintOverride = Color(0xFF1A1D26),
                                    tintAlphaOverride = 0.36f
                                ) { }
                            }
                            // Front primary Liquid Glass notification card
                            LiquidGlassPanel(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateContentSize()
                                    .clickable {
                                        if (orderedItems.size > 1) expandedApps[appName] = !expanded
                                        else if (latest != null) onOpenApp(latest.optString("package"))
                                    },
                                shape = RoundedCornerShape(24.dp),
                                dockStyle = true,
                                cornerRadiusDp = 24f,
                                tintOverride = Color(0xFF1A1D26),
                                tintAlphaOverride = 0.46f,
                                frostStrength = 0.30f
                            ) {
                                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Box(
                                            Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(Color(0x28FFFFFF)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (appIcon != null) {
                                                AndroidView(
                                                    factory = { android.widget.ImageView(it).apply {
                                                        setImageDrawable(appIcon)
                                                        scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                                                    } },
                                                    modifier = Modifier.size(34.dp).clip(RoundedCornerShape(9.dp))
                                                )
                                            } else {
                                                Icon(Icons.Default.Notifications, null, tint = Color.White, modifier = Modifier.size(20.dp))
                                            }
                                        }
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    latest?.optString("title")?.ifBlank { appName } ?: appName,
                                                    color = Color.White,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                val postedAt = latest?.optLong("posted_at") ?: 0L
                                                val stamp = if (postedAt > 0L) SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(postedAt)) else "now"
                                                Text(stamp, color = Color(0xB3FFFFFF), fontSize = 11.sp)
                                            }
                                            val preview = latest?.optString("text").orEmpty()
                                            Text(
                                                if (preview.isNotBlank()) preview else if (showStack) "${orderedItems.size} notifications from $appName" else appName,
                                                color = Color(0xE0FFFFFF),
                                                fontSize = 13.sp,
                                                lineHeight = 17.sp,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    AnimatedVisibility(
                                        visible = expanded,
                                        enter = fadeIn(tween(160)) + expandVertically(tween(200)),
                                        exit = fadeOut(tween(120)) + shrinkVertically(tween(160))
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Box(Modifier.fillMaxWidth().height(0.5.dp).background(Color(0x28FFFFFF)))
                                            orderedItems.drop(1).forEach { item ->
                                                val key = item.optString("key")
                                                Row(
                                                    Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(Color(0x1EFFFFFF))
                                                        .clickable { onOpenApp(item.optString("package")) }
                                                        .padding(10.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(Modifier.weight(1f)) {
                                                        Text(
                                                            item.optString("title").ifBlank { appName },
                                                            color = Color.White,
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        val body = item.optString("text")
                                                        if (body.isNotBlank()) {
                                                            Text(body, color = Color(0xD6FFFFFF), fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                                        }
                                                    }
                                                    Icon(
                                                        Icons.Default.Close,
                                                        "Dismiss",
                                                        tint = Color(0xB3FFFFFF),
                                                        modifier = Modifier.size(18.dp).clickable {
                                                            context.sendBroadcast(
                                                                Intent(WippixNotificationListenerService.ACTION_DISMISS_NOTIFICATION)
                                                                    .setPackage(context.packageName)
                                                                    .putExtra(WippixNotificationListenerService.EXTRA_NOTIFICATION_KEY, key)
                                                            )
                                                        }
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
            }

            // Bottom Lock Screen Flashlight (left) & Camera (right) circular Liquid Glass buttons (Image 4 right!)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp, bottom = 10.dp, start = 16.dp, end = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidGlassPanel(
                    modifier = Modifier.size(52.dp).clickable { toggleLockTorch() },
                    shape = CircleShape,
                    dockStyle = true,
                    cornerRadiusDp = 26f,
                    tintOverride = if (torchOn) Color.White else Color(0xFF141822),
                    tintAlphaOverride = if (torchOn) 0.90f else 0.46f
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            if (torchOn) Icons.Default.FlashlightOn else Icons.Default.FlashlightOff,
                            contentDescription = "Flashlight",
                            tint = if (torchOn) Color(0xFF111216) else Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Text(
                    "Swipe up to unlock",
                    color = Color(0xB8FFFFFF),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.clickable(onClick = onBack).padding(8.dp)
                )
                LiquidGlassPanel(
                    modifier = Modifier.size(52.dp).clickable {
                        runCatching {
                            context.startActivity(
                                Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    },
                    shape = CircleShape,
                    dockStyle = true,
                    cornerRadiusDp = 26f,
                    tintOverride = Color(0xFF141822),
                    tintAlphaOverride = 0.46f
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.CameraAlt,
                            contentDescription = "Camera",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ControlCentreScreen(
    mediaTitle: String,
    mediaArtist: String,
    mediaPackage: String,
    mediaPlaying: Boolean,
    onOpenMediaApp: (String) -> Unit,
    onOpenWippixSettings: () -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val settingsDark = LocalWippixSettingsDark.current
    val controlPrimary = if (settingsDark) Color.White else Color(0xFF17181C)
    val controlSecondary = if (settingsDark) Color(0xDDEEF2F8) else Color(0xFF666872)
    val controlMuted = if (settingsDark) Color(0xBDEEF2F8) else Color(0xFF777981)
    val controlTile = if (settingsDark) Color(0x24FFFFFF) else Color(0x4DF7F0E7)
    val controlDivider = if (settingsDark) Color(0x35FFFFFF) else Color(0xFFD8D1C8)
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val notificationManager = remember(context) {
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    }
    val cameraManager = remember(context) {
        context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    }
    val prefs = remember(context) { context.getSharedPreferences("wippix_settings", Context.MODE_PRIVATE) }
    val defaultControls = remember { setOf("connectivity", "bluetooth", "flashlight", "rotation", "focus", "battery", "settings", "display") }
    var visibleControls by remember {
        mutableStateOf(prefs.getStringSet("control_centre_visible_tiles", null)?.toSet() ?: defaultControls)
    }
    val maxMusicVolume = remember(audioManager) {
        audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    }
    var musicVolume by remember(audioManager) {
        mutableFloatStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat())
    }
    var brightness by remember(context) {
        mutableFloatStateOf(runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS).toFloat()
        }.getOrDefault(128f).coerceIn(0f, 255f))
    }
    var autoRotateEnabled by remember(context) {
        mutableStateOf(runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
        }.getOrDefault(false))
    }
    var focusEnabled by remember(notificationManager) {
        mutableStateOf(notificationManager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL)
    }
    var editMode by remember { mutableStateOf(false) }
    var torchEnabled by remember { mutableStateOf(false) }
    var torchStrength by remember { mutableFloatStateOf(1f) }
    var showTorchOptions by remember { mutableStateOf(false) }
    val canWriteBrightness = Settings.System.canWrite(context)
    fun openSystemPanel(action: String) {
        runCatching { context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
    fun openWriteSettings() {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
    fun toggleAutoRotate() {
        if (!Settings.System.canWrite(context)) {
            openWriteSettings()
            return
        }
        val currentlyEnabled = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
        }.getOrDefault(autoRotateEnabled)
        val nextEnabled = !currentlyEnabled
        if (Settings.System.putInt(
                context.contentResolver,
                Settings.System.ACCELEROMETER_ROTATION,
                if (nextEnabled) 1 else 0
            )
        ) {
            autoRotateEnabled = nextEnabled
        } else {
            openSystemPanel(Settings.ACTION_DISPLAY_SETTINGS)
        }
    }
    fun toggleFocus() {
        if (!notificationManager.isNotificationPolicyAccessGranted) {
            openSystemPanel(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            return
        }
        val currentlyEnabled = notificationManager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
        val nextFilter = if (currentlyEnabled) {
            NotificationManager.INTERRUPTION_FILTER_ALL
        } else {
            NotificationManager.INTERRUPTION_FILTER_PRIORITY
        }
        try {
            notificationManager.setInterruptionFilter(nextFilter)
            focusEnabled = nextFilter != NotificationManager.INTERRUPTION_FILTER_ALL
        } catch (securityException: SecurityException) {
            openSystemPanel(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
        }
    }
    fun findFlashCamera(): String? = runCatching {
        cameraManager.cameraIdList.firstOrNull { id ->
            cameraManager.getCameraCharacteristics(id)
                .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
    }.getOrNull()
    fun setTorch(enabled: Boolean) {
        val cameraId = findFlashCamera() ?: return
        runCatching {
            cameraManager.setTorchMode(cameraId, enabled)
            torchEnabled = enabled
        }
    }
    fun setTorchLevel(level: Int) {
        val cameraId = findFlashCamera() ?: return
        if (Build.VERSION.SDK_INT >= 33) {
            runCatching {
                cameraManager.turnOnTorchWithStrengthLevel(cameraId, level.coerceAtLeast(1))
                torchEnabled = true
                torchStrength = level.toFloat()
            }
        }
    }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) setTorch(!torchEnabled)
    }
    fun toggleTorch() {
        if (context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            setTorch(!torchEnabled)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }
    data class QuickControl(
        val key: String,
        val icon: ImageVector,
        val label: String,
        val action: () -> Unit,
        val active: Boolean = false,
        val longAction: (() -> Unit)? = null
    )
    val controls = listOf(
        QuickControl("connectivity", Icons.Default.Wifi, "Wi-Fi & mobile", {
            if (Build.VERSION.SDK_INT >= 29) openSystemPanel(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
            else openSystemPanel(Settings.ACTION_WIFI_SETTINGS)
        }),
        QuickControl("bluetooth", Icons.Default.Bluetooth, "Bluetooth", {
            openSystemPanel(Settings.ACTION_BLUETOOTH_SETTINGS)
        }),
        QuickControl("flashlight", if (torchEnabled) Icons.Default.FlashlightOn else Icons.Default.FlashlightOff,
            if (torchEnabled) "Flashlight on" else "Flashlight", { toggleTorch() }, torchEnabled,
            { if (context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) showTorchOptions = true
              else cameraPermissionLauncher.launch(Manifest.permission.CAMERA) }),
        QuickControl("rotation", Icons.Default.ScreenRotation, "Auto-rotate", {
            toggleAutoRotate()
        }, autoRotateEnabled, { openSystemPanel(Settings.ACTION_DISPLAY_SETTINGS) }),
        QuickControl("focus", Icons.Default.DoNotDisturbOn, "Focus", {
            toggleFocus()
        }, focusEnabled, { openSystemPanel(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS) }),
        QuickControl("battery", Icons.Default.BatteryChargingFull, "Battery", {
            openSystemPanel(Settings.ACTION_BATTERY_SAVER_SETTINGS)
        }),
        QuickControl("settings", Icons.Default.Settings, "All settings", {
            openSystemPanel(Settings.ACTION_SETTINGS)
        }),
        QuickControl("display", Icons.Default.DisplaySettings, "Display", {
            openSystemPanel(Settings.ACTION_DISPLAY_SETTINGS)
        })
    )
    val shownControls = controls.filter { it.key in visibleControls }
    val connectivityControls = shownControls.filter { it.key == "connectivity" || it.key == "bluetooth" }
    val otherControls = shownControls.filterNot { it.key == "connectivity" || it.key == "bluetooth" }
    val hasMedia = mediaTitle.isNotBlank() && mediaPackage.isNotBlank()
    fun sendMediaControl(action: String) {
        if (hasMedia) {
            context.sendBroadcast(
                Intent(WippixNotificationListenerService.ACTION_MEDIA_CONTROL)
                    .setPackage(context.packageName)
                    .putExtra(WippixNotificationListenerService.EXTRA_MEDIA_PACKAGE, mediaPackage)
                    .putExtra(WippixNotificationListenerService.EXTRA_MEDIA_ACTION, action)
            )
        }
    }

    val ccView = LocalView.current
    var showExpandedConnectivity by remember { mutableStateOf(false) }
    var showExpandedMedia by remember { mutableStateOf(false) }
    var showExpandedFocus by remember { mutableStateOf(false) }
    var selectedFocusMode by remember { mutableStateOf("Do Not Disturb") }

    // Exact iOS 27 Control Center layout matching official reference (Image 3 left)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x7806080E))
            .pointerInput(onBack) {
                var distance = 0f
                detectVerticalDragGestures(
                    onVerticalDrag = { change, amount -> distance += amount; change.consume() },
                    onDragEnd = { if (distance < -56.dp.toPx()) onBack(); distance = 0f },
                    onDragCancel = { distance = 0f }
                )
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onBack() }
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 28.dp, top = 16.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top bar: + (left) and Power/Close (right)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidGlassPanel(
                    modifier = Modifier.size(36.dp).clickable { editMode = !editMode },
                    shape = CircleShape,
                    dockStyle = true,
                    cornerRadiusDp = 18f,
                    tintOverride = if (editMode) Color(0xFF007AFF) else Color(0xFF1A1E28),
                    tintAlphaOverride = if (editMode) 0.72f else 0.44f
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            if (editMode) Icons.Default.Check else Icons.Default.Add,
                            contentDescription = "Customize",
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
                LiquidGlassPanel(
                    modifier = Modifier.size(36.dp).clickable(onClick = onBack),
                    shape = CircleShape,
                    dockStyle = true,
                    cornerRadiusDp = 18f,
                    tintOverride = Color(0xFF1A1E28),
                    tintAlphaOverride = 0.44f
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.PowerSettingsNew,
                            contentDescription = "Close Control Center",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            IOSStatusBar(Modifier.fillMaxWidth().height(20.dp))

            // Row 1: 2x2 Connectivity Cluster (with 4-mini-icon sub-cluster!) + 2x2 Media Card
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                LiquidGlassPanel(
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(1f)
                        .combinedClickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                WippixHaptics.tap(ccView)
                                showExpandedConnectivity = true
                            },
                            onLongClick = {
                                WippixHaptics.longPress(ccView)
                                showExpandedConnectivity = true
                            }
                        ),
                    shape = RoundedCornerShape(28.dp),
                    dockStyle = true,
                    cornerRadiusDp = 28f,
                    tintOverride = Color(0xFF181C26),
                    tintAlphaOverride = 0.52f,
                    frostStrength = 0.32f
                ) {
                    Column(
                        Modifier.fillMaxSize().padding(13.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            IOS27ControlCircle(
                                icon = Icons.Default.AirplanemodeActive,
                                active = false,
                                activeBg = Color(0xFFFF9F0A),
                                onClick = { openSystemPanel(Settings.ACTION_AIRPLANE_MODE_SETTINGS) }
                            )
                            IOS27ControlCircle(
                                icon = Icons.Default.WifiTethering,
                                active = false,
                                activeBg = Color(0xFF007AFF),
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= 29) openSystemPanel(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
                                    else openSystemPanel(Settings.ACTION_WIRELESS_SETTINGS)
                                }
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            IOS27ControlCircle(
                                icon = Icons.Default.Wifi,
                                active = true,
                                activeBg = Color(0xFF007AFF),
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= 29) openSystemPanel(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
                                    else openSystemPanel(Settings.ACTION_WIFI_SETTINGS)
                                }
                            )
                            // Iconic iOS 27 4-mini-icon connectivity sub-cluster (tap expands full Connectivity Liquid Glass sheet!)
                            Column(
                                Modifier
                                    .size(52.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        WippixHaptics.confirm(ccView)
                                        showExpandedConnectivity = true
                                    },
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Box(
                                        Modifier.size(23.dp).clip(CircleShape).background(Color(0xFF34C759)),
                                        contentAlignment = Alignment.Center
                                    ) { Icon(Icons.Default.SignalCellularAlt, null, tint = Color.White, modifier = Modifier.size(13.dp)) }
                                    Box(
                                        Modifier.size(23.dp).clip(CircleShape).background(Color(0xFF007AFF)),
                                        contentAlignment = Alignment.Center
                                    ) { Icon(Icons.Default.Bluetooth, null, tint = Color.White, modifier = Modifier.size(13.dp)) }
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Box(
                                        Modifier.size(23.dp).clip(CircleShape).background(Color(0xFF30D158)),
                                        contentAlignment = Alignment.Center
                                    ) { Icon(Icons.Default.Link, null, tint = Color.White, modifier = Modifier.size(13.dp)) }
                                    Box(
                                        Modifier.size(23.dp).clip(CircleShape).background(Color(0x38FFFFFF)),
                                        contentAlignment = Alignment.Center
                                    ) { Icon(Icons.Default.VpnKey, null, tint = Color.White, modifier = Modifier.size(12.dp)) }
                                }
                            }
                        }
                    }
                }

                // 2x2 Now Playing Liquid Glass Tile (long-press expands full iOS 27 Now Playing sheet!)
                LiquidGlassPanel(
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(1f)
                        .combinedClickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                WippixHaptics.tap(ccView)
                                if (hasMedia) onOpenMediaApp(mediaPackage) else showExpandedMedia = true
                            },
                            onLongClick = {
                                WippixHaptics.longPress(ccView)
                                showExpandedMedia = true
                            }
                        ),
                    shape = RoundedCornerShape(28.dp),
                    dockStyle = true,
                    cornerRadiusDp = 28f,
                    tintOverride = Color(0xFF181C26),
                    tintAlphaOverride = 0.52f,
                    frostStrength = 0.32f
                ) {
                    Column(
                        Modifier.fillMaxSize().padding(14.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0x30FFFFFF)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.MusicNote, null, tint = Color.White, modifier = Modifier.size(22.dp))
                            }
                            Box(
                                Modifier.size(28.dp).clip(CircleShape).background(Color(0x24FFFFFF)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Sensors,
                                    null,
                                    tint = if (mediaPlaying) Color(0xFF34C759) else Color.White,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                if (hasMedia) mediaTitle else "Not Playing",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                if (hasMedia) mediaArtist.ifBlank { "Artist" } else "Audio",
                                color = Color(0xA6FFFFFF),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.FastRewind,
                                "Previous",
                                tint = if (hasMedia) Color.White else Color(0x70FFFFFF),
                                modifier = Modifier.size(22.dp).clip(CircleShape)
                                    .clickable(enabled = hasMedia) { sendMediaControl("previous") }
                            )
                            Icon(
                                if (mediaPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                if (mediaPlaying) "Pause" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp).clip(CircleShape)
                                    .clickable(enabled = hasMedia) { sendMediaControl("play_pause") }
                            )
                            Icon(
                                Icons.Default.FastForward,
                                "Next",
                                tint = if (hasMedia) Color.White else Color(0x70FFFFFF),
                                modifier = Modifier.size(22.dp).clip(CircleShape)
                                    .clickable(enabled = hasMedia) { sendMediaControl("next") }
                            )
                        }
                    }
                }
            }

            // Row 2: Camera + Silent Bell + Focus Capsule (left) + Yellow-Sun Brightness & Blue-Speaker Volume Sliders (right)
            Row(
                Modifier.fillMaxWidth().height(152.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(
                    Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        IOS27GlassToggleButton(
                            modifier = Modifier.weight(1f).height(69.dp),
                            icon = Icons.Default.CameraAlt,
                            active = false,
                            activeIconTint = Color(0xFF14151A),
                            onClick = { openSystemPanel(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA) }
                        )
                        IOS27GlassToggleButton(
                            modifier = Modifier.weight(1f).height(69.dp),
                            icon = if (focusEnabled) Icons.Default.NotificationsOff else Icons.Default.Notifications,
                            active = focusEnabled,
                            activeIconTint = Color(0xFFFF3B30),
                            onClick = { toggleFocus() },
                            onLongClick = { openSystemPanel(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS) }
                        )
                    }

                    // Focus Moon Capsule (tap toggles Focus, long-press expands iOS 27 Focus Modes sheet!)
                    LiquidGlassPanel(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(69.dp)
                            .combinedClickable(
                                onClick = {
                                    WippixHaptics.confirm(ccView)
                                    toggleFocus()
                                },
                                onLongClick = {
                                    WippixHaptics.longPress(ccView)
                                    showExpandedFocus = true
                                }
                            ),
                        shape = CircleShape,
                        dockStyle = true,
                        cornerRadiusDp = 34f,
                        tintOverride = if (focusEnabled) Color.White else Color(0xFF181C26),
                        tintAlphaOverride = if (focusEnabled) 0.90f else 0.52f,
                        frostStrength = 0.32f
                    ) {
                        Row(
                            Modifier.fillMaxSize().padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(11.dp)
                        ) {
                            Box(
                                Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(if (focusEnabled) Color(0xFF5E5CE6) else Color(0x28FFFFFF)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Bedtime,
                                    contentDescription = "Focus",
                                    tint = Color.White,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Column {
                                Text(
                                    if (focusEnabled) selectedFocusMode else "Focus",
                                    color = if (focusEnabled) Color(0xFF111216) else Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    if (focusEnabled) "On" else "Tap to enable",
                                    color = if (focusEnabled) Color(0xFF5A5D68) else Color(0x99FFFFFF),
                                    fontSize = 10.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Vertical Liquid Glass Brightness (Yellow Sun!) & Volume (Blue Speaker!) Sliders (Image 3 left)
                Row(
                    Modifier.weight(1f).fillMaxHeight(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    IOS27VerticalGlassSlider(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        fraction = (brightness / 255f).coerceIn(0f, 1f),
                        icon = Icons.Default.WbSunny,
                        activeIconTint = Color(0xFFFFCC00),
                        onFractionChange = { frac ->
                            val value = (frac * 255f).coerceIn(0f, 255f)
                            brightness = value
                            if (canWriteBrightness) {
                                runCatching {
                                    Settings.System.putInt(
                                        context.contentResolver,
                                        Settings.System.SCREEN_BRIGHTNESS,
                                        value.toInt()
                                    )
                                }
                            } else {
                                openWriteSettings()
                            }
                        }
                    )
                    IOS27VerticalGlassSlider(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        fraction = (musicVolume / maxMusicVolume.toFloat()).coerceIn(0f, 1f),
                        icon = if (musicVolume <= 0.1f) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                        activeIconTint = Color(0xFF007AFF),
                        onFractionChange = { frac ->
                            val value = (frac * maxMusicVolume).coerceIn(0f, maxMusicVolume.toFloat())
                            musicVolume = value
                            runCatching {
                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, value.toInt(), 0)
                            }
                        }
                    )
                }
            }

            // Row 3: 2x2 Large Flashlight Tile (left) + Orientation / Screen Mirroring / Battery / Settings (right)
            Row(
                Modifier.fillMaxWidth().height(152.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                LiquidGlassPanel(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .combinedClickable(
                            onClick = { toggleTorch() },
                            onLongClick = {
                                if (context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                                    showTorchOptions = true
                                } else {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            }
                        ),
                    shape = RoundedCornerShape(28.dp),
                    dockStyle = true,
                    cornerRadiusDp = 28f,
                    tintOverride = if (torchEnabled) Color.White else Color(0xFF181C26),
                    tintAlphaOverride = if (torchEnabled) 0.90f else 0.52f,
                    frostStrength = 0.32f
                ) {
                    Column(
                        Modifier.fillMaxSize().padding(15.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(if (torchEnabled) Color(0xFF007AFF) else Color(0x28FFFFFF)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (torchEnabled) Icons.Default.FlashlightOn else Icons.Default.FlashlightOff,
                                contentDescription = "Flashlight",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                "Flashlight",
                                color = if (torchEnabled) Color(0xFF111216) else Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                if (torchEnabled) "On · Hold for beam" else "Off",
                                color = if (torchEnabled) Color(0xFF5A5D68) else Color(0x99FFFFFF),
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                Column(
                    Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        IOS27GlassToggleButton(
                            modifier = Modifier.weight(1f).height(69.dp),
                            icon = Icons.Default.ScreenLockRotation,
                            active = autoRotateEnabled,
                            activeIconTint = Color(0xFFFF3B30),
                            onClick = { toggleAutoRotate() },
                            onLongClick = { openSystemPanel(Settings.ACTION_DISPLAY_SETTINGS) }
                        )
                        IOS27GlassToggleButton(
                            modifier = Modifier.weight(1f).height(69.dp),
                            icon = Icons.Default.Cast,
                            active = false,
                            activeIconTint = Color(0xFF007AFF),
                            onClick = { openSystemPanel(Settings.ACTION_CAST_SETTINGS) }
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        IOS27GlassToggleButton(
                            modifier = Modifier.weight(1f).height(69.dp),
                            icon = Icons.Default.BatteryChargingFull,
                            active = false,
                            activeIconTint = Color(0xFF34C759),
                            onClick = { openSystemPanel(Settings.ACTION_BATTERY_SAVER_SETTINGS) }
                        )
                        IOS27GlassToggleButton(
                            modifier = Modifier.weight(1f).height(69.dp),
                            icon = Icons.Default.Settings,
                            active = false,
                            activeIconTint = Color.White,
                            onClick = onOpenWippixSettings,
                            onLongClick = { openSystemPanel(Settings.ACTION_SETTINGS) }
                        )
                    }
                }
            }

            if (editMode) {
                LiquidGlassPanel(
                    Modifier.fillMaxWidth(),
                    RoundedCornerShape(24.dp),
                    dockStyle = true,
                    cornerRadiusDp = 24f,
                    tintOverride = Color(0xFF181C26),
                    tintAlphaOverride = 0.62f
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "CONTROL CENTER",
                            color = Color(0x99FFFFFF),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp
                        )
                        if (!canWriteBrightness) {
                            Row(
                                Modifier.fillMaxWidth().clickable { openWriteSettings() }.padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Allow Brightness Control", color = Color.White, fontSize = 13.sp)
                                Text("Grant", color = Color(0xFF007AFF), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Text(
                            "Long-press Flashlight to adjust torch intensity. Swipe up or tap outside to close.",
                            color = Color(0xAAFFFFFF),
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        // Right-edge iOS 27 Control Center page indicators (Image 3 left)
        Column(
            Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Default.Favorite, null, tint = Color.White, modifier = Modifier.size(11.dp))
            Icon(Icons.Default.MusicNote, null, tint = Color(0x66FFFFFF), modifier = Modifier.size(11.dp))
            Icon(Icons.Default.Home, null, tint = Color(0x66FFFFFF), modifier = Modifier.size(11.dp))
            Icon(Icons.Default.Wifi, null, tint = Color(0x66FFFFFF), modifier = Modifier.size(11.dp))
        }

        // iOS 27 Long-Press / Tap Expanded Connectivity Liquid Glass Sheet (stays inside Control Centre!)
        AnimatedVisibility(
            visible = showExpandedConnectivity,
            enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.86f, animationSpec = WippixSprings.bouncyPop()),
            exit = fadeOut(tween(130)) + scaleOut(targetScale = 0.90f, animationSpec = WippixSprings.sheet())
        ) {
            var airplaneActive by remember {
                mutableStateOf(
                    runCatching {
                        Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0
                    }.getOrDefault(false)
                )
            }
            var wifiActive by remember { mutableStateOf(true) }
            var cellularActive by remember { mutableStateOf(true) }
            var bluetoothActive by remember { mutableStateOf(true) }
            var airdropActive by remember { mutableStateOf(false) }
            var hotspotActive by remember { mutableStateOf(false) }

            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0x88050810))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showExpandedConnectivity = false },
                contentAlignment = Alignment.Center
            ) {
                LiquidGlassPanel(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        ),
                    shape = RoundedCornerShape(36.dp),
                    dockStyle = true,
                    cornerRadiusDp = 36f,
                    tintOverride = Color(0xFF121622),
                    tintAlphaOverride = 0.48f,
                    frostStrength = 0.30f
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        @Composable
                        fun ExpandedConnItem(
                            icon: ImageVector,
                            title: String,
                            subtitle: String,
                            active: Boolean,
                            activeColor: Color,
                            onClick: () -> Unit,
                            onLongClick: () -> Unit
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.width(120.dp)
                            ) {
                                Box(
                                    Modifier
                                        .size(62.dp)
                                        .clip(CircleShape)
                                        .background(if (active) activeColor else Color(0x2EFFFFFF))
                                        .combinedClickable(
                                            onClick = {
                                                WippixHaptics.confirm(ccView)
                                                onClick()
                                            },
                                            onLongClick = {
                                                WippixHaptics.longPress(ccView)
                                                onLongClick()
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(icon, contentDescription = title, tint = Color.White, modifier = Modifier.size(28.dp))
                                }
                                Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text(subtitle, color = Color(0xAAFFFFFF), fontSize = 11.sp)
                            }
                        }

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            ExpandedConnItem(
                                Icons.Default.AirplanemodeActive, "Airplane Mode",
                                if (airplaneActive) "On" else "Off",
                                airplaneActive, Color(0xFFFF9F0A),
                                onClick = { airplaneActive = !airplaneActive; openSystemPanel(Settings.ACTION_AIRPLANE_MODE_SETTINGS) },
                                onLongClick = { openSystemPanel(Settings.ACTION_AIRPLANE_MODE_SETTINGS) }
                            )
                            ExpandedConnItem(
                                Icons.Default.SignalCellularAlt, "Cellular Data",
                                if (cellularActive) "On" else "Off",
                                cellularActive, Color(0xFF34C759),
                                onClick = {
                                    cellularActive = !cellularActive
                                    if (Build.VERSION.SDK_INT >= 29) openSystemPanel(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
                                },
                                onLongClick = { openSystemPanel(Settings.ACTION_WIRELESS_SETTINGS) }
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            ExpandedConnItem(
                                Icons.Default.Wifi, "Wi-Fi",
                                if (wifiActive) "Connected" else "Off",
                                wifiActive, Color(0xFF007AFF),
                                onClick = {
                                    wifiActive = !wifiActive
                                    if (Build.VERSION.SDK_INT >= 29) openSystemPanel(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
                                },
                                onLongClick = { openSystemPanel(Settings.ACTION_WIFI_SETTINGS) }
                            )
                            ExpandedConnItem(
                                Icons.Default.Bluetooth, "Bluetooth",
                                if (bluetoothActive) "On" else "Off",
                                bluetoothActive, Color(0xFF007AFF),
                                onClick = { bluetoothActive = !bluetoothActive },
                                onLongClick = { openSystemPanel(Settings.ACTION_BLUETOOTH_SETTINGS) }
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            ExpandedConnItem(
                                Icons.Default.WifiTethering, "AirDrop",
                                if (airdropActive) "Everyone" else "Receiving Off",
                                airdropActive, Color(0xFF007AFF),
                                onClick = { airdropActive = !airdropActive },
                                onLongClick = { openSystemPanel(Settings.ACTION_WIRELESS_SETTINGS) }
                            )
                            ExpandedConnItem(
                                Icons.Default.Link, "Hotspot",
                                if (hotspotActive) "Discoverable" else "Off",
                                hotspotActive, Color(0xFF30D158),
                                onClick = { hotspotActive = !hotspotActive },
                                onLongClick = { openSystemPanel(Settings.ACTION_WIRELESS_SETTINGS) }
                            )
                        }
                        Text(
                            "Tap to toggle · Hold for system panel",
                            color = Color(0x88FFFFFF),
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }

        // iOS 27 Long-Press Expanded Now Playing Liquid Glass Sheet
        AnimatedVisibility(
            visible = showExpandedMedia,
            enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.86f, animationSpec = WippixSprings.bouncyPop()),
            exit = fadeOut(tween(130)) + scaleOut(targetScale = 0.90f, animationSpec = WippixSprings.sheet())
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0x88050810))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showExpandedMedia = false },
                contentAlignment = Alignment.Center
            ) {
                LiquidGlassPanel(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        ),
                    shape = RoundedCornerShape(36.dp),
                    dockStyle = true,
                    cornerRadiusDp = 36f,
                    tintOverride = Color(0xFF121622),
                    tintAlphaOverride = 0.50f,
                    frostStrength = 0.30f
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Brush.linearGradient(listOf(Color(0xFF6366F1), Color(0xFFEC4899), Color(0xFFF59E0B)))),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.MusicNote, null, tint = Color.White, modifier = Modifier.size(30.dp))
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    if (hasMedia) mediaTitle else "Not Playing",
                                    color = Color.White,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    if (hasMedia) mediaArtist.ifBlank { "Now Playing" } else "Play music in any app",
                                    color = Color(0xAAFFFFFF),
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.SkipPrevious, "Previous", tint = Color.White, modifier = Modifier.size(34.dp).clickable { WippixHaptics.tap(ccView); sendMediaControl("previous") })
                            Box(
                                Modifier
                                    .size(58.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x2EFFFFFF))
                                    .clickable { WippixHaptics.confirm(ccView); sendMediaControl("toggle") },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(if (mediaPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, "Play or pause", tint = Color.White, modifier = Modifier.size(34.dp))
                            }
                            Icon(Icons.Default.SkipNext, "Next", tint = Color.White, modifier = Modifier.size(34.dp).clickable { WippixHaptics.tap(ccView); sendMediaControl("next") })
                        }
                        if (hasMedia) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(42.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x28FFFFFF))
                                    .clickable {
                                        showExpandedMedia = false
                                        onOpenMediaApp(mediaPackage)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Open Music App", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }

        // iOS 27 Long-Press Expanded Focus Modes Liquid Glass Sheet
        AnimatedVisibility(
            visible = showExpandedFocus,
            enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.86f, animationSpec = WippixSprings.bouncyPop()),
            exit = fadeOut(tween(130)) + scaleOut(targetScale = 0.90f, animationSpec = WippixSprings.sheet())
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0x88050810))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showExpandedFocus = false },
                contentAlignment = Alignment.Center
            ) {
                LiquidGlassPanel(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        ),
                    shape = RoundedCornerShape(34.dp),
                    dockStyle = true,
                    cornerRadiusDp = 34f,
                    tintOverride = Color(0xFF121622),
                    tintAlphaOverride = 0.50f,
                    frostStrength = 0.30f
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Focus Modes", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 4.dp))
                        listOf(
                            Triple("Do Not Disturb", Icons.Default.Bedtime, Color(0xFF5E5CE6)),
                            Triple("Personal", Icons.Default.Person, Color(0xFFAF52DE)),
                            Triple("Work", Icons.Default.Work, Color(0xFF32ADE6)),
                            Triple("Sleep", Icons.Default.NightlightRound, Color(0xFF30D158))
                        ).forEach { (modeName, modeIcon, modeColor) ->
                            val isSelected = focusEnabled && selectedFocusMode == modeName
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(if (isSelected) Color(0xE8FFFFFF) else Color(0x1EFFFFFF))
                                    .clickable {
                                        WippixHaptics.confirm(ccView)
                                        selectedFocusMode = modeName
                                        if (!focusEnabled) toggleFocus()
                                        showExpandedFocus = false
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    Modifier.size(38.dp).clip(CircleShape).background(modeColor),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(modeIcon, null, tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                                Text(
                                    modeName,
                                    color = if (isSelected) Color(0xFF111216) else Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isSelected) {
                                    Text("On", color = modeColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (showTorchOptions) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { showTorchOptions = false }) {
            LiquidGlassPanel(Modifier.fillMaxWidth(), RoundedCornerShape(25.dp), dockStyle = true) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Flashlight intensity", color = controlPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    if (Build.VERSION.SDK_INT >= 33) {
                        Text("Adjust the torch brightness.", color = controlSecondary, fontSize = 12.sp)
                        Slider(
                            value = torchStrength,
                            onValueChange = { value ->
                                torchStrength = value
                                val id = findFlashCamera()
                                if (id != null) {
                                    val max = runCatching { cameraManager.getCameraCharacteristics(id)
                                        .get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1 }.getOrDefault(1)
                                    setTorchLevel((value * max).toInt().coerceIn(1, max))
                                }
                            },
                            valueRange = 0.1f..1f
                        )
                    } else {
                        Text("Your Android version supports on/off control only.", color = controlSecondary, fontSize = 12.sp)
                    }
                    Text("Done", color = Color(0xFF1677F8), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.align(Alignment.End).clickable { showTorchOptions = false }.padding(8.dp))
                }
            }
        }
    }
}

@Composable
private fun IOS27ControlCircle(
    icon: ImageVector,
    active: Boolean,
    activeBg: Color,
    onClick: () -> Unit
) {
    Box(
        Modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(if (active) activeBg else Color(0x2BFFFFFF))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(23.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun IOS27GlassToggleButton(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    active: Boolean,
    activeIconTint: Color,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val buttonScale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = WippixSprings.iconPress(),
        label = "cc-toggle-scale"
    )
    LiquidGlassPanel(
        modifier = modifier
            .graphicsLayer {
                scaleX = buttonScale
                scaleY = buttonScale
            }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    WippixHaptics.confirm(view)
                    onClick()
                },
                onLongClick = onLongClick?.let { cb ->
                    {
                        WippixHaptics.longPress(view)
                        cb()
                    }
                }
            ),
        shape = CircleShape,
        dockStyle = true,
        cornerRadiusDp = 36f,
        tintOverride = if (active) Color.White else Color(0xFF101624),
        tintAlphaOverride = if (active) 0.86f else 0.26f,
        frostStrength = 0.30f,
        refractionStrength = 1.32f
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (active) activeIconTint else Color.White,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
private fun IOS27VerticalGlassSlider(
    modifier: Modifier = Modifier,
    fraction: Float,
    icon: ImageVector,
    activeIconTint: Color = Color(0xFF1C1D24),
    onFractionChange: (Float) -> Unit
) {
    val view = LocalView.current
    val currentOnChange by rememberUpdatedState(onFractionChange)
    val clamped = fraction.coerceIn(0f, 1f)
    var lastHapticBucket by remember { mutableIntStateOf((clamped * 20f).toInt()) }
    LiquidGlassPanel(
        modifier = modifier.pointerInput(Unit) {
            detectVerticalDragGestures { change, _ ->
                val h = size.height.toFloat().coerceAtLeast(1f)
                val newFrac = (1f - (change.position.y / h)).coerceIn(0f, 1f)
                val bucket = (newFrac * 20f).toInt()
                if (bucket != lastHapticBucket) {
                    lastHapticBucket = bucket
                    WippixHaptics.tick(view)
                }
                currentOnChange(newFrac)
                change.consume()
            }
        }.pointerInput(Unit) {
            detectTapGestures { offset ->
                val h = size.height.toFloat().coerceAtLeast(1f)
                val newFrac = (1f - (offset.y / h)).coerceIn(0f, 1f)
                WippixHaptics.tick(view)
                currentOnChange(newFrac)
            }
        },
        shape = RoundedCornerShape(28.dp),
        dockStyle = true,
        cornerRadiusDp = 28f,
        tintOverride = Color(0xFF101624),
        tintAlphaOverride = 0.30f,
        frostStrength = 0.32f,
        refractionStrength = 1.32f
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(clamped)
                    .background(Color(0xF0FFFFFF))
            )
            Icon(
                icon,
                contentDescription = null,
                tint = if (clamped > 0.24f) activeIconTint else Color.White,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp)
                    .size(22.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ControlCentreTile(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    active: Boolean = false
) {
    val settingsDark = LocalWippixSettingsDark.current
    val primary = if (settingsDark) Color.White else Color(0xFF17181C)
    LiquidGlassPanel(
        modifier.height(84.dp).combinedClickable(
            onClick = onClick,
            onLongClick = { onLongClick?.invoke() }
        ),
        RoundedCornerShape(20.dp),
        dockStyle = true
    ) {
        Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Icon(icon, contentDescription = null,
                tint = if (active) Color(0xFF1677F8) else primary,
                modifier = Modifier.size(22.dp))
            Text(label, color = primary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 2)
        }
    }
}

@Composable
private fun DockSettingsScreen(
    apps: List<LauncherApp>,
    selectedPackages: List<String>,
    onSelectionChanged: (List<String>) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val dark = LocalWippixSettingsDark.current
    val primary = if (dark) Color.White else Color(0xFF17181C)
    val secondary = if (dark) Color(0xDDEEF2F8) else Color(0xFF666872)
    val divider = if (dark) Color(0x35FFFFFF) else Color(0xFFD9DAE0)
    val dockPrefs = remember(context) { context.getSharedPreferences("wippix_settings", Context.MODE_PRIVATE) }
    var iconSize by remember { mutableFloatStateOf(dockPrefs.getFloat("dock_icon_size", 55f).coerceIn(42f, 58f)) }
    var spacing by remember { mutableFloatStateOf(dockPrefs.getFloat("dock_spacing", 5f).coerceIn(0f, 10f)) }
    var opacity by remember { mutableFloatStateOf(dockPrefs.getFloat("dock_opacity", 0.92f).coerceIn(0.55f, 1f)) }
    var corner by remember { mutableFloatStateOf(dockPrefs.getFloat("dock_corner", 34f).coerceIn(22f, 40f)) }
    fun saveDock(key: String, value: Float) { dockPrefs.edit().putFloat(key, value).apply() }
    Column(
        Modifier.fillMaxSize().background(if (dark) Color(0xFF101216) else Color(0xFFF2F2F7)).statusBarsPadding().navigationBarsPadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 21.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IOSCircleButton(Icons.Default.ChevronLeft, "Back", onBack)
            Spacer(Modifier.width(13.dp))
            Column {
                Text("WIPPIX SETTINGS", color = secondary, fontSize = 9.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Text("Dock & Apps", color = primary, fontSize = 27.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = (-1).sp)
            }
        }
        Text("Tune the Liquid Glass dock, then choose up to four apps. Your changes save instantly.",
            color = secondary, fontSize = 13.sp, lineHeight = 19.sp)
        val dockSliderColors = androidx.compose.material3.SliderDefaults.colors(
            thumbColor = Color.White,
            activeTrackColor = Color(0xFF007AFF),
            inactiveTrackColor = if (dark) Color(0x38FFFFFF) else Color(0x28000000)
        )
        IOSSettingsGroup {
            Column(Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 13.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("DOCK APPEARANCE", color = secondary, fontSize = 10.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Icon size", color = primary, fontSize = 13.sp)
                    Text("${iconSize.toInt()} dp", color = secondary, fontSize = 12.sp)
                }
                IOS27LiquidSlider(value = iconSize, onValueChange = { iconSize = it; saveDock("dock_icon_size", it) },
                    valueRange = 42f..58f, accentColor = Color(0xFF0A84FF))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Icon spacing", color = primary, fontSize = 13.sp)
                    Text("${spacing.toInt()} dp", color = secondary, fontSize = 12.sp)
                }
                IOS27LiquidSlider(value = spacing, onValueChange = { spacing = it; saveDock("dock_spacing", it) },
                    valueRange = 0f..10f, accentColor = Color(0xFF0A84FF))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Glass opacity", color = primary, fontSize = 13.sp)
                    Text("${(opacity * 100).toInt()}%", color = secondary, fontSize = 12.sp)
                }
                IOS27LiquidSlider(value = opacity, onValueChange = { opacity = it; saveDock("dock_opacity", it) },
                    valueRange = 0.55f..1f, accentColor = Color(0xFF0A84FF))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Corner roundness", color = primary, fontSize = 13.sp)
                    Text("${corner.toInt()} dp", color = secondary, fontSize = 12.sp)
                }
                IOS27LiquidSlider(value = corner, onValueChange = { corner = it; saveDock("dock_corner", it) },
                    valueRange = 22f..40f, accentColor = Color(0xFF0A84FF))
                Box(Modifier.fillMaxWidth().height(66.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.fillMaxWidth().height(58.dp).graphicsLayer { alpha = opacity }) {
                        LiquidGlassPanel(Modifier.fillMaxSize(), RoundedCornerShape(corner.dp), dockStyle = true) {
                            Row(Modifier.fillMaxSize().padding(horizontal = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(spacing.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically) {
                                repeat(4) {
                                    Box(Modifier.size((iconSize * 0.72f).dp).clip(RoundedCornerShape(12.dp))
                                        .background(Brush.linearGradient(listOf(Color(0x70FFFFFF), Color(0x25FFFFFF)))),
                                        contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Apps, contentDescription = null, tint = Color.White,
                                            modifier = Modifier.size((iconSize * 0.36f).dp))
                                    }
                                }
                            }
                        }
                    }
                }
                Text("Live appearance preview", color = secondary, fontSize = 10.sp)
            }
        }
        Text("${selectedPackages.size} OF 4 SELECTED", color = secondary,
            fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        IOSSettingsGroup {
            apps.forEachIndexed { index, app ->
                if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(divider))
                Row(Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Image(bitmap = app.icon, contentDescription = app.label, modifier = Modifier.size(39.dp),
                        colorFilter = wippixIconColorFilter(LocalWippixIconAppearance.current))
                    Text(app.label, color = primary, fontSize = 13.sp,
                        modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    IOSSettingsSwitch(
                        checked = app.packageName in selectedPackages,
                        onCheckedChange = { checked ->
                            val updated = if (checked) {
                                if (selectedPackages.size < 4) selectedPackages + app.packageName else selectedPackages
                            } else selectedPackages.filterNot { it == app.packageName }
                            onSelectionChanged(updated)
                        },
                        enabled = app.packageName in selectedPackages || selectedPackages.size < 4
                    )
                }
            }
        }
        Text("Your selection is saved automatically. You can change it whenever you like.",
            color = Color(0xDDEEF2F8), fontSize = 11.sp, lineHeight = 16.sp)
    }
}

private data class IslandPresetOption(
    val id: String,
    val title: String,
    val subtitle: String,
    val w: Float,
    val h: Float,
    val expW: Float,
    val expH: Float,
    val yDp: Float?
)

@Composable
private fun DynamicIslandSettingsScreen(
    enabled: Boolean, islandWidthDp: Float, islandHeightDp: Float,
    islandExpandedWidthDp: Float, islandExpandedHeightDp: Float,
    islandOffsetXDp: Float, islandOffsetYDp: Float,
    onEnabledChange: (Boolean) -> Unit, onSizeChange: (Float, Float) -> Unit,
    onExpandedSizeChange: (Float, Float) -> Unit,
    onPositionChange: (Float, Float) -> Unit, onBack: () -> Unit
) {
    val context = LocalContext.current
    val dark = LocalWippixSettingsDark.current
    val primary = if (dark) Color.White else Color(0xFF17181C)
    val secondary = if (dark) Color(0xDDEEF2F8) else Color(0xFF666872)
    val islandPrefs = remember(context) { context.getSharedPreferences("wippix_settings", Context.MODE_PRIVATE) }
    var selectedPreset by remember {
        mutableStateOf(
            islandPrefs.getString("dynamic_island_preset", WippixIslandOverlayService.PRESET_IPHONE_18_PRO)
                .orEmpty().ifBlank { WippixIslandOverlayService.PRESET_IPHONE_18_PRO }
        )
    }
    var autoDetectStatus by remember { mutableStateOf("") }
    var previewExpandedWidth by remember(islandExpandedWidthDp) { mutableFloatStateOf(islandExpandedWidthDp) }
    var previewExpandedHeight by remember(islandExpandedHeightDp) { mutableFloatStateOf(islandExpandedHeightDp) }
    var previewActive by remember { mutableStateOf(false) }
    val liveX by androidx.compose.animation.core.animateDpAsState(islandOffsetXDp.dp, tween(90), label = "island-live-x")
    val liveY by androidx.compose.animation.core.animateDpAsState(islandOffsetYDp.dp, tween(90), label = "island-live-y")

    fun applyPreset(presetId: String, w: Float, h: Float, expW: Float, expH: Float, yDp: Float? = null) {
        selectedPreset = presetId
        islandPrefs.edit().putString("dynamic_island_preset", presetId).apply()
        onSizeChange(w, h)
        previewExpandedWidth = expW
        previewExpandedHeight = expH
        onExpandedSizeChange(expW, expH)
        if (yDp != null) onPositionChange(islandOffsetXDp, yDp)
        context.sendBroadcast(Intent(WippixIslandOverlayService.ACTION_SETTINGS_UPDATED).setPackage(context.packageName))
    }

    fun autoDetectFrontCamera() {
        val activity = context as? ComponentActivity
        val metrics = context.resources.displayMetrics
        val density = metrics.density.coerceAtLeast(1f)
        val screenW = metrics.widthPixels.toFloat().coerceAtLeast(1f)
        val screenH = metrics.heightPixels.toFloat().coerceAtLeast(1f)
        val cutout = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            activity?.window?.decorView?.rootWindowInsets?.displayCutout
        } else null
        val topCutoutRect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            cutout?.boundingRects?.firstOrNull { it.top < screenH * 0.25f && it.width() > 0 && it.height() > 0 }
        } else null

        if (topCutoutRect != null) {
            val centerXPx = topCutoutRect.exactCenterX()
            val centerYPx = topCutoutRect.exactCenterY()
            val targetX = ((centerXPx - screenW / 2f) / density).coerceIn(-100f, 100f)
            val targetY = if (selectedPreset == WippixIslandOverlayService.PRESET_IPHONE_13_NOTCH) {
                0f
            } else {
                ((centerYPx / density) - (islandHeightDp / 2f)).coerceIn(-48f, 100f)
            }
            onPositionChange(targetX, targetY)
            autoDetectStatus = "Locked to front camera (X: ${targetX.toInt()}dp, Y: ${targetY.toInt()}dp)"
        } else {
            val fallbackY = if (selectedPreset == WippixIslandOverlayService.PRESET_IPHONE_13_NOTCH) 0f else 8f
            onPositionChange(0f, fallbackY)
            autoDetectStatus = "No hardware cutout reported — centered at top (0dp, ${fallbackY.toInt()}dp)"
        }
        context.sendBroadcast(Intent(WippixIslandOverlayService.ACTION_SETTINGS_UPDATED).setPackage(context.packageName))
    }

    // Sticky top Live Preview + scrollable controls below so you ALWAYS watch the pill resize/move LIVE!
    Column(
        Modifier
            .fillMaxSize()
            .background(if (dark) Color(0x6E0B0F18) else Color(0x78EEF2F8))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 21.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            IOSCircleButton(Icons.Default.ChevronLeft, "Back", onBack)
            Spacer(Modifier.width(13.dp))
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text("WIPPIX SETTINGS", color = secondary, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Text("Dynamic Island", color = primary, fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp)
            }
        }
        // Compact Live Readout Bar — the ONE real Dynamic Island at the top of your screen
        // updates live as you drag (no duplicate preview pill!).
        IOSSettingsGroup {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("LIVE TOP ISLAND", color = secondary, fontSize = 9.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                    Text("${islandWidthDp.toInt()} × ${islandHeightDp.toInt()} dp · X:${islandOffsetXDp.toInt()} Y:${islandOffsetYDp.toInt()}",
                        color = primary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                val sysOverlayOn = remember(context, enabled) {
                    runCatching {
                        Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
                            .orEmpty().contains("WippixIslandOverlayService", ignoreCase = true)
                    }.getOrDefault(false)
                }
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(if (enabled && sysOverlayOn) Color(0x2834C759) else if (enabled) Color(0x28FF9F0A) else Color(0x24FF3B30))
                        .clickable {
                            if (!sysOverlayOn) {
                                runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        when {
                            !enabled -> "Off"
                            sysOverlayOn -> "Everywhere · Active"
                            else -> "Tap to Enable Everywhere"
                        },
                        color = when {
                            !enabled -> Color(0xFFFF3B30)
                            sysOverlayOn -> Color(0xFF34C759)
                            else -> Color(0xFFFF9F0A)
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            IOSSettingsGroup {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Auto-Detect Front Camera Button
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF007AFF))
                        .clickable { autoDetectFrontCamera() }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Default.CenterFocusStrong, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Auto-Detect Front Camera", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                if (autoDetectStatus.isNotBlank()) {
                    Text(autoDetectStatus, color = Color(0xFF34C759), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        // iPhone 18 Pro / Classic / iPhone 13 Notch Presets
        IOSSettingsGroup {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("STYLE PRESETS", color = secondary, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                listOf(
                    IslandPresetOption(
                        WippixIslandOverlayService.PRESET_IPHONE_18_PRO,
                        "iPhone 18 Pro (Default)",
                        "Sleek smaller capsule · 96 × 30 dp",
                        96f, 30f, 332f, 88f, null
                    ),
                    IslandPresetOption(
                        WippixIslandOverlayService.PRESET_IPHONE_CLASSIC,
                        "iPhone 14–17 Pro",
                        "Classic wider Dynamic Island · 124 × 36 dp",
                        124f, 36f, 344f, 96f, null
                    ),
                    IslandPresetOption(
                        WippixIslandOverlayService.PRESET_IPHONE_13_NOTCH,
                        "iPhone 13 Notch",
                        "Top-attached classic notch · 154 × 32 dp",
                        154f, 32f, 340f, 92f, 0f
                    )
                ).forEachIndexed { idx, opt ->
                    if (idx > 0) Box(Modifier.fillMaxWidth().height(0.5.dp).background(if (dark) Color(0x28FFFFFF) else Color(0xFFD9DAE0)))
                    val isSelected = selectedPreset == opt.id
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { applyPreset(opt.id, opt.w, opt.h, opt.expW, opt.expH, opt.yDp) }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(opt.title, color = primary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(opt.subtitle, color = secondary, fontSize = 11.sp)
                        }
                        if (isSelected) {
                            Icon(Icons.Default.CheckCircle, contentDescription = "Selected", tint = Color(0xFF007AFF), modifier = Modifier.size(21.dp))
                        }
                    }
                }
            }
        }
        IOSSettingsGroup {
            Row(Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Enable Dynamic Island", color = primary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("One saved design across Wippix, other apps and supported system screens.", color = secondary, fontSize = 11.sp, lineHeight = 15.sp)
                }
                IOSSettingsSwitch(checked = enabled, onCheckedChange = onEnabledChange)
            }
        }
        val iosSliderColors = androidx.compose.material3.SliderDefaults.colors(
            thumbColor = Color.White,
            activeTrackColor = Color(0xFF007AFF),
            inactiveTrackColor = if (dark) Color(0x38FFFFFF) else Color(0x28000000)
        )
        IOSSettingsGroup {
            Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Width", color = primary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text("${islandWidthDp.toInt()} dp", color = secondary, fontSize = 12.sp)
                }
                IOS27LiquidSlider(value = islandWidthDp.coerceIn(72f, 180f), onValueChange = { onSizeChange(it, islandHeightDp) }, valueRange = 72f..180f, accentColor = Color(0xFF0A84FF))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Height", color = primary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text("${islandHeightDp.toInt()} dp", color = secondary, fontSize = 12.sp)
                }
                IOS27LiquidSlider(value = islandHeightDp.coerceIn(24f, 46f), onValueChange = { onSizeChange(islandWidthDp, it) }, valueRange = 24f..46f, accentColor = Color(0xFF0A84FF))
                Text("Stretched width · preview", color = primary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Expanded width", color = secondary, fontSize = 11.sp)
                    Text("${previewExpandedWidth.toInt()} dp", color = secondary, fontSize = 11.sp)
                }
                IOS27LiquidSlider(
                    value = previewExpandedWidth,
                    onValueChange = { previewExpandedWidth = it },
                    onValueChangeFinished = { onExpandedSizeChange(previewExpandedWidth, previewExpandedHeight) },
                    valueRange = 218f..420f,
                    accentColor = Color(0xFF0A84FF)
                )
                Text("Stretched height · preview", color = primary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Expanded height", color = secondary, fontSize = 11.sp)
                    Text("${previewExpandedHeight.toInt()} dp", color = secondary, fontSize = 11.sp)
                }
                IOS27LiquidSlider(
                    value = previewExpandedHeight,
                    onValueChange = { previewExpandedHeight = it },
                    onValueChangeFinished = { onExpandedSizeChange(previewExpandedWidth, previewExpandedHeight) },
                    valueRange = 48f..140f,
                    accentColor = Color(0xFF0A84FF)
                )
                Text("The live Dynamic Island at the top of your screen updates in real time as you drag.",
                    color = secondary, fontSize = 11.sp, lineHeight = 16.sp)
                Text("Position · horizontal", color = primary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                IOS27LiquidSlider(value = islandOffsetXDp, onValueChange = { onPositionChange(it, islandOffsetYDp) }, valueRange = -100f..100f, accentColor = Color(0xFF0A84FF))
                Text("Position · vertical", color = primary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                IOS27LiquidSlider(value = islandOffsetYDp, onValueChange = { onPositionChange(islandOffsetXDp, it) }, valueRange = -48f..100f, accentColor = Color(0xFF0A84FF))
                Text("Move it above the screen edge to centre the capsule over your front camera, or lower it as needed.",
                    color = secondary, fontSize = 11.sp, lineHeight = 16.sp)
            }
        }
        IOSSettingsGroup {
            Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("ACTIVITIES", color = primary, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                Text("Allow notification access to show supported notification and media activity inside the black Dynamic Island while Wippix is open. Notification content stays on this device.",
                    color = secondary, fontSize = 12.sp, lineHeight = 18.sp)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF0A84FF))
                    .clickable {
                        runCatching {
                            runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        }
                    }.padding(horizontal = 13.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Icon(Icons.Default.NotificationsActive, contentDescription = null,
                        tint = Color.White, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Open Notification Access Settings", color = Color.White,
                        fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF252A35))
                    .clickable {
                        runCatching {
                            runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        }
                    }.padding(horizontal = 13.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Icon(Icons.Default.Layers, contentDescription = null,
                        tint = Color.White, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Enable Wippix Accessibility Overlay", color = Color.White,
                        fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Text("Enable this accessibility service to keep the same island above apps and on supported lock-screen and system surfaces. Wippix does not read screen content.",
                    color = secondary, fontSize = 10.sp, lineHeight = 15.sp)
            }
        }
        }
    }
}

@Composable
private fun DynamicIslandPill(
    widthDp: Float = 96f,
    heightDp: Float = 30f,
    modifier: Modifier = Modifier,
    activityTitle: String = "",
    activityText: String = "",
    expandedWidthDp: Float = 332f,
    expandedHeightDp: Float = 88f,
    isNotchPreset: Boolean = false
) {
    val active = activityTitle.isNotBlank()
    val displayWidth by androidx.compose.animation.core.animateDpAsState(
        if (active) expandedWidthDp.dp else widthDp.dp,
        WippixSprings.sheet(), label = "island-width"
    )
    val displayHeight by androidx.compose.animation.core.animateDpAsState(
        if (active) expandedHeightDp.dp else heightDp.dp,
        WippixSprings.sheet(), label = "island-height"
    )
    val shape = if (isNotchPreset && !active) {
        RoundedCornerShape(topStart = 0.dp, topEnd = 0.dp, bottomStart = 20.dp, bottomEnd = 20.dp)
    } else {
        RoundedCornerShape(50)
    }
    Box(
        modifier.width(displayWidth).height(displayHeight)
            .animateContentSize(tween(300, easing = FastOutSlowInEasing))
             .shadow(8.dp, shape).clip(shape)
            .background(
                Brush.verticalGradient(listOf(Color(0xFF111216), Color.Black, Color(0xFF08090C))),
                shape
            )
            .border(1.dp, Color(0xFF303238), shape)
    ) {
        Box(Modifier.fillMaxSize().border(0.7.dp, Color(0x18FFFFFF), shape))
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(Color(0x18FFFFFF), Color.Transparent, Color(0x0CFFFFFF))
                ),
                shape
            )
        )
        Box(
            Modifier.align(Alignment.TopCenter).padding(top = 1.dp)
                .fillMaxWidth(0.56f).height(1.dp)
                .background(
                    Brush.horizontalGradient(listOf(Color.Transparent, Color(0x48FFFFFF), Color.Transparent)),
                    CircleShape
                )
        )
        if (active) {
            Row(
                Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(Modifier.size(29.dp).clip(RoundedCornerShape(9.dp))
                    .background(Color(0xFF25272C)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.MusicNote, contentDescription = null,
                        tint = Color(0xFFE9EBF0), modifier = Modifier.size(16.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                    Text(activityTitle, color = Color.White, fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (activityText.isNotBlank()) Text(activityText, color = Color(0xFFB9BBC2),
                        fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFF70DFA2)))
            }
        }
    }
}

@Composable
internal fun IOSSettingsSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {
    val thumbOffset by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (checked) 20.dp else 2.dp,
        animationSpec = tween(180),
        label = "ios-settings-switch"
    )
    Box(
        Modifier.size(width = 52.dp, height = 32.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .clip(CircleShape)
            .background(if (checked) Color(0xFF34C759) else if (LocalWippixSettingsDark.current) Color(0xFF555A64) else Color(0xFFE2E3E8))
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(2.dp)
    ) {
        Box(
            Modifier.align(Alignment.CenterStart)
                .offset(x = thumbOffset)
                .size(28.dp)
                .clip(CircleShape)
                .background(Color.White)
                .border(0.5.dp, Color(0x22000000), CircleShape)
        )
    }
}

@Composable
private fun IOSSettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    // Cohesive iOS 27 Liquid Glass card: frosted translucent fill + luminous specular bevel rim
    val dark = LocalWippixSettingsDark.current
    val shape = RoundedCornerShape(24.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    if (dark) listOf(Color(0x781A2232), Color(0x66121722))
                    else listOf(Color(0xCCFFFFFF), Color(0xB3F4F7FC))
                )
            )
            .border(
                width = 0.85.dp,
                brush = Brush.verticalGradient(
                    0f to Color.White.copy(alpha = if (dark) 0.42f else 0.96f),
                    0.45f to if (dark) Color(0x22FFFFFF) else Color(0x1C000000),
                    1f to Color.White.copy(alpha = if (dark) 0.28f else 0.78f)
                ),
                shape = shape
            )
    ) {
        Column(Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
private fun DesktopLiquidGlassSample(wallpaper: ImageBitmap?) {
    CompositionLocalProvider(LocalWippixWallpaper provides wallpaper) {
        LiquidGlassPanel(
            modifier = Modifier.size(88.dp),
            shape = RoundedCornerShape(23.dp),
            dockStyle = true,
            cornerRadiusDp = 23f
        ) {
            Box(Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun IOSPermissionRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    detail: String,
    granted: Boolean,
    onClick: () -> Unit
) {
    val dark = LocalWippixSettingsDark.current
    val primary = if (dark) Color.White else Color(0xFF17181C)
    val secondary = if (dark) Color(0xDDEEF2F8) else Color(0xFF666872)
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        Box(
            Modifier.size(31.dp).clip(RoundedCornerShape(8.dp)).background(tint),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = primary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(detail, color = secondary, fontSize = 10.sp, lineHeight = 14.sp)
        }
        Text(
            if (granted) "Allowed" else "Set up",
            color = if (granted) Color(0xFF30A46C) else Color(0xFF1677F8),
            fontSize = 10.sp, fontWeight = FontWeight.SemiBold
        )
        Icon(Icons.Default.ChevronRight, contentDescription = null,
            tint = secondary, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun IOSSettingsRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    onClick: (() -> Unit)? = null
) {
    val dark = LocalWippixSettingsDark.current
    val primary = if (dark) Color.White else Color(0xFF17181C)
    val secondary = if (dark) Color(0xDDEEF2F8) else Color(0xFF666872)
    val rowModifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Row(Modifier.fillMaxWidth().then(rowModifier).padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(31.dp).clip(RoundedCornerShape(8.dp)).background(tint), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = primary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = secondary, fontSize = 11.sp)
        }
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = secondary, modifier = Modifier.size(17.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppLibrary(
    apps: List<LauncherApp>,
    onLaunch: (String) -> Unit,
    protectedAppPackages: Set<String>,
    onAppProtectionChanged: (String, Boolean) -> Unit,
    onAppInfo: (String) -> Unit,
    onOpenSettings: () -> Unit = {},
    onClose: () -> Unit
) {
    val context = LocalContext.current
    // App Library floats directly over the blurred wallpaper — always use crisp white text like iOS 27!
    val libraryPrimary = Color.White
    val librarySecondary = Color(0xD8FFFFFF)
    val libraryMuted = Color(0xA6FFFFFF)
    val prefs = remember { context.getSharedPreferences("wippix_app_library", android.content.Context.MODE_PRIVATE) }
    var installTimes by remember { mutableStateOf(emptyMap<String, Long>()) }
    LaunchedEffect(apps) {
        installTimes = withContext(Dispatchers.IO) {
            apps.associate { app ->
                app.packageName to runCatching {
                    context.packageManager.getPackageInfo(app.packageName, 0).firstInstallTime
                }.getOrDefault(0L)
            }
        }
    }
    val recentlyAdded = remember(apps, installTimes) {
        apps.sortedByDescending { installTimes[it.packageName] ?: 0L }.take(4)
    }
    val reduceMotion = LocalWippixReduceMotion.current
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var selectedApp by remember { mutableStateOf<LauncherApp?>(null) }
    var launchHistory by remember {
        mutableStateOf(runCatching {
            val saved = org.json.JSONObject(prefs.getString("launch_history", "{}"))
            saved.keys().asSequence().associateWith { key ->
                val item = saved.optJSONObject(key) ?: org.json.JSONObject()
                item.optLong("count", 0L) to item.optLong("last", 0L)
            }
        }.getOrDefault(emptyMap()))
    }

    fun categoryFor(app: LauncherApp): String {
        when (app.category) {
            android.content.pm.ApplicationInfo.CATEGORY_GAME -> return "Games"
            android.content.pm.ApplicationInfo.CATEGORY_AUDIO,
            android.content.pm.ApplicationInfo.CATEGORY_VIDEO -> return "Entertainment"
            android.content.pm.ApplicationInfo.CATEGORY_IMAGE -> return "Creativity"
            android.content.pm.ApplicationInfo.CATEGORY_SOCIAL -> return "Social"
            android.content.pm.ApplicationInfo.CATEGORY_MAPS -> return "Travel"
            android.content.pm.ApplicationInfo.CATEGORY_PRODUCTIVITY -> return "Productivity & Finance"
            android.content.pm.ApplicationInfo.CATEGORY_NEWS -> return "Information & Reading"
        }
        val key = (app.packageName + " " + app.label).lowercase(Locale.ROOT)
        return when {
            listOf("whatsapp", "telegram", "messenger", "discord", "instagram", "facebook", "snapchat", "signal", "tiktok", "reddit", "skype", "viber", "wechat").any { it in key } -> "Social"
            listOf("youtube", "spotify", "music", "video", "netflix", "player", "podcast", "twitch", "soundcloud").any { it in key } -> "Entertainment"
            listOf("camera", "gallery", "photos", "photo", "editor", "design", "paint", "draw").any { it in key } -> "Creativity"
            listOf("game", "games", "minecraft", "roblox", "playgames", "pubg", "clash", "asphalt", "steam", "xbox").any { it in key } -> "Games"
            listOf("maps", "navigation", "waze", "travel", "uber", "bolt", "booking").any { it in key } -> "Travel"
            listOf("bank", "wallet", "finance", "payment", "pay", "word", "excel", "drive", "notion", "keep", "todo", "tasks", "office", "docs").any { it in key } -> "Productivity & Finance"
            listOf("translate", "news", "reader", "books", "weather", "dictionary", "wiki").any { it in key } -> "Information & Reading"
            listOf("settings", "calculator", "clock", "calendar", "files", "filemanager", "browser", "chrome", "mail", "gmail", "phone", "contacts", "messages").any { it in key } -> "Utilities"
            else -> "Other"
        }
    }

    fun launchApp(packageName: String) {
        val oldStats = launchHistory[packageName]
        val next = launchHistory + (packageName to ((oldStats?.first ?: 0L) + 1L to System.currentTimeMillis()))
        launchHistory = next
        val json = org.json.JSONObject()
        next.forEach { (pkg, stats) -> json.put(pkg, org.json.JSONObject().put("count", stats.first).put("last", stats.second)) }
        prefs.edit().putString("launch_history", json.toString()).apply()
        onLaunch(packageName)
    }

    val searchQuery = query.trim()
    val suggestions = remember(apps, launchHistory) {
        val essentials = listOf("phone", "camera", "messages", "settings", "chrome", "clock", "calendar")
        apps.sortedByDescending { app ->
            val key = (app.packageName + " " + app.label).lowercase(Locale.ROOT)
            val stats = launchHistory[app.packageName]
            val recent = stats?.second?.let { timestamp ->
                (1.0 - ((System.currentTimeMillis() - timestamp).coerceAtLeast(0L) / 604800000.0)).coerceIn(0.0, 1.0)
            } ?: 0.0
            (stats?.first ?: 0L) * 2.0 + recent * 8.0 + if (essentials.any { it in key }) 2.5 else 0.0
        }.take(4)
    }
    val categories = remember(apps, suggestions, recentlyAdded) {
        listOf("Suggestions", "Recently Added", "Utilities", "Productivity & Finance", "Social", "Creativity", "Entertainment", "Information & Reading", "Travel", "Games", "Other").mapNotNull { category ->
            val entries = when (category) { "Suggestions" -> suggestions; "Recently Added" -> recentlyAdded; else -> apps.filter { categoryFor(it) == category } }
            if (entries.isEmpty()) null else category to entries
        }
    }
    val categoryTiles = remember(categories) { categories.filterNot { it.first == "Suggestions" } }
    val visibleApps = remember(apps, searchQuery, selectedCategory, suggestions, recentlyAdded, launchHistory) {
        apps.filter { app ->
            (searchQuery.isBlank() || app.label.contains(searchQuery, ignoreCase = true) || app.packageName.contains(searchQuery, ignoreCase = true)) &&
                (selectedCategory == null || when (selectedCategory) { "Suggestions" -> app in suggestions; "Recently Added" -> app in recentlyAdded; else -> categoryFor(app) == selectedCategory })
        }.let { matches ->
            if (searchQuery.isNotBlank()) matches.sortedBy { it.label.lowercase(Locale.ROOT) }
            else matches.sortedByDescending { launchHistory[it.packageName]?.second ?: 0L }
        }
    }
    val showingGrid = searchQuery.isNotBlank() || selectedCategory != null
    val screenKey = selectedCategory ?: if (searchQuery.isNotBlank()) "Search" else "Library"

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 13.dp, bottom = 15.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(if (selectedCategory != null && searchQuery.isBlank()) selectedCategory!! else if (searchQuery.isNotBlank()) "Search Results" else "App Library",
                    color = libraryPrimary, fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1.1).sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (selectedCategory != null || searchQuery.isNotBlank()) {
                    LiquidGlassPanel(
                        modifier = Modifier.size(38.dp).clickable { selectedCategory = null; query = "" },
                        shape = CircleShape,
                        dockStyle = true,
                        cornerRadiusDp = 19f,
                        tintOverride = Color(0xFF1A1E28),
                        tintAlphaOverride = 0.44f
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.ChevronLeft, "Back to App Library", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                }
                LiquidGlassPanel(
                    modifier = Modifier.size(38.dp).clickable(onClick = onOpenSettings),
                    shape = CircleShape,
                    dockStyle = true,
                    cornerRadiusDp = 19f,
                    tintOverride = Color(0xFF1A1E28),
                    tintAlphaOverride = 0.44f
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Settings, "Wippix Settings", tint = Color.White, modifier = Modifier.size(19.dp))
                    }
                }
                LiquidGlassPanel(
                    modifier = Modifier.size(38.dp).clickable(onClick = onClose),
                    shape = CircleShape,
                    dockStyle = true,
                    cornerRadiusDp = 19f,
                    tintOverride = Color(0xFF1A1E28),
                    tintAlphaOverride = 0.44f
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Close, "Close App Library", tint = Color.White, modifier = Modifier.size(19.dp))
                    }
                }
            }
        }
        LiquidGlassPanel(Modifier.fillMaxWidth().height(52.dp), RoundedCornerShape(20.dp), dockStyle = true) {
            Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Icon(Icons.Default.Search, contentDescription = null, tint = libraryMuted, modifier = Modifier.size(18.dp))
                BasicTextField(value = query, onValueChange = { query = it; if (it.isNotBlank()) selectedCategory = null }, modifier = Modifier.weight(1f), singleLine = true,
                    textStyle = TextStyle(color = libraryPrimary, fontSize = 14.sp),
                    cursorBrush = SolidColor(Color(0xFF1677F8)), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    decorationBox = { inner -> if (query.isEmpty()) Text("App Library", color = libraryMuted, fontSize = 14.sp); inner() })
                if (query.isNotEmpty()) Icon(Icons.Default.Close, contentDescription = "Clear search", tint = libraryMuted, modifier = Modifier.size(18.dp).clickable { query = "" })
            }
        }
        AnimatedContent(targetState = screenKey, modifier = Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = {
                if (reduceMotion) {
                    fadeIn(tween(110)) togetherWith fadeOut(tween(90))
                } else {
                    (fadeIn(tween(190, easing = FastOutSlowInEasing)) + slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { it / 14 } + scaleIn(initialScale = 0.985f, animationSpec = tween(240)))
                        .togetherWith(fadeOut(tween(120)) + slideOutHorizontally(tween(160)) { -it / 24 })
                }
            }, label = "app-library-navigation") {
            if (!showingGrid) {
                Column(Modifier.fillMaxSize()) {
                    if (suggestions.isNotEmpty()) {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 15.dp, bottom = 8.dp)
                                .clickable { selectedCategory = "Suggestions" },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("SUGGESTIONS", color = librarySecondary, fontSize = 10.sp,
                                fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("SEE ALL", color = libraryMuted, fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp)
                                Icon(Icons.Default.ChevronRight, contentDescription = null,
                                    tint = libraryMuted, modifier = Modifier.size(14.dp))
                            }
                        }
                        LiquidGlassPanel(
                            Modifier.fillMaxWidth().height(106.dp),
                            RoundedCornerShape(24.dp),
                            dockStyle = true
                        ) {
                            Row(
                                Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                suggestions.forEach { app ->
                                    Column(
                                        Modifier.weight(1f).fillMaxHeight()
                                            .clickable { launchApp(app.packageName) },
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        IOS27AppIconTile(
                                            bitmap = app.icon,
                                            packageName = app.packageName,
                                            label = app.label,
                                            size = 48.dp,
                                            appearance = LocalWippixIconAppearance.current
                                        )
                                        Spacer(Modifier.height(5.dp))
                                        Text(app.label, color = libraryPrimary, fontSize = 9.sp,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center)
                                    }
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 17.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("CATEGORIES", color = librarySecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp)
                        Text(apps.size.toString() + " APPS", color = libraryMuted, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(top = 5.dp, bottom = 22.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(17.dp)
                    ) {
                        items(categoryTiles, key = { it.first }, contentType = { "app-library-category" }) { (category, categoryApps) ->
                            val tileShape = RoundedCornerShape(25.dp)
                            Box(
                                Modifier.fillMaxWidth().height(158.dp)
                                    .clip(tileShape)
                                    .clickable { selectedCategory = category }
                            ) {
                                LiquidGlassPanel(Modifier.fillMaxSize(), tileShape, dockStyle = true) {
                                    Column(
                                        Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            Modifier.fillMaxWidth().clickable { selectedCategory = category },
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(category, color = libraryPrimary, fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold, maxLines = 1,
                                                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                        }
                                        categoryApps.take(4).chunked(2).forEach { rowApps ->
                                            Row(
                                                Modifier.weight(1f).fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceEvenly,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                rowApps.forEach { app ->
                                                    Box(
                                                        Modifier.weight(1f).fillMaxHeight()
                                                            .clickable { launchApp(app.packageName) },
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        IOS27AppIconTile(
                                                            bitmap = app.icon,
                                                            packageName = app.packageName,
                                                            label = app.label,
                                                            size = 44.dp,
                                                            appearance = LocalWippixIconAppearance.current
                                                        )
                                                    }
                                                }
                                                if (rowApps.size == 1) Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (visibleApps.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Icon(Icons.Default.Apps, contentDescription = null, tint = libraryMuted, modifier = Modifier.size(30.dp))
                        Text(if (apps.isEmpty()) "Finding your apps…" else if (searchQuery.isNotBlank()) "No apps match “" + searchQuery + "”" else "No apps in this category", color = libraryPrimary, fontSize = 14.sp, textAlign = TextAlign.Center)
                    }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (searchQuery.isNotBlank()) "INSTANT RESULTS" else "APPLICATIONS", color = librarySecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
                    }
                    LazyVerticalGrid(columns = GridCells.Adaptive(70.dp), modifier = Modifier.weight(1f), contentPadding = PaddingValues(top = 8.dp, bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        items(visibleApps, key = { it.packageName }, contentType = { "library-app" }) { app ->
                            Column(
                                Modifier.fillMaxWidth().combinedClickable(
                                    onClick = { launchApp(app.packageName) },
                                    onLongClick = { selectedApp = app }
                                ).padding(vertical = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                IOS27AppIconTile(
                                    bitmap = app.icon,
                                    packageName = app.packageName,
                                    label = app.label,
                                    size = 54.dp,
                                    appearance = LocalWippixIconAppearance.current
                                )
                                Text(app.label, color = libraryPrimary, fontSize = 10.sp, lineHeight = 12.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                                    style = TextStyle(shadow = Shadow(
                                        Color(0x99000000),
                                        Offset(0f, 1f), 3f
                                    )))
                            }
                        }
                    }
                }
            }
        }
        SwipeHandle(onSwipeUp = {}, onSwipeDown = onClose)
    }
    selectedApp?.let { app ->
        Dialog(onDismissRequest = { selectedApp = null }) {
            LiquidGlassPanel(Modifier.fillMaxWidth(), RoundedCornerShape(25.dp), dockStyle = true) {
                Column(
                    Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        WippixIconFinish(app.icon, app.label, 44.dp, 10.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(app.label, color = libraryPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            Text("App Library actions", color = librarySecondary, fontSize = 11.sp)
                        }
                        IOSCircleButton(Icons.Default.Close, "Close app actions") { selectedApp = null }
                    }
                    HomeAppAction(Icons.Default.PlayArrow, "Open", libraryPrimary) {
                        selectedApp = null
                        launchApp(app.packageName)
                    }
                    HomeAppAction(Icons.Default.Info, "App info", libraryPrimary) {
                        selectedApp = null
                        onAppInfo(app.packageName)
                    }
                    HomeAppAction(
                        Icons.Default.Fingerprint,
                        if (app.packageName in protectedAppPackages) "Turn Off App Authentication"
                        else "Require Authentication",
                        if (app.packageName in protectedAppPackages) Color(0xFFFFB4AB) else libraryPrimary
                    ) {
                        onAppProtectionChanged(app.packageName, app.packageName !in protectedAppPackages)
                        selectedApp = null
                    }
                }
            }
        }
    }
}
private data class SpotlightContact(val id: Long, val key: String, val name: String)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SpotlightSearchScreen(
    apps: List<LauncherApp>, onLaunch: (String) -> Unit, onAppInfo: (String) -> Unit,
    onClose: () -> Unit, onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { delay(120); focusRequester.requestFocus(); keyboardController?.show() }
    var query by remember { mutableStateOf("") }
    var contactsAllowed by remember {
        mutableStateOf(androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED)
    }
    val permissionRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { contactsAllowed = it }
    var contacts by remember { mutableStateOf(emptyList<SpotlightContact>()) }
    val settings = remember {
        listOf(
            Triple("Wi-Fi", "Connections", Settings.ACTION_WIFI_SETTINGS),
            Triple("Bluetooth", "Connections", Settings.ACTION_BLUETOOTH_SETTINGS),
            Triple("Display", "Display & brightness", Settings.ACTION_DISPLAY_SETTINGS),
            Triple("Sound", "Sound & vibration", Settings.ACTION_SOUND_SETTINGS),
            Triple("Battery", "Battery settings", Intent.ACTION_POWER_USAGE_SUMMARY),
            Triple("Apps", "Installed apps", Settings.ACTION_APPLICATION_SETTINGS),
            Triple("System settings", "Android settings", Settings.ACTION_SETTINGS)
        )
    }
    val q = query.trim()
    val appResults = remember(apps, q) {
        if (q.isBlank()) emptyList() else apps.filter { it.label.contains(q, true) || it.packageName.contains(q, true) }
            .sortedBy { it.label.lowercase(Locale.ROOT) }.take(8)
    }
    val settingResults = remember(q) {
        if (q.isBlank()) emptyList() else settings.filter { it.first.contains(q, true) || it.second.contains(q, true) }
    }
    LaunchedEffect(q, contactsAllowed) {
        contacts = if (!contactsAllowed || q.length < 2) emptyList() else withContext(Dispatchers.IO) {
            runCatching {
                val result = mutableListOf<SpotlightContact>()
                val contactsUri = android.provider.ContactsContract.Contacts.CONTENT_URI
                val idColumn = android.provider.ContactsContract.Contacts._ID
                val lookupColumn = android.provider.ContactsContract.Contacts.LOOKUP_KEY
                val nameColumn = android.provider.ContactsContract.Contacts.DISPLAY_NAME
                context.contentResolver.query(contactsUri, arrayOf(idColumn, lookupColumn, nameColumn),
                    "$nameColumn LIKE ?", arrayOf("%$q%"), "$nameColumn COLLATE NOCASE ASC")?.use { cursor ->
                    val id = cursor.getColumnIndexOrThrow(idColumn)
                    val key = cursor.getColumnIndexOrThrow(lookupColumn)
                    val name = cursor.getColumnIndexOrThrow(nameColumn)
                    while (cursor.moveToNext() && result.size < 6) result += SpotlightContact(cursor.getLong(id), cursor.getString(key).orEmpty(), cursor.getString(name).orEmpty())
                }
                result
            }.getOrDefault(emptyList())
        }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Search", color = Color.White, fontSize = 31.sp, fontWeight = FontWeight.Bold)
            IOSCircleButton(Icons.Default.Close, "Close Search", onClose)
        }
        LiquidGlassPanel(Modifier.fillMaxWidth().height(54.dp), RoundedCornerShape(19.dp)) {
            Row(Modifier.fillMaxSize().padding(horizontal = 15.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Default.Search, null, tint = Color.White, modifier = Modifier.size(20.dp))
                BasicTextField(query, { query = it }, Modifier.weight(1f).focusRequester(focusRequester), singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 16.sp), cursorBrush = SolidColor(Color.White),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    decorationBox = { inner -> if (query.isEmpty()) Text("Apps, math (12*45), contacts…", color = Color(0xBFFFFFFF)); inner() })
                if (query.isNotEmpty()) Icon(Icons.Default.Close, "Clear", tint = Color.White, modifier = Modifier.clickable { query = "" })
            }
        }
        val mathResult = remember(q) {
            if (q.length < 3 || !q.any { it in "+-*/×÷" } || !q.any { it.isDigit() }) null
            else runCatching {
                val cleaned = q.replace(" ", "").replace('×', '*').replace('÷', '/')
                if (!cleaned.all { it.isDigit() || it in "+-*/.()" }) return@runCatching null
                val parser = object {
                    var pos = 0
                    fun parseExpr(): Double {
                        var x = parseTerm()
                        while (pos < cleaned.length) {
                            when (cleaned[pos]) {
                                '+' -> { pos++; x += parseTerm() }
                                '-' -> { pos++; x -= parseTerm() }
                                else -> break
                            }
                        }
                        return x
                    }
                    fun parseTerm(): Double {
                        var x = parseFactor()
                        while (pos < cleaned.length) {
                            when (cleaned[pos]) {
                                '*' -> { pos++; x *= parseFactor() }
                                '/' -> { pos++; val d = parseFactor(); if (d == 0.0) return Double.NaN; x /= d }
                                else -> break
                            }
                        }
                        return x
                    }
                    fun parseFactor(): Double {
                        if (pos < cleaned.length && cleaned[pos] == '+') { pos++; return parseFactor() }
                        if (pos < cleaned.length && cleaned[pos] == '-') { pos++; return -parseFactor() }
                        if (pos < cleaned.length && cleaned[pos] == '(') {
                            pos++
                            val x = parseExpr()
                            if (pos < cleaned.length && cleaned[pos] == ')') pos++
                            return x
                        }
                        val start = pos
                        while (pos < cleaned.length && (cleaned[pos].isDigit() || cleaned[pos] == '.')) pos++
                        if (start == pos) throw IllegalArgumentException("Invalid")
                        return cleaned.substring(start, pos).toDouble()
                    }
                }
                val v = parser.parseExpr()
                if (parser.pos != cleaned.length || v.isNaN() || v.isInfinite()) null
                else if (v == kotlin.math.floor(v) && kotlin.math.abs(v) < 1e12) v.toLong().toString()
                else String.format(Locale.US, "%.4f", v).trimEnd('0').trimEnd('.')
            }.getOrNull()
        }
        if (mathResult != null) {
            LiquidGlassPanel(Modifier.fillMaxWidth(), RoundedCornerShape(20.dp), dockStyle = true) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                            cm?.setPrimaryClip(android.content.ClipData.newPlainText("Calculator", mathResult))
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("CALCULATOR", color = Color(0xFFFF9F0A), fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                        Text("$q =", color = Color(0xCCFFFFFF), fontSize = 13.sp)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(mathResult, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        Text("Tap to copy", color = Color(0x99FFFFFF), fontSize = 10.sp)
                    }
                }
            }
        }
        if (q.isBlank()) {
            Text("SUGGESTED APPS", color = Color(0xBFFFFFFF), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
            val usage = remember { runCatching { val saved = org.json.JSONObject(context.getSharedPreferences("wippix_app_library", Context.MODE_PRIVATE).getString("launch_history", "{}")); saved.keys().asSequence().associateWith { saved.optJSONObject(it)?.optLong("last", 0L) ?: 0L } }.getOrDefault(emptyMap()) }
            val suggestedApps = remember(apps, usage) { apps.sortedByDescending { usage[it.packageName] ?: 0L }.take(4) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                suggestedApps.forEach { app ->
                    Column(Modifier.weight(1f).clickable { onLaunch(app.packageName) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        IOS27AppIconTile(
                            bitmap = app.icon,
                            packageName = app.packageName,
                            label = app.label,
                            size = 50.dp,
                            appearance = LocalWippixIconAppearance.current
                        )
                        Text(app.label, color = Color.White, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Text("QUICK SETTINGS", color = Color(0xBFFFFFFF), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
            LiquidGlassPanel(Modifier.fillMaxWidth(), RoundedCornerShape(18.dp)) {
                Column {
                    Row(
                        Modifier.fillMaxWidth().clickable(onClick = onOpenSettings).padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Wippix Settings & Updates", color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text("Launcher", color = Color(0xFF64B5FF), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        Icon(Icons.Default.ChevronRight, null, tint = Color.White)
                    }
                    Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(0.5.dp).background(Color(0x22FFFFFF)))
                    listOf(settings[0], settings[2], settings[4], settings[6]).forEach { item ->
                        Row(Modifier.fillMaxWidth().clickable { runCatching { context.startActivity(Intent(item.third)) } }.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(item.first, color = Color.White, modifier = Modifier.weight(1f))
                            Text(item.second, color = Color(0xBFFFFFFF), fontSize = 11.sp)
                            Icon(Icons.Default.ChevronRight, null, tint = Color.White)
                        }
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Text("Search your apps, contacts and settings.", color = Color(0xAFFFFFFF), fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        } else {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                if (appResults.isNotEmpty()) {
                    Text("APPS", color = Color(0xBFFFFFFF), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    LiquidGlassPanel(Modifier.fillMaxWidth(), RoundedCornerShape(18.dp)) {
                        Column {
                            appResults.forEach { app ->
                                Row(Modifier.fillMaxWidth().combinedClickable(onClick = { onLaunch(app.packageName) }, onLongClick = { onAppInfo(app.packageName) }).padding(11.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                                    IOS27AppIconTile(
                                        bitmap = app.icon,
                                        packageName = app.packageName,
                                        label = app.label,
                                        size = 40.dp,
                                        appearance = LocalWippixIconAppearance.current
                                    )
                                    Text(app.label, color = Color.White, modifier = Modifier.weight(1f))
                                    Icon(Icons.Default.ChevronRight, null, tint = Color.White)
                                }
                            }
                        }
                    }
                }
                if (settingResults.isNotEmpty()) {
                    Text("SETTINGS", color = Color(0xBFFFFFFF), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    LiquidGlassPanel(Modifier.fillMaxWidth(), RoundedCornerShape(18.dp)) {
                        Column {
                            settingResults.forEach { item ->
                                Row(Modifier.fillMaxWidth().clickable { runCatching { context.startActivity(Intent(item.third)) } }.padding(13.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Settings, null, tint = Color.White)
                                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                        Text(item.first, color = Color.White)
                                        Text(item.second, color = Color(0xBFFFFFFF), fontSize = 10.sp)
                                    }
                                    Icon(Icons.Default.ChevronRight, null, tint = Color.White)
                                }
                            }
                        }
                    }
                }
                if (contacts.isNotEmpty()) {
                    Text("CONTACTS", color = Color(0xBFFFFFFF), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    LiquidGlassPanel(Modifier.fillMaxWidth(), RoundedCornerShape(18.dp)) {
                        Column {
                            contacts.forEach { person ->
                                Row(Modifier.fillMaxWidth().clickable {
                                    val uri = android.provider.ContactsContract.Contacts.getLookupUri(person.id, person.key)
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                                }.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Person, null, tint = Color.White)
                                    Text(person.name, color = Color.White, modifier = Modifier.weight(1f).padding(start = 10.dp))
                                    Icon(Icons.Default.ChevronRight, null, tint = Color.White)
                                }
                            }
                        }
                    }
                } else if (!contactsAllowed && q.length >= 2) {
                    LiquidGlassPanel(Modifier.fillMaxWidth(), RoundedCornerShape(18.dp)) {
                        Row(Modifier.fillMaxWidth().clickable { permissionRequest.launch(Manifest.permission.READ_CONTACTS) }.padding(13.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Person, null, tint = Color.White)
                            Text("Allow contact search", color = Color.White, modifier = Modifier.weight(1f).padding(start = 10.dp))
                            Icon(Icons.Default.ChevronRight, null, tint = Color.White)
                        }
                    }
                }
                if (appResults.isEmpty() && settingResults.isEmpty() && contacts.isEmpty()) Text("No results for “$q”", color = Color.White)
            }
            Text("Long-press an app for app info • Tap to open", color = Color(0xAFFFFFFF), fontSize = 10.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun SwipeHandle(onSwipeUp: () -> Unit, onSwipeDown: () -> Unit = {}) {
    var dragDistance = 0f
    Box(Modifier.fillMaxWidth().height(22.dp).pointerInput(onSwipeUp, onSwipeDown) {
        detectVerticalDragGestures(
            onVerticalDrag = { change, amount -> dragDistance += amount; change.consume() },
            onDragEnd = {
                if (dragDistance < -28f) onSwipeUp()
                if (dragDistance > 28f) onSwipeDown()
                dragDistance = 0f
            }
        )
    }, contentAlignment = Alignment.Center) {
        Box(Modifier.width(36.dp).height(4.dp).clip(CircleShape).background(Color(0xDFFFFFFF)))
    }
}