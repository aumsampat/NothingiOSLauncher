package com.aum.nothingioslauncher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.BatteryManager
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.text.format.DateUtils
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.WindowCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class IosLockScreenActivity : AppCompatActivity(), IslandStateBus.Listener, SensorEventListener {

    private lateinit var rootLock: View
    private lateinit var lockContentWrapper: LinearLayout
    private lateinit var lockWallpaperImage: ImageView
    private lateinit var lockDepthVeil: View
    private lateinit var txtDate: TextView
    private lateinit var txtClock: TextView
    private lateinit var txtWidget1: TextView
    private lateinit var txtWidget2: TextView
    private lateinit var txtTopBattery: TextView

    private lateinit var mediaCard: LinearLayout
    private lateinit var imgMediaArt: ImageView
    private lateinit var txtMediaTitle: TextView
    private lateinit var txtMediaArtist: TextView
    private lateinit var btnMediaPrev: ImageButton
    private lateinit var btnMediaPlay: ImageButton
    private lateinit var btnMediaNext: ImageButton

    private lateinit var notifAccessPrompt: LinearLayout
    private lateinit var rvNotifications: RecyclerView
    private lateinit var btnClearAll: TextView
    private lateinit var btnBottomLeft: TextView
    private lateinit var btnBottomRight: TextView

    private lateinit var galleryOverlay: LinearLayout
    private lateinit var galleryStrip: LinearLayout
    private lateinit var btnGalleryFocus: TextView

    private lateinit var customizePanel: LinearLayout
    private lateinit var seekClockHeight: SeekBar
    private lateinit var btnToggleClockGlass: TextView
    private lateinit var btnToggleDepth: TextView
    private lateinit var btnSwapLeftShortcut: TextView
    private lateinit var btnSwapRightShortcut: TextView

    private lateinit var notifAdapter: LockNotifAdapter
    private val clockHandler = Handler(Looper.getMainLooper())
    private var torchOn = false
    private var dragStartY = 0f
    private var isGalleryMode = false
    private var currentBatteryPct = 100
    private var currentCharging = false
    private var currentSteps = 0

    private lateinit var lockSensorManager: SensorManager
    private lateinit var activeProfile: LockScreenProfile

    private val widgetCycle = listOf("battery", "storage", "steps", "focus", "calendar")
    private val shortcutCycle = listOf("torch", "camera", "standby", "wallpapers", "focus")

    private val clockTicker = object : Runnable {
        override fun run() {
            updateClock()
            clockHandler.postDelayed(this, 1000L)
        }
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            updateBatteryInfo(intent)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        HardwareAccelerator.lockMaxRefreshRate(this)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_lock_screen)

        rootLock = findViewById(R.id.lockRoot)
        lockContentWrapper = findViewById(R.id.lockContentWrapper)
        lockWallpaperImage = findViewById(R.id.lockWallpaperImage)
        lockDepthVeil = findViewById(R.id.lockDepthVeil)
        txtDate = findViewById(R.id.txtLockDate)
        txtClock = findViewById(R.id.txtLockClock)
        txtWidget1 = findViewById(R.id.txtLockBatteryWidget)
        txtWidget2 = findViewById(R.id.txtLockStorageWidget)
        txtTopBattery = findViewById(R.id.txtLockTopBattery)

        mediaCard = findViewById(R.id.lockMediaCard)
        imgMediaArt = findViewById(R.id.imgLockMediaArt)
        txtMediaTitle = findViewById(R.id.txtLockMediaTitle)
        txtMediaArtist = findViewById(R.id.txtLockMediaArtist)
        btnMediaPrev = findViewById(R.id.btnLockMediaPrev)
        btnMediaPlay = findViewById(R.id.btnLockMediaPlay)
        btnMediaNext = findViewById(R.id.btnLockMediaNext)

        notifAccessPrompt = findViewById(R.id.lockNotifAccessPrompt)
        rvNotifications = findViewById(R.id.rvLockNotifications)
        btnClearAll = findViewById(R.id.btnLockClearAll)
        btnBottomLeft = findViewById(R.id.btnLockLeftShortcut)
        btnBottomRight = findViewById(R.id.btnLockRightShortcut)

        galleryOverlay = findViewById(R.id.lockGalleryOverlay)
        galleryStrip = findViewById(R.id.lockGalleryStrip)
        btnGalleryFocus = findViewById(R.id.btnLockGalleryFocus)

        customizePanel = findViewById(R.id.lockCustomizePanel)
        seekClockHeight = findViewById(R.id.seekLockClockHeight)
        btnToggleClockGlass = findViewById(R.id.btnToggleClockGlass)
        btnToggleDepth = findViewById(R.id.btnToggleDepthEffect)
        btnSwapLeftShortcut = findViewById(R.id.btnSwapLeftShortcut)
        btnSwapRightShortcut = findViewById(R.id.btnSwapRightShortcut)

        lockSensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        activeProfile = LockScreenStore.getActiveProfile(this)

        HardwareAccelerator.SpringPhysics.attachPressSpring(btnBottomLeft, 0.88f)
        HardwareAccelerator.SpringPhysics.attachPressSpring(btnBottomRight, 0.88f)

        notifAdapter = LockNotifAdapter(
            onOpen = { item ->
                HardwareAccelerator.Taptic.click(this)
                try { item.contentIntent?.send() } catch (_: Exception) {}
                finish()
            },
            onDismiss = { item ->
                HardwareAccelerator.Taptic.tick(this)
                IslandStateBus.dismiss(item.key)
            }
        )
        rvNotifications.layoutManager = LinearLayoutManager(this)
        rvNotifications.adapter = notifAdapter

        findViewById<TextView>(R.id.btnEnableLockNotifs).setOnClickListener {
            IslandStateBus.openNotificationAccessSettings(this)
        }
        btnClearAll.setOnClickListener {
            HardwareAccelerator.Taptic.thud(this)
            IslandStateBus.clearAll()
        }

        btnMediaPrev.setOnClickListener { HardwareAccelerator.Taptic.tick(this); IslandStateBus.mediaPrev(this) }
        btnMediaPlay.setOnClickListener { HardwareAccelerator.Taptic.click(this); IslandStateBus.mediaPlayPause(this) }
        btnMediaNext.setOnClickListener { HardwareAccelerator.Taptic.tick(this); IslandStateBus.mediaNext(this) }

        btnBottomLeft.setOnClickListener { runShortcutAction(activeProfile.bottomLeftAction) }
        btnBottomRight.setOnClickListener { runShortcutAction(activeProfile.bottomRightAction) }

        // Tap widgets to cycle live widget types
        txtWidget1.setOnClickListener {
            HardwareAccelerator.Taptic.tick(this)
            val next = widgetCycle[(widgetCycle.indexOf(activeProfile.widget1) + 1) % widgetCycle.size]
            updateActiveProfile(activeProfile.copy(widget1 = next))
        }
        txtWidget2.setOnClickListener {
            HardwareAccelerator.Taptic.tick(this)
            val next = widgetCycle[(widgetCycle.indexOf(activeProfile.widget2) + 1) % widgetCycle.size]
            updateActiveProfile(activeProfile.copy(widget2 = next))
        }

        // Long-press clock/date opens iPhone Lock Screen Gallery Switcher!
        txtClock.setOnLongClickListener {
            HardwareAccelerator.Taptic.thud(this)
            enterGalleryMode()
            true
        }
        txtDate.setOnLongClickListener {
            HardwareAccelerator.Taptic.thud(this)
            enterGalleryMode()
            true
        }

        setupGalleryControls()
        setupCustomizerControls()
        setupSwipeUpToUnlock()
        updateClock()
        applyProfileToUi()
    }

    private fun setupGalleryControls() {
        findViewById<TextView>(R.id.btnLockGalleryCustomize).setOnClickListener {
            HardwareAccelerator.Taptic.click(this)
            exitGalleryMode()
            customizePanel.visibility = View.VISIBLE
        }
        findViewById<TextView>(R.id.btnLockGalleryAdd).setOnClickListener {
            HardwareAccelerator.Taptic.click(this)
            activeProfile = LockScreenStore.createNewProfile(this)
            applyProfileToUi()
            renderGalleryStrip()
            Toast.makeText(this, "Created ${activeProfile.name}", Toast.LENGTH_SHORT).show()
        }
        findViewById<TextView>(R.id.btnLockGalleryDelete).setOnClickListener {
            val all = LockScreenStore.getProfiles(this)
            if (all.size <= 1) {
                Toast.makeText(this, "Keep at least one Lock Screen", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            HardwareAccelerator.Taptic.thud(this)
            LockScreenStore.deleteProfile(this, activeProfile.id)
            activeProfile = LockScreenStore.getActiveProfile(this)
            applyProfileToUi()
            renderGalleryStrip()
        }
        btnGalleryFocus.setOnClickListener {
            HardwareAccelerator.Taptic.click(this)
            val allFocus = IosThemeEngine.FocusMode.values()
            val nextOrd = (activeProfile.linkedFocusOrdinal + 1) % allFocus.size
            updateActiveProfile(activeProfile.copy(linkedFocusOrdinal = nextOrd))
            IosThemeEngine.setFocusMode(this, allFocus[nextOrd])
            updateGalleryFocusLabel()
        }
        findViewById<TextView>(R.id.btnLockGalleryDone).setOnClickListener {
            HardwareAccelerator.Taptic.tick(this)
            exitGalleryMode()
        }
    }

    private fun enterGalleryMode() {
        isGalleryMode = true
        customizePanel.visibility = View.GONE
        galleryOverlay.visibility = View.VISIBLE
        HardwareAccelerator.SpringPhysics.springScale(lockContentWrapper, 0.78f, stiffness = 340f, damping = 0.72f)
        renderGalleryStrip()
        updateGalleryFocusLabel()
    }

    private fun exitGalleryMode() {
        isGalleryMode = false
        galleryOverlay.visibility = View.GONE
        HardwareAccelerator.SpringPhysics.springScale(lockContentWrapper, 1.0f, stiffness = 360f, damping = 0.76f)
    }

    private fun updateGalleryFocusLabel() {
        val allFocus = IosThemeEngine.FocusMode.values()
        val f = allFocus.getOrElse(activeProfile.linkedFocusOrdinal) { IosThemeEngine.FocusMode.OFF }
        btnGalleryFocus.text = "Focus: ${f.icon} ${f.label}"
    }

    private fun renderGalleryStrip() {
        galleryStrip.removeAllViews()
        val profiles = LockScreenStore.getProfiles(this)
        val d = resources.displayMetrics.density
        for (p in profiles) {
            val isSel = p.id == activeProfile.id
            val pill = TextView(this).apply {
                text = p.name
                textSize = 12f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                setBackgroundResource(if (isSel) R.drawable.cc_pill_active else R.drawable.bg_lock_notif_card)
                setPadding((14 * d).toInt(), (9 * d).toInt(), (14 * d).toInt(), (9 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = (8 * d).toInt() }
            }
            pill.setOnClickListener {
                HardwareAccelerator.Taptic.click(this)
                LockScreenStore.setActiveProfileId(this, p.id)
                activeProfile = p
                val focusAll = IosThemeEngine.FocusMode.values()
                IosThemeEngine.setFocusMode(this, focusAll.getOrElse(p.linkedFocusOrdinal) { IosThemeEngine.FocusMode.OFF })
                applyProfileToUi()
                renderGalleryStrip()
                updateGalleryFocusLabel()
            }
            galleryStrip.addView(pill)
        }
    }

    private fun setupCustomizerControls() {
        findViewById<TextView>(R.id.btnFontBold).setOnClickListener { setClockFont(0) }
        findViewById<TextView>(R.id.btnFontRegular).setOnClickListener { setClockFont(1) }
        findViewById<TextView>(R.id.btnFontThin).setOnClickListener { setClockFont(2) }
        findViewById<TextView>(R.id.btnFontSerif).setOnClickListener { setClockFont(3) }
        findViewById<TextView>(R.id.btnFontCondensed).setOnClickListener { setClockFont(4) }
        findViewById<TextView>(R.id.btnFontMono).setOnClickListener { setClockFont(5) }

        findViewById<View>(R.id.colorWhite).setOnClickListener { setClockColor("#FFFFFF") }
        findViewById<View>(R.id.colorIce).setOnClickListener { setClockColor("#A8D8FF") }
        findViewById<View>(R.id.colorGold).setOnClickListener { setClockColor("#FFD60A") }
        findViewById<View>(R.id.colorMint).setOnClickListener { setClockColor("#64F4AC") }
        findViewById<View>(R.id.colorCoral).setOnClickListener { setClockColor("#FF7A8A") }
        findViewById<View>(R.id.colorLavender).setOnClickListener { setClockColor("#D0B4FF") }

        seekClockHeight.max = 44 // 68sp .. 112sp
        seekClockHeight.progress = (activeProfile.clockSizeSp - 68).coerceIn(0, 44)
        seekClockHeight.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                val sz = 68 + progress
                txtClock.textSize = sz.toFloat()
                updateActiveProfile(activeProfile.copy(clockSizeSp = sz), reloadWallpaper = false)
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) { HardwareAccelerator.Taptic.tick(this@IosLockScreenActivity) }
        })

        btnToggleClockGlass.setOnClickListener {
            HardwareAccelerator.Taptic.tick(this)
            updateActiveProfile(activeProfile.copy(clockGlassMode = !activeProfile.clockGlassMode), reloadWallpaper = false)
        }
        btnToggleDepth.setOnClickListener {
            HardwareAccelerator.Taptic.tick(this)
            updateActiveProfile(activeProfile.copy(depthEffect = !activeProfile.depthEffect), reloadWallpaper = false)
        }
        btnSwapLeftShortcut.setOnClickListener {
            HardwareAccelerator.Taptic.tick(this)
            val next = shortcutCycle[(shortcutCycle.indexOf(activeProfile.bottomLeftAction) + 1) % shortcutCycle.size]
            updateActiveProfile(activeProfile.copy(bottomLeftAction = next), reloadWallpaper = false)
        }
        btnSwapRightShortcut.setOnClickListener {
            HardwareAccelerator.Taptic.tick(this)
            val next = shortcutCycle[(shortcutCycle.indexOf(activeProfile.bottomRightAction) + 1) % shortcutCycle.size]
            updateActiveProfile(activeProfile.copy(bottomRightAction = next), reloadWallpaper = false)
        }
        findViewById<TextView>(R.id.btnLockOpenWallpapers).setOnClickListener {
            HardwareAccelerator.Taptic.click(this)
            customizePanel.visibility = View.GONE
            startActivity(Intent(this, IosWallpaperStudioActivity::class.java))
        }
        findViewById<TextView>(R.id.btnDoneCustomize).setOnClickListener {
            HardwareAccelerator.Taptic.click(this)
            customizePanel.visibility = View.GONE
        }
    }

    private fun setClockFont(idx: Int) {
        HardwareAccelerator.Taptic.tick(this)
        updateActiveProfile(activeProfile.copy(clockFontIdx = idx), reloadWallpaper = false)
    }

    private fun setClockColor(hex: String) {
        HardwareAccelerator.Taptic.tick(this)
        updateActiveProfile(activeProfile.copy(clockColorHex = hex), reloadWallpaper = false)
    }

    private fun updateActiveProfile(updated: LockScreenProfile, reloadWallpaper: Boolean = false) {
        activeProfile = updated
        LockScreenStore.upsertProfile(this, updated)
        applyProfileToUi(reloadWallpaper = reloadWallpaper)
    }

    private fun applyProfileToUi(reloadWallpaper: Boolean = true) {
        if (reloadWallpaper) {
            val bmp = WallpaperEngine.loadBitmapForProfile(this, activeProfile)
            if (bmp != null) lockWallpaperImage.setImageBitmap(bmp)
        }

        val baseColor = try { Color.parseColor(activeProfile.clockColorHex) } catch (_: Exception) { Color.WHITE }
        val clockColor = if (activeProfile.clockGlassMode) {
            Color.argb(188, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))
        } else {
            baseColor
        }
        txtClock.setTextColor(clockColor)
        txtDate.setTextColor(clockColor)

        val notifsCount = IslandStateBus.notifications.size
        val adaptiveSize = if (notifsCount >= 3) {
            (activeProfile.clockSizeSp - 14).coerceAtLeast(62)
        } else {
            activeProfile.clockSizeSp
        }
        txtClock.textSize = adaptiveSize.toFloat()

        txtClock.typeface = when (activeProfile.clockFontIdx) {
            1 -> ResourcesCompat.getFont(this, R.font.ios_font_regular) ?: Typeface.SANS_SERIF
            2 -> ResourcesCompat.getFont(this, R.font.ios_font_light) ?: Typeface.create("sans-serif-light", Typeface.NORMAL)
            3 -> ResourcesCompat.getFont(this, R.font.ios_font_serif) ?: Typeface.SERIF
            4 -> ResourcesCompat.getFont(this, R.font.ios_font_condensed) ?: Typeface.create("sans-serif-condensed", Typeface.BOLD)
            5 -> ResourcesCompat.getFont(this, R.font.ios_font_mono) ?: Typeface.MONOSPACE
            else -> ResourcesCompat.getFont(this, R.font.ios_font_bold) ?: Typeface.DEFAULT_BOLD
        }

        lockDepthVeil.visibility = if (activeProfile.depthEffect) View.VISIBLE else View.GONE
        btnToggleClockGlass.text = if (activeProfile.clockGlassMode) "Glass Clock: ON" else "Glass Clock: OFF"
        btnToggleDepth.text = if (activeProfile.depthEffect) "Depth 3D: ON" else "Depth 3D: OFF"

        btnBottomLeft.text = shortcutIcon(activeProfile.bottomLeftAction)
        btnBottomRight.text = shortcutIcon(activeProfile.bottomRightAction)
        btnSwapLeftShortcut.text = "Left: ${activeProfile.bottomLeftAction.replaceFirstChar { it.uppercase() }}"
        btnSwapRightShortcut.text = "Right: ${activeProfile.bottomRightAction.replaceFirstChar { it.uppercase() }}"

        if (activeProfile.bottomRightAction == "camera") {
            btnBottomRight.visibility = if (IosThemeEngine.isLockCameraEnabled(this)) View.VISIBLE else View.INVISIBLE
        } else {
            btnBottomRight.visibility = View.VISIBLE
        }

        renderWidgetPill(txtWidget1, activeProfile.widget1)
        renderWidgetPill(txtWidget2, activeProfile.widget2)
    }

    private fun shortcutIcon(action: String): String = when (action) {
        "torch" -> if (torchOn) "🔦" else "⚡"
        "camera" -> "📷"
        "standby" -> "🕒"
        "wallpapers" -> "🖼"
        "focus" -> "🌙"
        else -> "✨"
    }

    private fun runShortcutAction(action: String) {
        HardwareAccelerator.Taptic.click(this)
        when (action) {
            "torch" -> toggleTorch()
            "camera" -> startActivity(Intent(this, IosCameraActivity::class.java))
            "standby" -> startActivity(Intent(this, StandByActivity::class.java))
            "wallpapers" -> startActivity(Intent(this, IosWallpaperStudioActivity::class.java))
            "focus" -> {
                val allF = IosThemeEngine.FocusMode.values(); val next = allF[(IosThemeEngine.getFocusMode(this).ordinal + 1) % allF.size]; IosThemeEngine.setFocusMode(this, next)
                renderWidgetPill(txtWidget1, activeProfile.widget1)
                renderWidgetPill(txtWidget2, activeProfile.widget2)
                Toast.makeText(this, "Focus: ${next.icon} ${next.label}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun renderWidgetPill(tv: TextView, kind: String) {
        tv.text = when (kind) {
            "battery" -> "${if (currentCharging) "⚡" else "🔋"} $currentBatteryPct%"
            "storage" -> getStorageLabel()
            "steps" -> "👟 $currentSteps steps"
            "focus" -> {
                val f = IosThemeEngine.getFocusMode(this)
                "${f.icon} ${f.label}"
            }
            "calendar" -> SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date())
            else -> "⚡ $currentBatteryPct%"
        }
    }

    private fun setupSwipeUpToUnlock() {
        rootLock.setOnTouchListener { _, event ->
            if (isGalleryMode || customizePanel.visibility == View.VISIBLE) return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dragStartY = event.rawY
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = event.rawY - dragStartY
                    if (dy < 0) {
                        lockContentWrapper.translationY = dy * 0.55f
                        lockContentWrapper.alpha = (1f - (abs(dy) / 680f)).coerceIn(0.25f, 1f)
                    }
                    false
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val dy = event.rawY - dragStartY
                    if (dy < -210f) {
                        HardwareAccelerator.Taptic.success(this)
                        finish()
                    } else {
                        HardwareAccelerator.SpringPhysics.springTranslationY(lockContentWrapper, 0f, stiffness = 420f, damping = 0.72f)
                        lockContentWrapper.animate().alpha(1f).setDuration(180).start()
                    }
                    false
                }
                else -> false
            }
        }
    }

    override fun onResume() {
        super.onResume()
        activeProfile = LockScreenStore.getActiveProfile(this)
        if (activeProfile.wallpaperType == "shuffle") {
            WallpaperEngine.advanceShuffle(this)
        }
        IslandStateBus.addListener(this)
        clockHandler.post(clockTicker)
        val batIntent = registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        updateBatteryInfo(batIntent)
        applyProfileToUi(reloadWallpaper = true)
        onIslandDataChanged()

        lockSensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)?.let {
            lockSensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
        lockSensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)?.let {
            lockSensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
    }

    override fun onPause() {
        super.onPause()
        IslandStateBus.removeListener(this)
        clockHandler.removeCallbacks(clockTicker)
        lockSensorManager.unregisterListener(this)
        try { unregisterReceiver(batteryReceiver) } catch (_: Exception) {}
    }

    override fun onIslandDataChanged() {
        val hasAccess = IslandStateBus.isNotificationAccessEnabled(this)
        notifAccessPrompt.visibility = if (hasAccess) View.GONE else View.VISIBLE

        val items = IslandStateBus.notifications
        notifAdapter.submit(items)
        btnClearAll.visibility = if (items.isNotEmpty()) View.VISIBLE else View.GONE
        applyProfileToUi(reloadWallpaper = false)

        val media = IslandStateBus.mediaState
        if (media.title.isNotEmpty() || media.isPlaying) {
            mediaCard.visibility = View.VISIBLE
            txtMediaTitle.text = media.title.ifEmpty { "Now Playing" }
            txtMediaArtist.text = media.artist.ifEmpty { media.packageName }
            if (media.albumArt != null) {
                imgMediaArt.setImageBitmap(media.albumArt)
            } else {
                imgMediaArt.setImageResource(android.R.drawable.ic_media_play)
            }
            btnMediaPlay.setImageResource(
                if (media.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
            )
        } else {
            mediaCard.visibility = View.GONE
        }
    }

    private fun updateClock() {
        val now = Date()
        txtClock.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
        txtDate.text = SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(now)
    }

    private fun updateBatteryInfo(intent: Intent?) {
        if (intent == null) return
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        currentBatteryPct = if (level >= 0 && scale > 0) (level * 100) / scale else 100
        currentCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        txtTopBattery.text = if (currentCharging) "⚡ $currentBatteryPct%" else "$currentBatteryPct%"
        renderWidgetPill(txtWidget1, activeProfile.widget1)
        renderWidgetPill(txtWidget2, activeProfile.widget2)
    }

    private fun getStorageLabel(): String {
        return try {
            val stat = StatFs(Environment.getDataDirectory().path)
            val freeGb = stat.availableBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
            String.format(Locale.US, "%.1f GB Free", freeGb)
        } catch (_: Exception) {
            "Storage OK"
        }
    }

    private fun toggleTorch() {
        try {
            val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val backId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return
            torchOn = !torchOn
            cm.setTorchMode(backId, torchOn)
            btnBottomLeft.text = shortcutIcon(activeProfile.bottomLeftAction)
            btnBottomRight.text = shortcutIcon(activeProfile.bottomRightAction)
        } catch (_: Exception) {
            Toast.makeText(this, "Flashlight unavailable", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return
        when (event.sensor.type) {
            Sensor.TYPE_GRAVITY -> {
                if (!activeProfile.depthEffect) return
                val shiftX = (-event.values[0] * 2.2f).coerceIn(-16f, 16f)
                val shiftY = ((event.values[1] - 6.5f) * 1.4f).coerceIn(-12f, 12f)
                txtClock.translationX = shiftX
                txtClock.translationY = shiftY
                txtDate.translationX = shiftX * 0.65f
                txtDate.translationY = shiftY * 0.65f
                lockWallpaperImage.translationX = -shiftX * 1.25f
                lockWallpaperImage.translationY = -shiftY * 1.25f
            }
            Sensor.TYPE_STEP_COUNTER -> {
                currentSteps = event.values[0].toInt()
                if (activeProfile.widget1 == "steps") renderWidgetPill(txtWidget1, "steps")
                if (activeProfile.widget2 == "steps") renderWidgetPill(txtWidget2, "steps")
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    class LockNotifAdapter(
        private val onOpen: (LiveNotificationItem) -> Unit,
        private val onDismiss: (LiveNotificationItem) -> Unit
    ) : RecyclerView.Adapter<LockNotifAdapter.VH>() {

        private var items: List<LiveNotificationItem> = emptyList()

        fun submit(newItems: List<LiveNotificationItem>) {
            items = newItems
            notifyDataSetChanged()
        }

        class VH(v: View) : RecyclerView.ViewHolder(v) {
            val icon: ImageView = v.findViewById(R.id.imgNotifIcon)
            val app: TextView = v.findViewById(R.id.txtNotifApp)
            val time: TextView = v.findViewById(R.id.txtNotifTime)
            val title: TextView = v.findViewById(R.id.txtNotifTitle)
            val body: TextView = v.findViewById(R.id.txtNotifBody)
            val btnDismiss: TextView = v.findViewById(R.id.btnNotifDismiss)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_lock_notification, parent, false)
            return VH(v)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            holder.app.text = item.appName
            holder.time.text = DateUtils.getRelativeTimeSpanString(
                item.timestamp,
                System.currentTimeMillis(),
                DateUtils.MINUTE_IN_MILLIS
            )
            holder.title.text = item.title
            holder.body.text = item.text
            holder.body.visibility = if (item.text.isNotEmpty()) View.VISIBLE else View.GONE
            if (item.icon != null) {
                holder.icon.setImageBitmap(item.icon)
            } else {
                holder.icon.setImageResource(android.R.drawable.ic_dialog_info)
            }
            holder.itemView.setOnClickListener { onOpen(item) }
            holder.btnDismiss.setOnClickListener { onDismiss(item) }
        }

        override fun getItemCount(): Int = items.size
    }
}
