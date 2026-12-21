package com.aum.nothingioslauncher

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import kotlin.math.cos
import kotlin.math.sin

object WallpaperEngine {

    data class Preset(val id: String, val title: String, val resId: Int)

    val PRESETS = listOf(
        Preset("liquid_glass", "Liquid Glass", R.drawable.wp_ios_liquid_glass),
        Preset("titanium_gold", "Titanium", R.drawable.wp_ios_titanium_gold),
        Preset("aurora_noir", "Aurora", R.drawable.wp_ios_aurora_noir),
        Preset("sunset_bloom", "Sunset", R.drawable.wp_ios_sunset_bloom),
        Preset("astronomy_earth", "Astronomy", R.drawable.wp_ios_astronomy_earth),
        Preset("minimal_frost", "Frost", R.drawable.wp_ios_minimal_frost)
    )

    data class GradientTheme(val id: String, val title: String, val topColor: Int, val midColor: Int, val botColor: Int, val glowColor: Int)

    val GRADIENTS = listOf(
        GradientTheme("midnight", "Midnight", 0xFF060B1A.toInt(), 0xFF102A5C.toInt(), 0xFF0A1228.toInt(), 0xFF3A7BFF.toInt()),
        GradientTheme("sunset", "Sunset", 0xFF28103D.toInt(), 0xFFB8336A.toInt(), 0xFFFF8C42.toInt(), 0xFFFFD166.toInt()),
        GradientTheme("emerald", "Emerald", 0xFF041C16.toInt(), 0xFF0A5C48.toInt(), 0xFF072B2E.toInt(), 0xFF2EE59D.toInt()),
        GradientTheme("lavender", "Lavender", 0xFF1A1038.toInt(), 0xFF5A379E.toInt(), 0xFF2D1B5E.toInt(), 0xFFB98EFF.toInt()),
        GradientTheme("ocean", "Ocean", 0xFF031926.toInt(), 0xFF005F73.toInt(), 0xFF0A9396.toInt(), 0xFF94D2BD.toInt()),
        GradientTheme("graphite", "Graphite", 0xFF0B0B0D.toInt(), 0xFF242429.toInt(), 0xFF111114.toInt(), 0xFF636366.toInt())
    )

    const val EMOJI_PATTERN_GRID = 0
    const val EMOJI_PATTERN_DIAGONAL = 1
    const val EMOJI_PATTERN_SPIRAL = 2

    fun renderEmojiWallpaper(
        emojis: String,
        bgColor: Int,
        pattern: Int,
        width: Int = 1080,
        height: Int = 2400
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, height.toFloat(),
                bgColor,
                darken(bgColor, 0.55f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        val symbols = splitEmojis(emojis.ifBlank { "✨🚀💎" })
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = 94f
        }

        when (pattern) {
            EMOJI_PATTERN_SPIRAL -> {
                val cx = width / 2f
                val cy = height * 0.54f
                for (i in 0 until 72) {
                    val angle = i * 0.62
                    val radius = 70f + i * 16.5f
                    val px = cx + (cos(angle) * radius).toFloat()
                    val py = cy + (sin(angle) * radius * 1.25).toFloat()
                    textPaint.textSize = (58f + (i % 4) * 14f)
                    canvas.drawText(symbols[i % symbols.size], px, py, textPaint)
                }
            }
            EMOJI_PATTERN_DIAGONAL -> {
                val step = 175
                var idx = 0
                var row = 0
                var y = 140
                while (y < height + 100) {
                    var x = if (row % 2 == 0) 80 else 168
                    while (x < width + 100) {
                        canvas.save()
                        canvas.rotate(-14f, x.toFloat(), y.toFloat())
                        canvas.drawText(symbols[idx % symbols.size], x.toFloat(), y.toFloat(), textPaint)
                        canvas.restore()
                        idx++
                        x += step
                    }
                    row++
                    y += step
                }
            }
            else -> {
                val step = 180
                var idx = 0
                var y = 160
                while (y < height) {
                    var x = 110
                    while (x < width) {
                        canvas.drawText(symbols[idx % symbols.size], x.toFloat(), y.toFloat(), textPaint)
                        idx++
                        x += step
                    }
                    y += step
                }
            }
        }
        return bmp
    }

    fun renderGradientWallpaper(
        theme: GradientTheme,
        width: Int = 1080,
        height: Int = 2400
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(theme.topColor, theme.midColor, theme.botColor),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), basePaint)

        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                width * 0.25f, height * 0.32f, width * 0.85f,
                Color.argb(150, Color.red(theme.glowColor), Color.green(theme.glowColor), Color.blue(theme.glowColor)),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), glowPaint)

        val glow2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                width * 0.82f, height * 0.68f, width * 0.78f,
                Color.argb(120, Color.red(theme.midColor), Color.green(theme.midColor), Color.blue(theme.midColor)),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), glow2)
        return bmp
    }

    fun blurAndDimForHome(source: Bitmap, dimAlpha: Int = 52): Bitmap {
        val smallW = (source.width / 10).coerceAtLeast(64)
        val smallH = (source.height / 10).coerceAtLeast(128)
        val down = Bitmap.createScaledBitmap(source, smallW, smallH, true)
        val up = Bitmap.createScaledBitmap(down, source.width, source.height, true)
        down.recycle()
        val out = up.copy(Bitmap.Config.ARGB_8888, true)
        up.recycle()
        val canvas = Canvas(out)
        val scrim = Paint().apply { color = Color.argb(dimAlpha.coerceIn(0, 160), 0, 0, 0) }
        canvas.drawRect(0f, 0f, out.width.toFloat(), out.height.toFloat(), scrim)
        return out
    }

    fun saveProfileWallpaperFile(context: Context, profileId: String, bitmap: Bitmap): String {
        val dir = File(context.filesDir, "lock_wallpapers").apply { mkdirs() }
        val file = File(dir, "wp_${profileId}.jpg")
        FileOutputStream(file).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, fos)
        }
        return file.absolutePath
    }

    fun loadBitmapForProfile(context: Context, profile: LockScreenProfile): Bitmap? {
        return when (profile.wallpaperType) {
            "file" -> {
                val f = File(profile.wallpaperValue)
                if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
            }
            "gradient" -> {
                val g = GRADIENTS.find { it.id == profile.wallpaperValue } ?: GRADIENTS.first()
                renderGradientWallpaper(g, 540, 1200)
            }
            "emoji" -> {
                val parts = profile.wallpaperValue.split("|")
                val em = parts.getOrNull(0) ?: "✨🚀💎"
                val bg = parts.getOrNull(1)?.toIntOrNull() ?: 0xFF152038.toInt()
                val pat = parts.getOrNull(2)?.toIntOrNull() ?: EMOJI_PATTERN_DIAGONAL
                renderEmojiWallpaper(em, bg, pat, 540, 1200)
            }
            "shuffle" -> {
                val uris = getShuffleUris(context)
                if (uris.isNotEmpty()) {
                    val idx = getShuffleIndex(context) % uris.size
                    try {
                        context.contentResolver.openInputStream(Uri.parse(uris[idx]))?.use {
                            BitmapFactory.decodeStream(it)
                        }
                    } catch (_: Exception) {
                        null
                    }
                } else null
            }
            else -> {
                val preset = PRESETS.find { it.id == profile.wallpaperValue } ?: PRESETS.first()
                BitmapFactory.decodeResource(context.resources, preset.resId)
            }
        } ?: BitmapFactory.decodeResource(context.resources, R.drawable.wp_ios_liquid_glass)
    }

    fun applyToSystem(context: Context, bitmap: Bitmap, flags: Int, blurHome: Boolean) {
        val wm = WallpaperManager.getInstance(context.applicationContext)
        if (flags == (WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK) && blurHome) {
            wm.setBitmap(bitmap, null, true, WallpaperManager.FLAG_LOCK)
            val blurred = blurAndDimForHome(bitmap)
            wm.setBitmap(blurred, null, true, WallpaperManager.FLAG_SYSTEM)
            blurred.recycle()
        } else if (flags == WallpaperManager.FLAG_SYSTEM && blurHome) {
            val blurred = blurAndDimForHome(bitmap)
            wm.setBitmap(blurred, null, true, WallpaperManager.FLAG_SYSTEM)
            blurred.recycle()
        } else {
            wm.setBitmap(bitmap, null, true, flags)
        }
    }

    // Photo Shuffle storage
    fun getShuffleUris(context: Context): List<String> {
        val prefs = context.getSharedPreferences("ios_wallpaper_shuffle", Context.MODE_PRIVATE)
        val raw = prefs.getString("uris", "") ?: ""
        return raw.split("\n").filter { it.isNotBlank() }
    }

    fun addShuffleUri(context: Context, uriString: String) {
        val cur = getShuffleUris(context).toMutableList()
        if (!cur.contains(uriString)) cur.add(uriString)
        context.getSharedPreferences("ios_wallpaper_shuffle", Context.MODE_PRIVATE)
            .edit().putString("uris", cur.joinToString("\n")).apply()
    }

    fun clearShuffleUris(context: Context) {
        context.getSharedPreferences("ios_wallpaper_shuffle", Context.MODE_PRIVATE)
            .edit().remove("uris").putInt("idx", 0).apply()
    }

    fun getShuffleIndex(context: Context): Int =
        context.getSharedPreferences("ios_wallpaper_shuffle", Context.MODE_PRIVATE).getInt("idx", 0)

    fun advanceShuffle(context: Context) {
        val list = getShuffleUris(context)
        if (list.size <= 1) return
        val next = (getShuffleIndex(context) + 1) % list.size
        context.getSharedPreferences("ios_wallpaper_shuffle", Context.MODE_PRIVATE)
            .edit().putInt("idx", next).apply()
    }

    private fun darken(color: Int, factor: Float): Int {
        val r = (Color.red(color) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * factor).toInt().coerceIn(0, 255)
        return Color.argb(255, r, g, b)
    }

    private fun splitEmojis(input: String): List<String> {
        val out = mutableListOf<String>()
        var i = 0
        while (i < input.length) {
            val cp = input.codePointAt(i)
            val charCount = Character.charCount(cp)
            val token = input.substring(i, i + charCount)
            if (token.isNotBlank()) out.add(token)
            i += charCount
        }
        return if (out.isEmpty()) listOf("✨") else out
    }
}
