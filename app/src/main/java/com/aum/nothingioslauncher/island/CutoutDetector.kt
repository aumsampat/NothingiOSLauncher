package com.aum.nothingioslauncher

import android.content.Context
import android.graphics.Rect
import android.os.Build
import android.view.DisplayCutout
import android.view.WindowManager

/**
 * Universal Display Cutout Auto-Detector (Android 10+ / API 29+):
 * Reads the exact hardware camera punch-hole / notch bounding Rect on ANY phone:
 * - Top-Left punch-hole (e.g., Nothing Phone 1, OnePlus, Motorola) -> anchors over left lens & expands rightward
 * - Top-Center punch-hole / pill (e.g., Pixel, Samsung, Nothing Phone 2/2a) -> anchors centered & expands symmetrically
 * - Top-Right punch-hole -> anchors over right lens & expands leftward
 * - No cutout (under-display / bezel) -> falls back to clean centered pill
 */
object CutoutDetector {

    enum class Position { LEFT, CENTER, RIGHT, NONE }

    data class CutoutMetrics(
        val position: Position,
        val leftPx: Int,
        val topPx: Int,
        val widthPx: Int,
        val heightPx: Int,
        val screenWidthPx: Int
    )

    private const val PREF = "ios_cutout_metrics"

    fun saveFromCutout(context: Context, cutout: DisplayCutout?) {
        val screenW = context.resources.displayMetrics.widthPixels.coerceAtLeast(1)
        val topRect = findTopCutoutRect(cutout, screenW)
        val prefs = context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
        if (topRect == null || topRect.width() <= 0 || topRect.height() <= 0) {
            prefs.putString("pos", Position.NONE.name)
                .putInt("left", 0)
                .putInt("top", (8 * context.resources.displayMetrics.density).toInt())
                .putInt("w", 0)
                .putInt("h", (28 * context.resources.displayMetrics.density).toInt())
                .putInt("sw", screenW)
                .apply()
            return
        }

        val cx = topRect.centerX()
        val pos = when {
            cx < screenW * 0.35f -> Position.LEFT
            cx > screenW * 0.65f -> Position.RIGHT
            else -> Position.CENTER
        }
        prefs.putString("pos", pos.name)
            .putInt("left", topRect.left)
            .putInt("top", topRect.top)
            .putInt("w", topRect.width())
            .putInt("h", topRect.height())
            .putInt("sw", screenW)
            .apply()
    }

    fun getMetrics(context: Context): CutoutMetrics {
        // On Android 11+ (API 30+), also query live WindowMetrics directly if available
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
                val cutout = wm.currentWindowMetrics.windowInsets.displayCutout
                if (cutout != null) {
                    saveFromCutout(context, cutout)
                }
            } catch (_: Exception) {}
        }

        val prefs = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val screenW = prefs.getInt("sw", context.resources.displayMetrics.widthPixels).coerceAtLeast(1)
        val d = context.resources.displayMetrics.density
        val posName = prefs.getString("pos", Position.NONE.name) ?: Position.NONE.name
        val pos = try { Position.valueOf(posName) } catch (_: Exception) { Position.NONE }
        return CutoutMetrics(
            position = pos,
            leftPx = prefs.getInt("left", 0),
            topPx = prefs.getInt("top", (8 * d).toInt()),
            widthPx = prefs.getInt("w", 0),
            heightPx = prefs.getInt("h", (28 * d).toInt()),
            screenWidthPx = screenW
        )
    }

    private fun findTopCutoutRect(cutout: DisplayCutout?, screenW: Int): Rect? {
        if (cutout == null) return null
        val rects = cutout.boundingRects
        if (rects.isEmpty()) return null
        // Pick the cutout anchored at the top edge of the screen
        return rects.firstOrNull { it.top <= 40 && it.width() > 0 && it.height() > 0 && it.width() < screenW }
            ?: rects.firstOrNull { it.width() > 0 && it.height() > 0 }
    }
}
