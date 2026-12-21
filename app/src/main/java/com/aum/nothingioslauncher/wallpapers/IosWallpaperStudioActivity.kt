package com.aum.nothingioslauncher

import android.app.WallpaperManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class IosWallpaperStudioActivity : AppCompatActivity() {

    private lateinit var imgPreview: ImageView
    private lateinit var txtPreviewTime: TextView
    private lateinit var txtPreviewDate: TextView
    private lateinit var txtWallpaperTitle: TextView
    private lateinit var stripContainer: LinearLayout
    private lateinit var emojiControlsRow: LinearLayout
    private lateinit var editEmojiInput: EditText
    private lateinit var btnEmojiPattern: TextView
    private lateinit var btnEmojiBg: TextView
    private lateinit var btnBlurHomeToggle: TextView
    private lateinit var shuffleControlsRow: LinearLayout
    private lateinit var txtShuffleCount: TextView

    private lateinit var tabCollections: TextView
    private lateinit var tabGradient: TextView
    private lateinit var tabEmoji: TextView
    private lateinit var tabPhotos: TextView

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    private var activeTab = 0 // 0=Collections, 1=Gradient, 2=Emoji, 3=Photos/Shuffle
    private var blurHomeEnabled = true
    private var isApplying = false

    private var currentType = "preset"
    private var currentValue = "liquid_glass"
    private var currentBitmap: Bitmap? = null

    private var emojiPatternIdx = WallpaperEngine.EMOJI_PATTERN_DIAGONAL
    private val emojiBgColors = listOf(
        0xFF152038.toInt() to "Navy",
        0xFF2B1238.toInt() to "Plum",
        0xFF0E2C24.toInt() to "Pine",
        0xFF3A1A1F.toInt() to "Ruby",
        0xFF1C1C1E.toInt() to "Slate"
    )
    private var emojiBgIdx = 0

    private val singlePhotoPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {}
            loadSinglePhotoPreview(uri)
        }
    }

    private val shufflePhotoPicker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { uri ->
                try {
                    contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (_: Exception) {}
                WallpaperEngine.addShuffleUri(this, uri.toString())
            }
            updateShuffleUi()
            currentType = "shuffle"
            currentValue = "shuffle"
            loadSinglePhotoPreview(uris.first(), keepAsShuffle = true)
            Toast.makeText(this, "Added ${uris.size} photo(s) to Photo Shuffle", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        HardwareAccelerator.lockMaxRefreshRate(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_wallpaper_studio)

        imgPreview = findViewById(R.id.wpPreviewImage)
        txtPreviewTime = findViewById(R.id.wpPreviewClock)
        txtPreviewDate = findViewById(R.id.wpPreviewDate)
        txtWallpaperTitle = findViewById(R.id.wpSelectedTitle)
        stripContainer = findViewById(R.id.wpThumbnailStrip)
        emojiControlsRow = findViewById(R.id.wpEmojiControlsRow)
        editEmojiInput = findViewById(R.id.wpEmojiInput)
        btnEmojiPattern = findViewById(R.id.btnWpEmojiPattern)
        btnEmojiBg = findViewById(R.id.btnWpEmojiBg)
        btnBlurHomeToggle = findViewById(R.id.btnWpBlurHome)
        shuffleControlsRow = findViewById(R.id.wpShuffleControlsRow)
        txtShuffleCount = findViewById(R.id.txtWpShuffleCount)

        tabCollections = findViewById(R.id.tabWpCollections)
        tabGradient = findViewById(R.id.tabWpGradient)
        tabEmoji = findViewById(R.id.tabWpEmoji)
        tabPhotos = findViewById(R.id.tabWpPhotos)

        val now = Date()
        txtPreviewTime.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
        txtPreviewDate.text = SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(now)

        findViewById<TextView>(R.id.btnWpClose).setOnClickListener {
            HardwareAccelerator.Taptic.tick(this)
            finish()
        }
        findViewById<TextView>(R.id.btnWpPickPhoto).setOnClickListener {
            HardwareAccelerator.Taptic.tick(this)
            singlePhotoPicker.launch(arrayOf("image/*"))
        }

        tabCollections.setOnClickListener { switchTab(0) }
        tabGradient.setOnClickListener { switchTab(1) }
        tabEmoji.setOnClickListener { switchTab(2) }
        tabPhotos.setOnClickListener { switchTab(3) }

        findViewById<TextView>(R.id.btnWpEmojiRender).setOnClickListener {
            HardwareAccelerator.Taptic.click(this)
            renderEmojiPreview()
        }
        btnEmojiPattern.setOnClickListener {
            HardwareAccelerator.Taptic.tick(this)
            emojiPatternIdx = (emojiPatternIdx + 1) % 3
            btnEmojiPattern.text = when (emojiPatternIdx) {
                WallpaperEngine.EMOJI_PATTERN_GRID -> "Grid"
                WallpaperEngine.EMOJI_PATTERN_DIAGONAL -> "Diagonal"
                else -> "Spiral"
            }
            renderEmojiPreview()
        }
        btnEmojiBg.setOnClickListener {
            HardwareAccelerator.Taptic.tick(this)
            emojiBgIdx = (emojiBgIdx + 1) % emojiBgColors.size
            btnEmojiBg.text = emojiBgColors[emojiBgIdx].second
            renderEmojiPreview()
        }

        findViewById<TextView>(R.id.btnWpAddShuffle).setOnClickListener {
            HardwareAccelerator.Taptic.tick(this)
            shufflePhotoPicker.launch(arrayOf("image/*"))
        }
        findViewById<TextView>(R.id.btnWpClearShuffle).setOnClickListener {
            HardwareAccelerator.Taptic.tick(this)
            WallpaperEngine.clearShuffleUris(this)
            updateShuffleUi()
        }

        btnBlurHomeToggle.setOnClickListener {
            HardwareAccelerator.Taptic.tick(this)
            blurHomeEnabled = !blurHomeEnabled
            btnBlurHomeToggle.text = if (blurHomeEnabled) "Home Blur: ON" else "Home Blur: OFF"
        }

        findViewById<TextView>(R.id.btnWpApplyHome).setOnClickListener {
            applyCurrent(WallpaperManager.FLAG_SYSTEM, saveToLockProfile = false)
        }
        findViewById<TextView>(R.id.btnWpApplyLock).setOnClickListener {
            applyCurrent(WallpaperManager.FLAG_LOCK, saveToLockProfile = true)
        }
        findViewById<TextView>(R.id.btnWpApplyBoth).setOnClickListener {
            applyCurrent(WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK, saveToLockProfile = true)
        }

        switchTab(0)
        selectPreset(WallpaperEngine.PRESETS.first())
    }

    private fun switchTab(tab: Int) {
        HardwareAccelerator.Taptic.tick(this)
        activeTab = tab
        val tabs = listOf(tabCollections, tabGradient, tabEmoji, tabPhotos)
        tabs.forEachIndexed { idx, tv ->
            tv.setBackgroundResource(if (idx == tab) R.drawable.cc_pill_active else R.drawable.bg_lock_notif_card)
        }
        emojiControlsRow.visibility = if (tab == 2) View.VISIBLE else View.GONE
        shuffleControlsRow.visibility = if (tab == 3) View.VISIBLE else View.GONE

        when (tab) {
            0 -> buildCollectionsStrip()
            1 -> buildGradientStrip()
            2 -> {
                stripContainer.removeAllViews()
                renderEmojiPreview()
            }
            3 -> {
                stripContainer.removeAllViews()
                updateShuffleUi()
            }
        }
    }

    private fun buildCollectionsStrip() {
        stripContainer.removeAllViews()
        val d = resources.displayMetrics.density
        for (preset in WallpaperEngine.PRESETS) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = (8 * d).toInt() }
            }
            val iv = ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams((58 * d).toInt(), (92 * d).toInt())
                scaleType = ImageView.ScaleType.CENTER_CROP
                setImageResource(preset.resId)
                background = getDrawable(R.drawable.bg_lock_notif_card)
                clipToOutline = true
                setPadding(2, 2, 2, 2)
            }
            val lbl = TextView(this).apply {
                text = preset.title
                textSize = 10f
                setTextColor(0xE6FFFFFF.toInt())
                setPadding(0, (3 * d).toInt(), 0, 0)
            }
            card.addView(iv)
            card.addView(lbl)
            card.setOnClickListener {
                HardwareAccelerator.Taptic.tick(this)
                selectPreset(preset)
            }
            stripContainer.addView(card)
        }
    }

    private fun buildGradientStrip() {
        stripContainer.removeAllViews()
        val d = resources.displayMetrics.density
        for (grad in WallpaperEngine.GRADIENTS) {
            val pill = TextView(this).apply {
                text = grad.title
                textSize = 12f
                setTextColor(0xFFFFFFFF.toInt())
                gravity = Gravity.CENTER
                setBackgroundResource(R.drawable.bg_lock_notif_card)
                setPadding((14 * d).toInt(), (10 * d).toInt(), (14 * d).toInt(), (10 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = (8 * d).toInt() }
            }
            pill.setOnClickListener {
                HardwareAccelerator.Taptic.tick(this)
                selectGradient(grad)
            }
            stripContainer.addView(pill)
        }
        selectGradient(WallpaperEngine.GRADIENTS.first())
    }

    private fun selectPreset(preset: WallpaperEngine.Preset) {
        currentType = "preset"
        currentValue = preset.id
        currentBitmap = null
        imgPreview.setImageResource(preset.resId)
        txtWallpaperTitle.text = "${preset.title} · iOS Collection"
    }

    private fun selectGradient(theme: WallpaperEngine.GradientTheme) {
        currentType = "gradient"
        currentValue = theme.id
        txtWallpaperTitle.text = "${theme.title} · Mesh Gradient"
        executor.execute {
            val bmp = WallpaperEngine.renderGradientWallpaper(theme, 540, 1200)
            mainHandler.post {
                currentBitmap = bmp
                imgPreview.setImageBitmap(bmp)
            }
        }
    }

    private fun renderEmojiPreview() {
        val emojis = editEmojiInput.text.toString().ifBlank { "✨🚀💎" }
        val bgColor = emojiBgColors[emojiBgIdx].first
        currentType = "emoji"
        currentValue = "$emojis|$bgColor|$emojiPatternIdx"
        txtWallpaperTitle.text = "Emoji Wallpaper · $emojis"
        executor.execute {
            val bmp = WallpaperEngine.renderEmojiWallpaper(emojis, bgColor, emojiPatternIdx, 540, 1200)
            mainHandler.post {
                currentBitmap = bmp
                imgPreview.setImageBitmap(bmp)
            }
        }
    }

    private fun loadSinglePhotoPreview(uri: Uri, keepAsShuffle: Boolean = false) {
        executor.execute {
            val bmp = try {
                contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            } catch (_: Exception) {
                null
            }
            mainHandler.post {
                if (bmp != null) {
                    currentBitmap = bmp
                    if (!keepAsShuffle) {
                        currentType = "file"
                        currentValue = uri.toString()
                        txtWallpaperTitle.text = "Custom Photo Wallpaper"
                    } else {
                        txtWallpaperTitle.text = "Photo Shuffle Deck (${WallpaperEngine.getShuffleUris(this).size})"
                    }
                    imgPreview.setImageBitmap(bmp)
                }
            }
        }
    }

    private fun updateShuffleUi() {
        val count = WallpaperEngine.getShuffleUris(this).size
        txtShuffleCount.text = if (count == 0) {
            "Photo Shuffle: No photos yet — tap + Add Photos"
        } else {
            "Photo Shuffle active: $count photo(s) (rotates on wake)"
        }
    }

    private fun applyCurrent(flags: Int, saveToLockProfile: Boolean) {
        if (isApplying) return
        isApplying = true
        HardwareAccelerator.Taptic.click(this)
        Toast.makeText(this, "Applying wallpaper...", Toast.LENGTH_SHORT).show()

        val typeSnap = currentType
        val valSnap = currentValue
        val bmpSnap = currentBitmap
        val blurHomeSnap = blurHomeEnabled

        executor.execute {
            try {
                val fullBmp: Bitmap = when (typeSnap) {
                    "preset" -> {
                        val p = WallpaperEngine.PRESETS.find { it.id == valSnap } ?: WallpaperEngine.PRESETS.first()
                        BitmapFactory.decodeResource(resources, p.resId)
                    }
                    "gradient" -> {
                        val g = WallpaperEngine.GRADIENTS.find { it.id == valSnap } ?: WallpaperEngine.GRADIENTS.first()
                        WallpaperEngine.renderGradientWallpaper(g, 1080, 2400)
                    }
                    "emoji" -> {
                        val parts = valSnap.split("|")
                        WallpaperEngine.renderEmojiWallpaper(
                            parts.getOrNull(0) ?: "✨🚀💎",
                            parts.getOrNull(1)?.toIntOrNull() ?: 0xFF152038.toInt(),
                            parts.getOrNull(2)?.toIntOrNull() ?: WallpaperEngine.EMOJI_PATTERN_DIAGONAL,
                            1080, 2400
                        )
                    }
                    else -> {
                        bmpSnap ?: BitmapFactory.decodeResource(resources, R.drawable.wp_ios_liquid_glass)
                    }
                }

                WallpaperEngine.applyToSystem(this, fullBmp, flags, blurHomeSnap)

                if (saveToLockProfile) {
                    val active = LockScreenStore.getActiveProfile(this)
                    val updated = if (typeSnap == "file") {
                        val savedPath = WallpaperEngine.saveProfileWallpaperFile(this, active.id, fullBmp)
                        active.copy(wallpaperType = "file", wallpaperValue = savedPath)
                    } else {
                        active.copy(wallpaperType = typeSnap, wallpaperValue = valSnap)
                    }
                    LockScreenStore.upsertProfile(this, updated)
                }

                if (fullBmp != bmpSnap) fullBmp.recycle()

                mainHandler.post {
                    isApplying = false
                    HardwareAccelerator.Taptic.success(this)
                    val msg = when (flags) {
                        WallpaperManager.FLAG_SYSTEM -> "Home Screen wallpaper updated"
                        WallpaperManager.FLAG_LOCK -> "Lock Screen wallpaper updated"
                        else -> if (blurHomeSnap) "Wallpaper Pair set (Home blurred)" else "Wallpaper Pair set"
                    }
                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                mainHandler.post {
                    isApplying = false
                    Toast.makeText(this, "Wallpaper error: ${e.message ?: "failed"}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        executor.shutdown()
    }
}
