package com.aum.nothingioslauncher

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import android.net.Uri
import android.provider.MediaStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

object CameraImageProcessor {

    enum class PhotoStyle(val label: String) {
        STANDARD("Standard"),
        RICH_CONTRAST("Rich Contrast"),
        VIBRANT("Vibrant"),
        WARM("Warm"),
        COOL("Cool")
    }

    enum class PortraitLighting(val label: String) {
        NATURAL("Natural"),
        STUDIO("Studio"),
        CONTOUR("Contour"),
        STAGE_MONO("Stage Mono")
    }

    fun rotateAndCrop(
        src: Bitmap,
        rotationDegrees: Int,
        mirrorHorizontal: Boolean,
        aspectMode: String
    ): Bitmap {
        val m = Matrix()
        if (rotationDegrees != 0) m.postRotate(rotationDegrees.toFloat())
        if (mirrorHorizontal) m.postScale(-1f, 1f)
        val rotated = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
        if (rotated != src) src.recycle()

        val w = rotated.width
        val h = rotated.height
        val targetRatio = when (aspectMode) {
            "1:1" -> 1.0f
            "16:9" -> if (h >= w) 9f / 16f else 16f / 9f
            else -> return rotated // 4:3 native
        }
        val currentRatio = w.toFloat() / h.toFloat()
        if (kotlin.math.abs(currentRatio - targetRatio) < 0.02f) return rotated

        val cropW: Int
        val cropH: Int
        if (currentRatio > targetRatio) {
            cropH = h
            cropW = (h * targetRatio).toInt().coerceIn(1, w)
        } else {
            cropW = w
            cropH = (w / targetRatio).toInt().coerceIn(1, h)
        }
        val x = ((w - cropW) / 2).coerceAtLeast(0)
        val y = ((h - cropH) / 2).coerceAtLeast(0)
        val cropped = Bitmap.createBitmap(rotated, x, y, cropW, cropH)
        if (cropped != rotated) rotated.recycle()
        return cropped
    }

    fun applyPhotographicStyle(src: Bitmap, style: PhotoStyle): Bitmap {
        if (style == PhotoStyle.STANDARD) return src
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val cm = ColorMatrix()

        when (style) {
            PhotoStyle.RICH_CONTRAST -> {
                val c = 1.18f
                val t = (-0.5f * c + 0.5f) * 255f
                cm.set(floatArrayOf(
                    c, 0f, 0f, 0f, t,
                    0f, c, 0f, 0f, t,
                    0f, 0f, c, 0f, t,
                    0f, 0f, 0f, 1f, 0f
                ))
                val sat = ColorMatrix().apply { setSaturation(1.12f) }
                cm.postConcat(sat)
            }
            PhotoStyle.VIBRANT -> {
                cm.setSaturation(1.32f)
                val bright = ColorMatrix(floatArrayOf(
                    1.05f, 0f, 0f, 0f, 4f,
                    0f, 1.05f, 0f, 0f, 4f,
                    0f, 0f, 1.05f, 0f, 4f,
                    0f, 0f, 0f, 1f, 0f
                ))
                cm.postConcat(bright)
            }
            PhotoStyle.WARM -> {
                cm.set(floatArrayOf(
                    1.10f, 0f, 0f, 0f, 8f,
                    0f, 1.03f, 0f, 0f, 2f,
                    0f, 0f, 0.90f, 0f, -6f,
                    0f, 0f, 0f, 1f, 0f
                ))
            }
            PhotoStyle.COOL -> {
                cm.set(floatArrayOf(
                    0.92f, 0f, 0f, 0f, -4f,
                    0f, 1.01f, 0f, 0f, 2f,
                    0f, 0f, 1.12f, 0f, 10f,
                    0f, 0f, 0f, 1f, 0f
                ))
            }
            else -> {}
        }

        paint.colorFilter = ColorMatrixColorFilter(cm)
        canvas.drawBitmap(src, 0f, 0f, paint)
        return out
    }

    /**
     * Computational Portrait Mode: f-stop depth bokeh + iOS Studio/Contour/Stage Mono lighting.
     * fStop ranges from 1.4f (creamy bokeh) to 16.0f (sharp).
     */
    fun applyPortraitEffect(
        src: Bitmap,
        focusNormX: Float,
        focusNormY: Float,
        fStop: Float,
        lighting: PortraitLighting
    ): Bitmap {
        val w = src.width
        val h = src.height
        val blurStrength = ((16f - fStop.coerceIn(1.4f, 16f)) / 14.6f)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        if (blurStrength > 0.08f) {
            val scale = (0.12f - blurStrength * 0.06f).coerceIn(0.04f, 0.14f)
            val smallW = max(16, (w * scale).toInt())
            val smallH = max(16, (h * scale).toInt())
            val down = Bitmap.createScaledBitmap(src, smallW, smallH, true)
            val blurredBg = Bitmap.createScaledBitmap(down, w, h, true)
            down.recycle()

            // Draw blurred background first
            canvas.drawBitmap(blurredBg, 0f, 0f, null)
            blurredBg.recycle()

            // Composite sharp subject with soft radial depth mask centered on focus point
            val subjectLayer = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val sc = Canvas(subjectLayer)
            sc.drawBitmap(src, 0f, 0f, null)

            val cx = w * focusNormX.coerceIn(0.2f, 0.8f)
            val cy = h * focusNormY.coerceIn(0.2f, 0.8f)
            val radius = min(w, h) * (0.48f - blurStrength * 0.12f)
            val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                shader = RadialGradient(
                    cx, cy, radius.coerceAtLeast(80f),
                    intArrayOf(Color.BLACK, Color.BLACK, Color.TRANSPARENT),
                    floatArrayOf(0f, 0.58f, 1.0f),
                    Shader.TileMode.CLAMP
                )
            }
            sc.drawRect(0f, 0f, w.toFloat(), h.toFloat(), maskPaint)
            canvas.drawBitmap(subjectLayer, 0f, 0f, null)
            subjectLayer.recycle()
        } else {
            canvas.drawBitmap(src, 0f, 0f, null)
        }

        // Apply Portrait Lighting
        when (lighting) {
            PortraitLighting.STUDIO -> {
                val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        w * focusNormX, h * focusNormY, min(w, h) * 0.6f,
                        Color.argb(38, 255, 252, 240), Color.TRANSPARENT, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), glow)
            }
            PortraitLighting.CONTOUR -> {
                val vig = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        w * focusNormX, h * focusNormY, max(w, h) * 0.65f,
                        Color.TRANSPARENT, Color.argb(125, 0, 0, 0), Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), vig)
            }
            PortraitLighting.STAGE_MONO -> {
                val mono = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val mc = Canvas(mono)
                val mp = Paint().apply {
                    colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
                }
                mc.drawBitmap(out, 0f, 0f, mp)
                val stageVig = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        w * focusNormX, h * focusNormY, min(w, h) * 0.58f,
                        Color.TRANSPARENT, Color.argb(235, 0, 0, 0), Shader.TileMode.CLAMP
                    )
                }
                mc.drawRect(0f, 0f, w.toFloat(), h.toFloat(), stageVig)
                out.recycle()
                return mono
            }
            PortraitLighting.NATURAL -> {}
        }
        return out
    }

    /**
     * Multi-frame Night Mode Computational Stacking:
     * Averages multiple burst frames to suppress sensor noise + lifts dark shadows with gamma LUT.
     */
    fun mergeNightBurst(frames: List<Bitmap>): Bitmap {
        if (frames.isEmpty()) throw IllegalArgumentException("Empty night burst")
        val ref = frames.first()
        val w = ref.width
        val h = ref.height
        val count = frames.size
        val n = w * h

        val rSum = IntArray(n)
        val gSum = IntArray(n)
        val bSum = IntArray(n)
        val rowBuf = IntArray(n)

        for (bmp in frames) {
            val scaled = if (bmp.width == w && bmp.height == h) bmp else Bitmap.createScaledBitmap(bmp, w, h, true)
            scaled.getPixels(rowBuf, 0, w, 0, 0, w, h)
            for (i in 0 until n) {
                val px = rowBuf[i]
                rSum[i] += (px shr 16) and 0xFF
                gSum[i] += (px shr 8) and 0xFF
                bSum[i] += px and 0xFF
            }
            if (scaled != bmp) scaled.recycle()
        }

        // Shadow-lifting gamma LUT (gamma 0.78 lifts darks cleanly while preserving highlights)
        val lut = IntArray(256) { v ->
            val norm = v / 255.0
            val lifted = (norm.pow(0.78) * 255.0).toInt().coerceIn(0, 255)
            lifted
        }

        for (i in 0 until n) {
            val r = lut[(rSum[i] / count).coerceIn(0, 255)]
            val g = lut[(gSum[i] / count).coerceIn(0, 255)]
            val b = lut[(bSum[i] / count).coerceIn(0, 255)]
            rowBuf[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }

        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        result.setPixels(rowBuf, 0, w, 0, 0, w, h)
        return result
    }

    /**
     * Panorama Horizontal Strip Stitcher with Feathered Alpha Overlap.
     */
    fun stitchPanorama(frames: List<Bitmap>): Bitmap? {
        if (frames.isEmpty()) return null
        if (frames.size == 1) return frames.first().copy(Bitmap.Config.ARGB_8888, false)

        val h = frames.first().height
        val frameW = frames.first().width
        val stepX = (frameW * 0.22f).toInt().coerceAtLeast(24)
        val overlap = (stepX * 0.45f).toInt().coerceAtLeast(10)
        val totalW = frameW + (frames.size - 1) * stepX

        val safeW = totalW.coerceAtMost(8192)
        val pano = Bitmap.createBitmap(safeW, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(pano)

        // Draw first full frame
        canvas.drawBitmap(frames.first(), 0f, 0f, null)

        var cursorX = frameW - overlap
        val centerSliceX = (frameW - stepX - overlap) / 2
        val sliceW = (stepX + overlap).coerceAtMost(frameW - centerSliceX)

        for (i in 1 until frames.size) {
            if (cursorX + sliceW > safeW) break
            val src = frames[i]
            val slice = Bitmap.createBitmap(src, centerSliceX.coerceAtLeast(0), 0, sliceW, h)
            val feathered = Bitmap.createBitmap(sliceW, h, Bitmap.Config.ARGB_8888)
            val fc = Canvas(feathered)
            fc.drawBitmap(slice, 0f, 0f, null)
            val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                shader = LinearGradient(
                    0f, 0f, overlap.toFloat(), 0f,
                    Color.TRANSPARENT, Color.BLACK, Shader.TileMode.CLAMP
                )
            }
            fc.drawRect(0f, 0f, overlap.toFloat(), h.toFloat(), maskPaint)
            canvas.drawBitmap(feathered, cursorX.toFloat(), 0f, null)
            slice.recycle()
            feathered.recycle()
            cursorX += stepX
        }
        return pano
    }

    fun saveBitmapToGallery(context: Context, bitmap: Bitmap, prefix: String = "IMG"): Uri? {
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val name = "${prefix}_${ts}.jpg"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "DCIM/NothingiOSCamera")
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return null
        context.contentResolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 96, out)
        }
        return uri
    }
}
