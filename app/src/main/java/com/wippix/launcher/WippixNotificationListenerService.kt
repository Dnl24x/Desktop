package com.wippix.launcher

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import org.json.JSONArray
import org.json.JSONObject

/**
 * Reads notification and media-session details locally for Wippix Dynamic Island.
 * Activity metadata and notification content remain on the device.
 */
class WippixNotificationListenerService : NotificationListenerService() {
    private var mediaSessionManager: MediaSessionManager? = null
    private var mediaReceiverRegistered = false
    private val mediaControllers = LinkedHashMap<String, MediaController>()

    private val mediaCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            refreshActiveMedia()
        }

        override fun onMetadataChanged(metadata: MediaMetadata?) {
            refreshActiveMedia()
        }

        override fun onSessionDestroyed() {
            refreshActiveMedia()
        }
    }

    private val activeSessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        refreshMediaControllers(controllers.orEmpty())
    }

    private val mediaControlReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_DISMISS_NOTIFICATION -> {
                    val key = intent.getStringExtra(EXTRA_NOTIFICATION_KEY).orEmpty()
                    if (key.isNotBlank()) runCatching { cancelNotification(key) }
                    return
                }
                ACTION_DISMISS_ALL -> {
                    runCatching { activeNotifications.orEmpty().filterNot { it.packageName == packageName }
                        .forEach { cancelNotification(it.key) } }
                    return
                }
            }
            val target = intent?.getStringExtra(EXTRA_MEDIA_PACKAGE).orEmpty()
            val action = intent?.getStringExtra(EXTRA_MEDIA_ACTION).orEmpty()
            val controller = mediaControllers[target] ?: mediaControllers.values.firstOrNull() ?: return
            runCatching {
                when (action) {
                    "play_pause" -> {
                        val state = controller.playbackState?.state
                        if (state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING) controller.transportControls.pause()
                        else controller.transportControls.play()
                    }
                    "next" -> controller.transportControls.skipToNext()
                    "previous" -> controller.transportControls.skipToPrevious()
                }
            }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        mediaSessionManager = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
        runCatching {
            mediaSessionManager?.addOnActiveSessionsChangedListener(
                activeSessionsListener,
                ComponentName(this, WippixNotificationListenerService::class.java),
                Handler(Looper.getMainLooper())
            )
        }
        val filter = IntentFilter().apply { addAction(ACTION_MEDIA_CONTROL); addAction(ACTION_DISMISS_NOTIFICATION); addAction(ACTION_DISMISS_ALL) }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(mediaControlReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(mediaControlReceiver, filter)
        }
        mediaReceiverRegistered = true
        runCatching {
            activeNotifications.orEmpty()
                .filterNot { it.packageName == packageName }
                .sortedBy { it.postTime }
                .forEach { storeNotification(it, refreshMedia = false) }
        }
        syncBadgeCounts()
        refreshActiveMedia()
    }

    override fun onListenerDisconnected() {
        runCatching { mediaSessionManager?.removeOnActiveSessionsChangedListener(activeSessionsListener) }
        mediaControllers.values.forEach { controller ->
            runCatching { controller.unregisterCallback(mediaCallback) }
        }
        mediaControllers.clear()
        if (mediaReceiverRegistered) runCatching { unregisterReceiver(mediaControlReceiver) }
        mediaReceiverRegistered = false
        clearMediaState()
        super.onListenerDisconnected()
    }

    private fun refreshActiveMedia() {
        val controllers = runCatching {
            mediaSessionManager?.getActiveSessions(
                ComponentName(this, WippixNotificationListenerService::class.java)
            )
        }.getOrNull() ?: return
        refreshMediaControllers(controllers)
    }

    private fun refreshMediaControllers(controllers: List<MediaController>) {
        val activePackages = controllers.map { it.packageName }.toSet()
        mediaControllers.keys.filterNot { it in activePackages }.toList().forEach { packageName ->
            mediaControllers.remove(packageName)?.let { controller ->
                runCatching { controller.unregisterCallback(mediaCallback) }
            }
        }
        controllers.forEach { controller ->
            if (mediaControllers[controller.packageName] !== controller) {
                mediaControllers.put(controller.packageName, controller)?.let { previous ->
                    runCatching { previous.unregisterCallback(mediaCallback) }
                }
                runCatching {
                    controller.registerCallback(mediaCallback, Handler(Looper.getMainLooper()))
                }
            }
        }

        val selected = controllers.firstOrNull { controller ->
            val state = controller.playbackState?.state
            state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
        } ?: controllers.firstOrNull { controller ->
            controller.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty().isNotBlank()
        }

        if (selected == null) {
            clearMediaState()
            return
        }

        val metadata = selected.metadata
        val title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        val artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST).orEmpty()
        val state = selected.playbackState?.state
        val playing = state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
        getSharedPreferences("wippix_settings", MODE_PRIVATE).edit()
            .putString("island_media_package", selected.packageName)
            .putString("island_media_title", title)
            .putString("island_media_artist", artist.orEmpty())
            .putBoolean("island_media_playing", playing)
            .apply()
        sendIslandUpdate()
    }

    private fun clearMediaState() {
        getSharedPreferences("wippix_settings", MODE_PRIVATE).edit()
            .remove("island_media_package")
            .remove("island_media_title")
            .remove("island_media_artist")
            .putBoolean("island_media_playing", false)
            .apply()
        sendIslandUpdate()
    }

    private fun sendIslandUpdate() {
        sendBroadcast(Intent(ACTION_NOTIFICATION_UPDATED).setPackage(packageName))
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        storeNotification(sbn, refreshMedia = true)
    }

    private fun storeNotification(sbn: StatusBarNotification, refreshMedia: Boolean) {
        if (sbn.packageName == packageName) return
        val extras = sbn.notification.extras ?: return
        val notification = sbn.notification
        val title = extras.getCharSequence(android.app.Notification.EXTRA_TITLE)?.toString().orEmpty()
        val message = (extras.getCharSequence(android.app.Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(android.app.Notification.EXTRA_TEXT))?.toString().orEmpty()
        if (title.isBlank() && message.isBlank()) return

        val combined = "$title $message".lowercase()
        val packageNameLower = sbn.packageName.lowercase()
        val progressMax = extras.getInt(android.app.Notification.EXTRA_PROGRESS_MAX, 0)
        val progress = extras.getInt(android.app.Notification.EXTRA_PROGRESS, 0)
        val indeterminate = extras.getBoolean(android.app.Notification.EXTRA_PROGRESS_INDETERMINATE, false)
        val hasProgressData = indeterminate || progressMax > 0
        val isProgress = hasProgressData ||
            combined.contains("downloading") || combined.contains("download")
        val isTimer = notification.category == android.app.Notification.CATEGORY_ALARM ||
            extras.getBoolean(android.app.Notification.EXTRA_SHOW_CHRONOMETER, false) ||
            listOf("timer", "countdown", "stopwatch").any { combined.contains(it) } ||
            listOf("clock", "timer").any { packageNameLower.contains(it) }
        val isNavigation = notification.category == android.app.Notification.CATEGORY_NAVIGATION ||
            listOf("turn left", "turn right", "continue for", "arrive at", "navigation",
                "rerouting", "keep left", "keep right").any { combined.contains(it) } ||
            listOf("maps", "waze", "navigation").any { packageNameLower.contains(it) }
        val isDelivery = listOf("out for delivery", "delivered", "delivery arriving",
            "your order", "on its way", "driver is", "pickup ready", "courier",
            "order is ready", "order picked up").any { combined.contains(it) }
        val activityKind = when {
            isProgress -> "download"
            isTimer -> "timer"
            isNavigation -> "navigation"
            isDelivery -> "delivery"
            else -> "notification"
        }

        val appLabel = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString()
        }.getOrDefault(sbn.packageName)

        val prefs = getSharedPreferences("wippix_settings", MODE_PRIVATE)
        val history = runCatching { JSONArray(prefs.getString("notification_history", "[]")) }
            .getOrDefault(JSONArray())
        val retained = JSONArray()
        for (index in 0 until history.length()) {
            val item = history.optJSONObject(index) ?: continue
            if (item.optString("key") != sbn.key) retained.put(item)
        }
        retained.put(JSONObject()
            .put("key", sbn.key)
            .put("package", sbn.packageName)
            .put("app", appLabel)
            .put("title", title.ifBlank { appLabel })
            .put("text", message)
            .put("posted_at", sbn.postTime))
        val bounded = JSONArray()
        val first = (retained.length() - MAX_HISTORY_ITEMS).coerceAtLeast(0)
        for (index in first until retained.length()) bounded.put(retained.getJSONObject(index))

        prefs.edit()
            .putString("island_notification_title", title.ifBlank { appLabel })
            .putString("island_notification_text", message)
            .putString("island_notification_app", appLabel)
            .putString("island_notification_package", sbn.packageName)
            .putString("island_notification_key", sbn.key)
            .putString("island_activity_kind", activityKind)
            .putInt("island_activity_progress", progress.coerceAtLeast(0))
            .putInt("island_activity_progress_max", progressMax.coerceAtLeast(0))
            .putBoolean("island_activity_indeterminate", indeterminate)
            .putBoolean("island_activity_has_progress", hasProgressData)
            .putLong("island_activity_when", notification.`when`)
            .putBoolean("island_activity_chronometer", extras.getBoolean(android.app.Notification.EXTRA_SHOW_CHRONOMETER, false))
            .putBoolean("island_activity_countdown", extras.getBoolean(android.app.Notification.EXTRA_CHRONOMETER_COUNT_DOWN, false))
            .putString("notification_history", bounded.toString())
            .apply()
        syncBadgeCounts()
        sendIslandUpdate()
        if (refreshMedia) refreshActiveMedia()
    }

    private fun syncBadgeCounts() {
        runCatching {
            val counts = HashMap<String, Int>()
            activeNotifications.orEmpty()
                .filterNot { it.packageName == packageName || it.isOngoing }
                .forEach { sbn ->
                    counts[sbn.packageName] = (counts[sbn.packageName] ?: 0) + 1
                }
            val json = JSONObject()
            counts.forEach { (pkg, count) -> json.put(pkg, count) }
            getSharedPreferences("wippix_settings", MODE_PRIVATE)
                .edit()
                .putString("notification_badges_json", json.toString())
                .apply()
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        val prefs = getSharedPreferences("wippix_settings", MODE_PRIVATE)
        val history = runCatching { JSONArray(prefs.getString("notification_history", "[]")) }
            .getOrDefault(JSONArray())
        val retained = JSONArray()
        for (index in 0 until history.length()) {
            val item = history.optJSONObject(index) ?: continue
            if (item.optString("key") != sbn.key) retained.put(item)
        }
        val wasCurrent = prefs.getString("island_notification_key", null) == sbn.key
        val editor = prefs.edit().putString("notification_history", retained.toString())
        if (wasCurrent) {
            editor.remove("island_notification_title")
                .remove("island_notification_text")
                .remove("island_notification_app")
                .remove("island_notification_package")
                .remove("island_notification_key")
                .remove("island_activity_kind")
                .remove("island_activity_progress")
                .remove("island_activity_progress_max")
                .remove("island_activity_indeterminate")
                .remove("island_activity_has_progress")
                .remove("island_activity_when")
                .remove("island_activity_chronometer")
                .remove("island_activity_countdown")
        }
        editor.apply()
        if (wasCurrent) {
            val fallback = runCatching {
                activeNotifications
                    ?.filterNot { it.packageName == packageName || it.key == sbn.key }
                    ?.maxByOrNull { it.postTime }
            }.getOrNull()
            if (fallback != null) {
                onNotificationPosted(fallback)
                return
            }
            prefs.edit()
                .remove("island_notification_title")
                .remove("island_notification_text")
                .remove("island_notification_app")
                .remove("island_notification_package")
                .remove("island_notification_key")
                .remove("island_activity_kind")
                .remove("island_activity_progress")
                .remove("island_activity_progress_max")
                .remove("island_activity_indeterminate")
                .remove("island_activity_has_progress")
                .remove("island_activity_when")
                .remove("island_activity_chronometer")
                .remove("island_activity_countdown")
                .apply()
        }
        syncBadgeCounts()
        sendIslandUpdate()
        refreshActiveMedia()
    }

    companion object {
        const val ACTION_MEDIA_CONTROL = "com.wippix.launcher.MEDIA_CONTROL"
        const val ACTION_DISMISS_NOTIFICATION = "com.wippix.launcher.DISMISS_NOTIFICATION"
        const val ACTION_DISMISS_ALL = "com.wippix.launcher.DISMISS_ALL"
        const val EXTRA_NOTIFICATION_KEY = "notification_key"
        const val EXTRA_MEDIA_PACKAGE = "media_package"
        const val EXTRA_MEDIA_ACTION = "media_action"
        const val ACTION_NOTIFICATION_UPDATED = "com.wippix.launcher.NOTIFICATION_UPDATED"
        private const val MAX_HISTORY_ITEMS = 40
    }
}
