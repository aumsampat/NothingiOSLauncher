package com.aum.nothingioslauncher

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat

/**
 * Universal Auto-Adapting System-Wide Floating Dynamic Island Overlay:
 * Automatically reads the phone's hardware DisplayCutout (left, center, right, or none)
 * via CutoutDetector, physically wraps around the camera punch-hole, inserts a camera
 * clearance spacer so content never sits under the lens, and springs outward cleanly.
 */
class DynamicIslandOverlayService : Service(), IslandStateBus.Listener {

    companion object {
        private const val CHANNEL_ID = "ios_dynamic_island_overlay_ch"
        private const val NOTIF_ID = 4202
        @Volatile
        var isRunning = false
            private set
    }

    private var windowManager: WindowManager? = null
    private var pillRoot: LinearLayout? = null
    private var pillArt: ImageView? = null
    private var pillText: TextView? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        isRunning = true
        startForegroundSafe()
        attachOverlayPill()
        IslandStateBus.addListener(this)
        onIslandDataChanged()
    }

    private fun startForegroundSafe() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Dynamic Island Overlay", NotificationManager.IMPORTANCE_MIN)
            )
        }
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notif: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Dynamic Island Active")
            .setContentText("Auto-aligned to camera cutout across all apps")
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .setContentIntent(pi)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun attachOverlayPill() {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm
        val d = resources.displayMetrics.density
        val metrics = CutoutDetector.getMetrics(this)

        val pillHeightPx = metrics.heightPx.coerceAtLeast((30 * d).toInt())
        val padH = (12 * d).toInt()
        val padV = (4 * d).toInt()

        // Reserve inner clearance over the physical camera lens so text/art never sits under the hole
        val lensClearance = if (metrics.widthPx > 0) (metrics.widthPx + (6 * d).toInt()) else 0

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.dynamic_island_bg)
            minimumHeight = pillHeightPx
            when (metrics.position) {
                CutoutDetector.Position.LEFT -> setPadding(padH + lensClearance, padV, padH, padV)
                CutoutDetector.Position.RIGHT -> setPadding(padH, padV, padH + lensClearance, padV)
                else -> setPadding(padH, padV, padH, padV)
            }
        }

        val art = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams((17 * d).toInt(), (17 * d).toInt()).apply {
                marginEnd = (6 * d).toInt()
            }
            scaleType = ImageView.ScaleType.CENTER_CROP
            visibility = View.GONE
        }

        val label = TextView(this).apply {
            text = "Nothing iOS"
            setTextColor(Color.WHITE)
            textSize = 11f
            maxLines = 1
            maxWidth = (185 * d).toInt()
        }

        container.addView(art)
        container.addView(label)

        // Set spring expansion pivot to anchor naturally at the camera cutout
        container.post {
            container.pivotX = when (metrics.position) {
                CutoutDetector.Position.LEFT -> 0f
                CutoutDetector.Position.RIGHT -> container.width.toFloat()
                else -> container.width / 2f
            }
            container.pivotY = container.height / 2f
        }

        container.setOnClickListener {
            HardwareAccelerator.Taptic.islandMorph(this)
            HardwareAccelerator.SpringPhysics.springIslandPulse(container)
            val i = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            startActivity(i)
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            val topY = (metrics.topPx - (2 * d).toInt()).coerceAtLeast((4 * d).toInt())
            when (metrics.position) {
                CutoutDetector.Position.LEFT -> {
                    gravity = Gravity.TOP or Gravity.START
                    x = (metrics.leftPx - (4 * d).toInt()).coerceAtLeast((6 * d).toInt())
                    y = topY
                }
                CutoutDetector.Position.RIGHT -> {
                    gravity = Gravity.TOP or Gravity.END
                    val rightMargin = (metrics.screenWidthPx - (metrics.leftPx + metrics.widthPx) - (4 * d).toInt()).coerceAtLeast((6 * d).toInt())
                    x = rightMargin
                    y = topY
                }
                else -> {
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    x = 0
                    y = topY
                }
            }
        }

        try {
            wm.addView(container, params)
            pillRoot = container
            pillArt = art
            pillText = label
        } catch (_: Exception) {
            stopSelf()
        }
    }

    override fun onNewNotificationPulse(item: LiveNotificationItem) {
        pillText?.text = "🔔 ${item.appName}: ${item.title}"
        pillRoot?.let { HardwareAccelerator.SpringPhysics.springIslandPulse(it) }
    }

    override fun onIslandDataChanged() {
        val media = IslandStateBus.mediaState
        val notifs = IslandStateBus.notifications
        val recent = IslandStateBus.latestAlert
        val fresh = recent != null && (System.currentTimeMillis() - IslandStateBus.latestAlertTimeMs) < 6000L

        if (media.isPlaying && media.albumArt != null) {
            pillArt?.setImageBitmap(media.albumArt)
            pillArt?.visibility = View.VISIBLE
        } else {
            pillArt?.visibility = View.GONE
        }

        pillText?.text = when {
            fresh && recent != null -> "🔔 ${recent.appName}: ${recent.title}"
            media.isPlaying && media.title.isNotEmpty() -> "🎵 ${media.title}"
            notifs.isNotEmpty() -> "🔔 ${notifs.size} Live Alerts"
            else -> "● Nothing iOS"
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        IslandStateBus.removeListener(this)
        try {
            pillRoot?.let { windowManager?.removeView(it) }
        } catch (_: Exception) {}
        pillRoot = null
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
