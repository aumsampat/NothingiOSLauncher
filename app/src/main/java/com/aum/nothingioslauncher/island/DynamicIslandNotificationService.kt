package com.aum.nothingioslauncher

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class DynamicIslandNotificationService : NotificationListenerService() {

    private var mediaSessionManager: MediaSessionManager? = null
    private var trackedController: MediaController? = null

    private val controllerCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            pushMediaState(trackedController)
        }

        override fun onMetadataChanged(metadata: MediaMetadata?) {
            pushMediaState(trackedController)
        }
    }

    private val sessionsChangedListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            attachBestController(controllers)
        }

    override fun onListenerConnected() {
        super.onListenerConnected()
        IslandStateBus.dismissHandler = { key ->
            try {
                cancelNotification(key)
            } catch (_: Exception) {
            }
        }
        IslandStateBus.clearAllHandler = {
            try {
                cancelAllNotifications()
            } catch (_: Exception) {
            }
        }
        refreshAllNotifications(null)
        setupMediaSessionTracking()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        teardownMediaSessionTracking()
        IslandStateBus.dismissHandler = null
        IslandStateBus.clearAllHandler = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        if (sbn == null) return
        val item = convertNotification(sbn)
        refreshAllNotifications(item)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
        refreshAllNotifications(null)
    }

    private fun refreshAllNotifications(newPulse: LiveNotificationItem?) {
        val raw = try {
            activeNotifications ?: emptyArray()
        } catch (_: Exception) {
            emptyArray()
        }

        val items = mutableListOf<LiveNotificationItem>()
        for (sbn in raw) {
            val converted = convertNotification(sbn)
            if (converted != null) {
                items.add(converted)
            }
        }
        items.sortByDescending { it.timestamp }
        val filteredPulse = if (newPulse != null && !newPulse.isOngoing) newPulse else null
        IslandStateBus.updateNotifications(items, filteredPulse)
    }

    private fun convertNotification(sbn: StatusBarNotification): LiveNotificationItem? {
        if (sbn.packageName == packageName) return null
        val n = sbn.notification ?: return null
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return null

        val extras = n.extras ?: return null
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim().orEmpty()

        if (title.isEmpty() && text.isEmpty()) return null

        val appName = try {
            val ai = packageManager.getApplicationInfo(sbn.packageName, 0)
            packageManager.getApplicationLabel(ai).toString()
        } catch (_: Exception) {
            sbn.packageName
        }

        val iconBitmap = try {
            val d = packageManager.getApplicationIcon(sbn.packageName)
            drawableToBitmap(d, 72)
        } catch (_: Exception) {
            null
        }

        val isOngoing = (n.flags and Notification.FLAG_ONGOING_EVENT) != 0
        return LiveNotificationItem(
            key = sbn.key,
            packageName = sbn.packageName,
            appName = appName,
            title = if (title.isNotEmpty()) title else appName,
            text = text,
            timestamp = sbn.postTime,
            icon = iconBitmap,
            contentIntent = n.contentIntent,
            isOngoing = isOngoing
        )
    }

    private fun setupMediaSessionTracking() {
        try {
            val msm = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            mediaSessionManager = msm
            val cn = ComponentName(this, DynamicIslandNotificationService::class.java)
            msm.addOnActiveSessionsChangedListener(sessionsChangedListener, cn)
            attachBestController(msm.getActiveSessions(cn))
        } catch (_: SecurityException) {
        } catch (_: Exception) {
        }
    }

    private fun teardownMediaSessionTracking() {
        try {
            trackedController?.unregisterCallback(controllerCallback)
            trackedController = null
            mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener)
        } catch (_: Exception) {
        }
    }

    private fun attachBestController(controllers: List<MediaController>?) {
        trackedController?.unregisterCallback(controllerCallback)
        trackedController = null

        if (controllers.isNullOrEmpty()) {
            IslandStateBus.updateMedia(LiveMediaState(), null)
            return
        }

        val best = controllers.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING
        } ?: controllers.first()

        trackedController = best
        best.registerCallback(controllerCallback)
        pushMediaState(best)
    }

    private fun pushMediaState(controller: MediaController?) {
        if (controller == null) {
            IslandStateBus.updateMedia(LiveMediaState(), null)
            return
        }
        val state = controller.playbackState?.state
        val playing = state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
        val meta = controller.metadata
        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)?.trim().orEmpty()
        val artist = (meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST))?.trim().orEmpty()
        val art = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)

        IslandStateBus.updateMedia(
            LiveMediaState(
                isPlaying = playing,
                title = title,
                artist = artist,
                packageName = controller.packageName ?: "",
                albumArt = art
            ),
            controller
        )
    }

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return Bitmap.createScaledBitmap(drawable.bitmap, sizePx, sizePx, true)
        }
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(canvas)
        return bmp
    }
}
