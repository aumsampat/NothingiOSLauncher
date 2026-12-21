package com.aum.nothingioslauncher

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.session.MediaController
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.KeyEvent
import java.util.concurrent.CopyOnWriteArrayList

data class LiveNotificationItem(
    val key: String,
    val packageName: String,
    val appName: String,
    val title: String,
    val text: String,
    val timestamp: Long,
    val icon: Bitmap?,
    val contentIntent: PendingIntent?,
    val isOngoing: Boolean
)

data class LiveMediaState(
    val isPlaying: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val packageName: String = "",
    val albumArt: Bitmap? = null
)

object IslandStateBus {
    interface Listener {
        fun onIslandDataChanged()
        fun onNewNotificationPulse(item: LiveNotificationItem) {}
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<Listener>()

    @Volatile
    var notifications: List<LiveNotificationItem> = emptyList()
        private set

    @Volatile
    var mediaState: LiveMediaState = LiveMediaState()
        private set

    @Volatile
    var activeMediaController: MediaController? = null
        private set

    @Volatile
    var latestAlert: LiveNotificationItem? = null
        private set

    @Volatile
    var latestAlertTimeMs: Long = 0L
        private set

    @Volatile
    var dismissHandler: ((String) -> Unit)? = null

    @Volatile
    var clearAllHandler: (() -> Unit)? = null

    fun addListener(l: Listener) {
        if (!listeners.contains(l)) listeners.add(l)
    }

    fun removeListener(l: Listener) {
        listeners.remove(l)
    }

    fun updateNotifications(list: List<LiveNotificationItem>, newPulse: LiveNotificationItem? = null) {
        notifications = list
        if (newPulse != null) {
            latestAlert = newPulse
            latestAlertTimeMs = System.currentTimeMillis()
        }
        mainHandler.post {
            for (l in listeners) {
                l.onIslandDataChanged()
                if (newPulse != null) l.onNewNotificationPulse(newPulse)
            }
        }
    }

    fun updateMedia(state: LiveMediaState, controller: MediaController?) {
        mediaState = state
        activeMediaController = controller
        mainHandler.post {
            for (l in listeners) {
                l.onIslandDataChanged()
            }
        }
    }

    fun dismiss(key: String) {
        dismissHandler?.invoke(key)
    }

    fun clearAll() {
        clearAllHandler?.invoke()
    }

    fun mediaPlayPause(context: Context) {
        val ctrl = activeMediaController
        if (ctrl != null) {
            if (mediaState.isPlaying) ctrl.transportControls.pause() else ctrl.transportControls.play()
            return
        }
        dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
    }

    fun mediaNext(context: Context) {
        val ctrl = activeMediaController
        if (ctrl != null) {
            ctrl.transportControls.skipToNext()
            return
        }
        dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_NEXT)
    }

    fun mediaPrev(context: Context) {
        val ctrl = activeMediaController
        if (ctrl != null) {
            ctrl.transportControls.skipToPrevious()
            return
        }
        dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
    }

    private fun dispatchMediaKey(context: Context, keyCode: Int) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }

    fun isNotificationAccessEnabled(context: Context): Boolean {
        return try {
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            flat.contains(context.packageName)
        } catch (_: Exception) {
            false
        }
    }

    fun openNotificationAccessSettings(context: Context) {
        try {
            val i = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(i)
        } catch (_: Exception) {
        }
    }
}
