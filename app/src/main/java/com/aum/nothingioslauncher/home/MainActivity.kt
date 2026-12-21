package com.aum.nothingioslauncher

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.provider.CalendarContract
import android.provider.OpenableColumns
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.GestureDetector
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import java.util.Locale
import kotlin.math.abs

class MainActivity : AppCompatActivity(), IslandStateBus.Listener {

    private lateinit var homeViewPager: ViewPager2
    private lateinit var dockContainer: LinearLayout
    private lateinit var pageDotsContainer: LinearLayout
    private lateinit var batteryPill: TextView
    private lateinit var dynamicIslandPill: LinearLayout
    private lateinit var dynamicIslandText: TextView
    private lateinit var islandCompactArt: ImageView
    private lateinit var islandExpandedOverlay: LinearLayout
    private lateinit var islandMediaRow: LinearLayout
    private lateinit var islandMediaArt: ImageView
    private lateinit var islandMediaTitle: TextView
    private lateinit var islandMediaArtist: TextView
    private lateinit var islandMediaPlay: android.widget.ImageButton
    private lateinit var btnIslandEnableNotifs: TextView
    private lateinit var islandNotifsContainer: LinearLayout
    private lateinit var btnIslandWakeToggle: TextView
    private var lockWakeEnabled = false
    private lateinit var liquidGlassOverlay: LinearLayout
    private lateinit var seekLiquidGlass: SeekBar
    private lateinit var btnIslandFocus: TextView
    private lateinit var btnIslandAmbient: TextView
    private lateinit var btnIslandEq: TextView
    private lateinit var btnIslandActionBtn: TextView
    private lateinit var btnToggleLockCamSetting: TextView
    private lateinit var jiggleDoneBtn: TextView
    private lateinit var searchPill: TextView

    private lateinit var spotlightOverlay: LinearLayout
    private lateinit var spotlightInput: EditText
    private lateinit var spotlightCalcResult: TextView
    private lateinit var spotlightRecycler: RecyclerView

    private lateinit var folderOverlay: LinearLayout
    private lateinit var folderOverlayTitle: TextView
    private lateinit var folderOverlayRecycler: RecyclerView

    private lateinit var controlCenterOverlay: ScrollView
    private lateinit var airdropStatusText: TextView
    private lateinit var airdropToggleBtn: TextView
    private lateinit var airdropSelectedFileText: TextView
    private lateinit var airdropPeersContainer: LinearLayout
    private lateinit var airdropEmptyPeersText: TextView
    private lateinit var airdropTransferLog: TextView
    private lateinit var ccFlashlightBtn: TextView
    private lateinit var ccBrightnessSlider: SeekBar
    private lateinit var ccVolumeSlider: SeekBar

    private lateinit var airDropEngine: AirDropEngine
    private var selectedFileUri: Uri? = null
    private var torchEnabled = false
    private var isJiggleMode = false
    private var lastBatteryPct = 100
    private var isCharging = false
    private var totalPagesCount = 2
    private lateinit var backTapDetector: BackTapDetector
    private lateinit var btnToggleLargeIcons: TextView
    private lateinit var btnToggleBackTap: TextView
    private lateinit var btnToggleSystemIsland: TextView

    private var allApps: List<AppInfo> = emptyList()
    private val prefs by lazy { getSharedPreferences("ios_launcher_prefs", Context.MODE_PRIVATE) }

    private val filePickerLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            selectedFileUri = uri
            updateSelectedFileLabel(uri)
        }
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            if (level >= 0 && scale > 0) {
                lastBatteryPct = (level * 100) / scale
                batteryPill.text = if (isCharging) "$lastBatteryPct% +" else "$lastBatteryPct%"
                updateDynamicIsland()
            }
        }
    }

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            loadAppsAndRender()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        HardwareAccelerator.lockMaxRefreshRate(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_main)

        homeViewPager = findViewById(R.id.homeViewPager)
        dockContainer = findViewById(R.id.dockContainer)
        pageDotsContainer = findViewById(R.id.pageDotsContainer)
        batteryPill = findViewById(R.id.batteryPill)
        dynamicIslandPill = findViewById(R.id.dynamicIslandPill)
        dynamicIslandText = findViewById(R.id.dynamicIslandText)
        islandCompactArt = findViewById(R.id.islandCompactArt)
        jiggleDoneBtn = findViewById(R.id.jiggleDoneBtn)
        searchPill = findViewById(R.id.searchPill)

        spotlightOverlay = findViewById(R.id.spotlightOverlay)
        spotlightInput = findViewById(R.id.spotlightInput)
        spotlightCalcResult = findViewById(R.id.spotlightCalcResult)
        spotlightRecycler = findViewById(R.id.spotlightRecycler)

        folderOverlay = findViewById(R.id.folderOverlay)
        folderOverlayTitle = findViewById(R.id.folderOverlayTitle)
        folderOverlayRecycler = findViewById(R.id.folderOverlayRecycler)

        controlCenterOverlay = findViewById(R.id.controlCenterOverlay)
        airdropStatusText = findViewById(R.id.airdropStatusText)
        airdropToggleBtn = findViewById(R.id.airdropToggleBtn)
        airdropSelectedFileText = findViewById(R.id.airdropSelectedFileText)
        airdropPeersContainer = findViewById(R.id.airdropPeersContainer)
        airdropEmptyPeersText = findViewById(R.id.airdropEmptyPeersText)
        airdropTransferLog = findViewById(R.id.airdropTransferLog)
        ccFlashlightBtn = findViewById(R.id.ccFlashlightBtn)
        ccBrightnessSlider = findViewById(R.id.ccBrightnessSlider)
        ccVolumeSlider = findViewById(R.id.ccVolumeSlider)

        val homeContainer = findViewById<LinearLayout>(R.id.homeContainer)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.rootContainer)) { _, insets ->
            val sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            CutoutDetector.saveFromCutout(this, window.decorView.rootWindowInsets?.displayCutout)
            val cutoutMetrics = CutoutDetector.getMetrics(this)
            dynamicIslandPill.post {
                dynamicIslandPill.pivotX = when (cutoutMetrics.position) {
                    CutoutDetector.Position.LEFT -> 0f
                    CutoutDetector.Position.RIGHT -> dynamicIslandPill.width.toFloat()
                    else -> dynamicIslandPill.width / 2f
                }
                dynamicIslandPill.pivotY = dynamicIslandPill.height / 2f
            }
            homeContainer.setPadding(0, sysBars.top, 0, sysBars.bottom)
            spotlightOverlay.setPadding(
                spotlightOverlay.paddingLeft,
                sysBars.top,
                spotlightOverlay.paddingRight,
                sysBars.bottom
            )
            folderOverlay.setPadding(
                folderOverlay.paddingLeft,
                sysBars.top,
                folderOverlay.paddingRight,
                sysBars.bottom
            )
            controlCenterOverlay.setPadding(0, sysBars.top, 0, sysBars.bottom)
            insets
        }

        jiggleDoneBtn.setOnClickListener { setJiggleMode(false) }
        islandExpandedOverlay = findViewById(R.id.islandExpandedOverlay)
        islandMediaRow = findViewById(R.id.islandMediaRow)
        islandMediaArt = findViewById(R.id.islandMediaArt)
        islandMediaTitle = findViewById(R.id.islandMediaTitle)
        islandMediaArtist = findViewById(R.id.islandMediaArtist)
        islandMediaPlay = findViewById(R.id.islandMediaPlay)
        btnIslandEnableNotifs = findViewById(R.id.btnIslandEnableNotifs)
        islandNotifsContainer = findViewById(R.id.islandNotifsContainer)
        btnIslandWakeToggle = findViewById(R.id.btnIslandWakeToggle)

        dynamicIslandPill.setOnClickListener { toggleDynamicIslandExpanded() }
        dynamicIslandPill.setOnLongClickListener { openControlCenter(); true }
        findViewById<TextView>(R.id.btnIslandClose).setOnClickListener { closeDynamicIslandExpanded() }
        findViewById<TextView>(R.id.btnIslandOpenLock).setOnClickListener {
            closeDynamicIslandExpanded()
            startActivity(Intent(this, IosLockScreenActivity::class.java))
        }
        findViewById<TextView>(R.id.btnIslandOpenCam).setOnClickListener {
            closeDynamicIslandExpanded()
            startActivity(Intent(this, IosCameraActivity::class.java))
        }
        findViewById<TextView>(R.id.btnIslandWallpapers).setOnClickListener {
            closeDynamicIslandExpanded()
            HardwareAccelerator.Taptic.click(this)
            startActivity(Intent(this, IosWallpaperStudioActivity::class.java))
        }
        findViewById<TextView>(R.id.btnIslandControlCenter).setOnClickListener {
            closeDynamicIslandExpanded()
            openControlCenter()
        }
        btnIslandEnableNotifs.setOnClickListener {
            IslandStateBus.openNotificationAccessSettings(this)
        }
        findViewById<android.widget.ImageButton>(R.id.islandMediaPrev).setOnClickListener { IslandStateBus.mediaPrev(this) }
        islandMediaPlay.setOnClickListener { IslandStateBus.mediaPlayPause(this) }
        findViewById<android.widget.ImageButton>(R.id.islandMediaNext).setOnClickListener { IslandStateBus.mediaNext(this) }

        lockWakeEnabled = getSharedPreferences("ios_lock_prefs", Context.MODE_PRIVATE).getBoolean("wake_enabled", false)
        updateWakeToggleLabel()
        btnIslandWakeToggle.setOnClickListener { toggleLockWakeService() }

        liquidGlassOverlay = findViewById(R.id.liquidGlassOverlay)
        seekLiquidGlass = findViewById(R.id.seekLiquidGlass)
        btnIslandFocus = findViewById(R.id.btnIslandFocus)
        btnIslandAmbient = findViewById(R.id.btnIslandAmbient)
        btnIslandEq = findViewById(R.id.btnIslandEq)
        btnIslandActionBtn = findViewById(R.id.btnIslandActionBtn)
        btnToggleLockCamSetting = findViewById(R.id.btnToggleLockCamSetting)
        btnToggleLargeIcons = findViewById(R.id.btnToggleLargeIcons)
        btnToggleBackTap = findViewById(R.id.btnToggleBackTap)
        btnToggleSystemIsland = findViewById(R.id.btnToggleSystemIsland)
        backTapDetector = BackTapDetector(this) {
            runOnUiThread { executeActionButton() }
        }
        setupV6HardwareControls()

        setupIos27SuiteControls()
        findViewById<TextView>(R.id.closeFolderOverlayBtn).setOnClickListener {
            folderOverlay.visibility = View.GONE
        }

        airDropEngine = AirDropEngine(
            context = this,
            onPeersUpdated = { renderAirDropPeers(it) },
            onStatusMessage = { msg ->
                airdropTransferLog.text = msg
                updateDynamicIsland(msg)
            }
        )
        airDropEngine.start()

        setupSpotlight()
        setupControlCenter()
        setupSwipeDownGesture()
        setupPageIndicatorCallback()
        loadAppsAndRender()
        handleIncomingShareIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND) {
            @Suppress("DEPRECATION")
            val uri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
            if (uri != null) {
                selectedFileUri = uri
                updateSelectedFileLabel(uri)
                openControlCenter()
                airDropEngine.announcePresence()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        IslandStateBus.addListener(this)
        if (IosThemeEngine.isBackTapEnabled(this)) backTapDetector.start()
        HardwareAccelerator.LiquidGlassRenderer.applyLiquidGlassSurface(dockContainer, (IosThemeEngine.getGlassLevel(this) * 100).toInt(), 32f)
        onIslandDataChanged()
        ContextCompat.registerReceiver(
            this,
            batteryReceiver,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_EXPORTED
        )
        val pkgFilter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(
            this,
            packageReceiver,
            pkgFilter,
            ContextCompat.RECEIVER_EXPORTED
        )
        syncHardwareSliders()
    }

    override fun onPause() {
        super.onPause()
        IslandStateBus.removeListener(this)
        backTapDetector.stop()
        try { unregisterReceiver(batteryReceiver) } catch (_: Exception) {}
        try { unregisterReceiver(packageReceiver) } catch (_: Exception) {}
    }

    override fun onDestroy() {
        super.onDestroy()
        airDropEngine.stop()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            liquidGlassOverlay.visibility == View.VISIBLE -> liquidGlassOverlay.visibility = View.GONE
            islandExpandedOverlay.visibility == View.VISIBLE -> closeDynamicIslandExpanded()
            controlCenterOverlay.visibility == View.VISIBLE -> closeControlCenter()
            folderOverlay.visibility == View.VISIBLE -> folderOverlay.visibility = View.GONE
            spotlightOverlay.visibility == View.VISIBLE -> closeSpotlight()
            isJiggleMode -> setJiggleMode(false)
            homeViewPager.currentItem != 0 -> homeViewPager.setCurrentItem(0, true)
        }
    }

    private fun updateDynamicIsland(customStatus: String? = null) {
        val text = when {
            !customStatus.isNullOrBlank() && (
                customStatus.startsWith("Receiving") ||
                    customStatus.startsWith("AirDrop saved") ||
                    customStatus.startsWith("AirDropping") ||
                    customStatus.startsWith("Sent ")
                ) -> customStatus
            torchEnabled -> "Torch ON  •  Tap to Control"
            isCharging -> "Charging $lastBatteryPct%"
            airDropEngine.isRunning -> "AirDrop Ready"
            else -> "Control Center"
        }
        dynamicIslandText.text = text
    }

    private fun setJiggleMode(enabled: Boolean) {
        isJiggleMode = enabled
        jiggleDoneBtn.visibility = if (enabled) View.VISIBLE else View.GONE
        val current = homeViewPager.currentItem
        renderPages()
        homeViewPager.setCurrentItem(current, false)
    }

    private fun setupControlCenter() {
        batteryPill.setOnClickListener { openControlCenter() }
        findViewById<TextView>(R.id.closeControlCenterBtn).setOnClickListener { closeControlCenter() }

        findViewById<TextView>(R.id.ccWifiBtn).setOnClickListener {
            startActivity(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))
        }
        findViewById<TextView>(R.id.ccBluetoothBtn).setOnClickListener {
            startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        }
        findViewById<TextView>(R.id.ccAirplaneBtn).setOnClickListener {
            startActivity(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS))
        }
        ccFlashlightBtn.setOnClickListener { toggleFlashlight() }

        findViewById<View>(R.id.ccMediaPrev).setOnClickListener { sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }
        findViewById<View>(R.id.ccMediaPlay).setOnClickListener { sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
        findViewById<View>(R.id.ccMediaNext).setOnClickListener { sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) }

        ccVolumeSlider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                val target = (progress * max) / 100
                am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        ccBrightnessSlider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                if (!Settings.System.canWrite(this@MainActivity)) {
                    Toast.makeText(this@MainActivity, "Grant Modify System Settings once for brightness slider", Toast.LENGTH_SHORT).show()
                    startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                        data = Uri.parse("package:$packageName")
                    })
                    return
                }
                Settings.System.putInt(
                    contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                )
                Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, progress.coerceIn(10, 255))
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        airdropToggleBtn.setOnClickListener {
            if (airDropEngine.isRunning) {
                airDropEngine.stop()
                airdropToggleBtn.text = "OFF"
                airdropToggleBtn.setBackgroundResource(R.drawable.cc_pill_inactive)
                airdropStatusText.text = "Receiving: Off"
            } else {
                airDropEngine.start()
                airdropToggleBtn.text = "ON"
                airdropToggleBtn.setBackgroundResource(R.drawable.cc_pill_active)
                airdropStatusText.text = "Receiving: Everyone (Port 53317)"
            }
            updateDynamicIsland()
        }

        findViewById<TextView>(R.id.airdropPickFileBtn).setOnClickListener {
            filePickerLauncher.launch(arrayOf("*/*"))
        }

        findViewById<TextView>(R.id.airdropScanBtn).setOnClickListener {
            if (!airDropEngine.isRunning) airDropEngine.start()
            airDropEngine.announcePresence()
            Toast.makeText(this, "Scanning Wi-Fi for nearby AirDrop/LocalSend devices...", Toast.LENGTH_SHORT).show()
        }
    }

    private fun syncHardwareSliders() {
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            ccVolumeSlider.progress = (cur * 100) / max
        } catch (_: Exception) {}

        try {
            val curBright = Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
            ccBrightnessSlider.progress = curBright.coerceIn(0, 255)
        } catch (_: Exception) {}
    }

    private fun sendMediaKey(keyCode: Int) {
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val now = SystemClock.uptimeMillis()
            am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
            am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
        } catch (_: Exception) {}
    }

    private fun openControlCenter() {
        syncHardwareSliders()
        controlCenterOverlay.alpha = 0f
        controlCenterOverlay.scaleX = 0.96f
        controlCenterOverlay.scaleY = 0.96f
        controlCenterOverlay.visibility = View.VISIBLE
        controlCenterOverlay.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(180).start()
        if (airDropEngine.isRunning) airDropEngine.announcePresence()
    }

    private fun closeControlCenter() {
        controlCenterOverlay.animate().alpha(0f).scaleX(0.96f).scaleY(0.96f).setDuration(140)
            .withEndAction { controlCenterOverlay.visibility = View.GONE }.start()
    }

    private fun toggleFlashlight() {
        try {
            val camMgr = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = camMgr.cameraIdList.firstOrNull() ?: return
            torchEnabled = !torchEnabled
            camMgr.setTorchMode(cameraId, torchEnabled)
            ccFlashlightBtn.setBackgroundResource(
                if (torchEnabled) R.drawable.cc_pill_green else R.drawable.cc_pill_inactive
            )
            updateDynamicIsland()
        } catch (_: Exception) {
            Toast.makeText(this, "Torch unavailable", Toast.LENGTH_SHORT).show()
        }
    }

    private fun renderAirDropPeers(peers: List<AirDropPeer>) {
        airdropPeersContainer.removeAllViews()
        airdropEmptyPeersText.visibility = if (peers.isEmpty()) View.VISIBLE else View.GONE
        val inflater = LayoutInflater.from(this)

        for (peer in peers) {
            val row = inflater.inflate(R.layout.item_airdrop_peer, airdropPeersContainer, false)
            row.findViewById<TextView>(R.id.peerAlias).text = peer.alias
            row.findViewById<TextView>(R.id.peerDetails).text = "${peer.deviceModel} • ${peer.ip}"
            row.findViewById<TextView>(R.id.peerActionBtn).setOnClickListener {
                val uri = selectedFileUri
                if (uri == null) {
                    Toast.makeText(this, "Pick a file first to send to ${peer.alias}", Toast.LENGTH_SHORT).show()
                    filePickerLauncher.launch(arrayOf("*/*"))
                } else {
                    airDropEngine.sendFileToPeer(peer, uri)
                }
            }
            airdropPeersContainer.addView(row)
        }
    }

    private fun updateSelectedFileLabel(uri: Uri) {
        var name = uri.lastPathSegment ?: "Selected file"
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) name = cursor.getString(idx) ?: name
            }
        }
        airdropSelectedFileText.text = "Ready to AirDrop: $name"
    }

    private fun classifyApp(appInfo: ApplicationInfo): String {
        return when (appInfo.category) {
            ApplicationInfo.CATEGORY_SOCIAL -> "Social"
            ApplicationInfo.CATEGORY_GAME -> "Games"
            ApplicationInfo.CATEGORY_VIDEO, ApplicationInfo.CATEGORY_AUDIO -> "Entertainment"
            ApplicationInfo.CATEGORY_IMAGE -> "Creativity"
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Productivity"
            ApplicationInfo.CATEGORY_NEWS -> "Reading"
            ApplicationInfo.CATEGORY_MAPS -> "Travel"
            else -> {
                val p = appInfo.packageName.lowercase()
                when {
                    p.contains("whatsapp") || p.contains("instagram") || p.contains("telegram") || p.contains("discord") || p.contains("snapchat") -> "Social"
                    p.contains("youtube") || p.contains("spotify") || p.contains("netflix") || p.contains("music") -> "Entertainment"
                    p.contains("camera") || p.contains("photos") || p.contains("gallery") -> "Creativity"
                    p.contains("mail") || p.contains("docs") || p.contains("sheets") || p.contains("drive") || p.contains("calendar") || p.contains("notes") -> "Productivity"
                    else -> "Utilities"
                }
            }
        }
    }

    private fun getFreeStorageLabel(): String {
        return try {
            val stat = StatFs(Environment.getDataDirectory().path)
            val freeGb = stat.availableBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
            String.format("%.1f GB", freeGb)
        } catch (_: Exception) {
            "OK"
        }
    }

    private fun loadAppsAndRender() {
        val pm = packageManager
        val intent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveList = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }

        allApps = resolveList
            .filter { it.activityInfo.packageName != packageName }
            .map { ri ->
                AppInfo(
                    label = ri.loadLabel(pm).toString(),
                    packageName = ri.activityInfo.packageName,
                    activityName = ri.activityInfo.name,
                    icon = ri.loadIcon(pm),
                    categoryName = classifyApp(ri.activityInfo.applicationInfo)
                )
            }
            .sortedBy { it.label.lowercase() }

        renderDock()
        renderPages()
    }

    private fun getDockPackages(): MutableList<String> {
        val saved = prefs.getString("dock_packages", null)
        if (!saved.isNullOrBlank()) {
            return saved.split(",").filter { it.isNotBlank() }.toMutableList()
        }
        val defaults = mutableListOf<String>()
        val candidates = listOf(
            "com.google.android.dialer",
            "com.samsung.android.dialer",
            "com.google.android.apps.messaging",
            "com.samsung.android.messaging",
            "com.nothing.camera",
            "com.google.android.GoogleCamera",
            "com.sec.android.app.camera",
            "com.oneplus.camera",
            "com.android.camera",
            "com.android.chrome"
        )
        for (pkg in candidates) {
            if (allApps.any { it.packageName == pkg } && defaults.size < 4) {
                defaults.add(pkg)
            }
        }
        for (app in allApps) {
            if (defaults.size >= 4) break
            if (!defaults.contains(app.packageName)) defaults.add(app.packageName)
        }
        prefs.edit().putString("dock_packages", defaults.joinToString(",")).apply()
        return defaults
    }

    private fun renderDock() {
        dockContainer.removeAllViews()
        val dockPkgs = getDockPackages()
        val inflater = LayoutInflater.from(this)
        for (pkg in dockPkgs) {
            val app = allApps.find { it.packageName == pkg } ?: continue
            val itemView = inflater.inflate(R.layout.item_dock_icon, dockContainer, false)
            val iconView = itemView.findViewById<ImageView>(R.id.dockIcon)
            iconView.setImageDrawable(app.icon)
            IosThemeEngine.applyIconAppearance(this, iconView)
            itemView.setOnClickListener { launchApp(app) }
            itemView.setOnLongClickListener {
                showAppMenu(app, it, isDock = true)
                true
            }
            dockContainer.addView(itemView)
        }
    }

    private fun renderPages() {
        val dockSet = getDockPackages().toSet()
        val gridApps = allApps.filter { !dockSet.contains(it.packageName) }

        // Page 0 holds widgets + 12 apps; subsequent pages hold 20 apps each
        val pages = mutableListOf<List<AppInfo>>()
        if (gridApps.isEmpty()) {
            pages.add(emptyList())
        } else {
            val firstPage = gridApps.take(12)
            pages.add(firstPage)
            val rest = gridApps.drop(12)
            if (rest.isNotEmpty()) {
                pages.addAll(rest.chunked(20))
            }
        }

        val libraryFolders = allApps
            .groupBy { it.categoryName }
            .entries
            .sortedByDescending { it.value.size }
            .map { AppCategoryFolder(it.key, it.value) }

        totalPagesCount = pages.size + 1
        homeViewPager.adapter = PageAdapter(
            pages = pages,
            libraryFolders = libraryFolders,
            isJiggleMode = isJiggleMode,
            batteryPct = lastBatteryPct,
            freeStorageGb = getFreeStorageLabel(),
            onAppClick = { launchApp(it) },
            onAppLongClick = { app, view -> showAppMenu(app, view, isDock = false) },
            onUninstallClick = { uninstallApp(it) },
            onFolderClick = { openCategoryFolder(it) },
            onOpenCalendar = {
                try {
                    val calIntent = Intent(Intent.ACTION_VIEW).apply {
                        data = CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build()
                    }
                    startActivity(calIntent)
                } catch (_: Exception) {}
            },
            onOpenSpotlight = { openSpotlight() },
            onMediaKey = { sendMediaKey(it) }
        )
        renderPageDots(homeViewPager.currentItem)
    }

    private fun setupPageIndicatorCallback() {
        homeViewPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                renderPageDots(position)
            }
        })
    }

    private fun renderPageDots(activeIndex: Int) {
        pageDotsContainer.removeAllViews()
        for (i in 0 until totalPagesCount) {
            val dot = View(this).apply {
                val sizePx = if (i == activeIndex) 16 else 13
                layoutParams = LinearLayout.LayoutParams(sizePx, sizePx).apply {
                    marginStart = 7
                    marginEnd = 7
                }
                setBackgroundResource(
                    if (i == activeIndex) R.drawable.page_dot_active else R.drawable.page_dot_inactive
                )
            }
            pageDotsContainer.addView(dot)
        }
    }

    private fun openCategoryFolder(folder: AppCategoryFolder) {
        folderOverlayTitle.text = folder.name
        folderOverlayRecycler.layoutManager = GridLayoutManager(this, 4)
        folderOverlayRecycler.adapter = AppGridAdapter(
            apps = folder.apps,
            isJiggleMode = false,
            onAppClick = {
                folderOverlay.visibility = View.GONE
                launchApp(it)
            },
            onAppLongClick = { app, view -> showAppMenu(app, view, isDock = false) },
            onUninstallClick = { uninstallApp(it) }
        )
        folderOverlay.visibility = View.VISIBLE
    }

    private fun launchApp(app: AppInfo) {
        val doLaunch = {
            val launchIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                component = ComponentName(app.packageName, app.activityName)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
            }
            startActivity(launchIntent)
        }
        if (IosThemeEngine.isAppLocked(this, app.packageName)) {
            IosThemeEngine.authenticateBiometric(
                this,
                "Unlock ${app.label}",
                "Authenticate to open locked app",
                doLaunch
            )
        } else {
            doLaunch()
        }
    }

    private fun uninstallApp(app: AppInfo) {
        startActivity(Intent(Intent.ACTION_DELETE).apply {
            data = Uri.parse("package:${app.packageName}")
        })
    }

    private fun showAppMenu(app: AppInfo, anchor: View, isDock: Boolean) {
        val popup = PopupMenu(this, anchor)
        if (isDock) {
            popup.menu.add(0, 1, 0, "Remove from Dock")
        } else {
            popup.menu.add(0, 2, 0, "Pin to Dock")
        }
        popup.menu.add(0, 5, 1, if (isJiggleMode) "Exit Edit Home Screen" else "Edit Home Screen")
        popup.menu.add(0, 3, 2, "App Info")
        popup.menu.add(0, 6, 3, if (IosThemeEngine.isAppLocked(this, app.packageName)) "🔓 Unlock App" else "🔒 Lock with Biometrics")
        popup.menu.add(0, 7, 4, if (IosThemeEngine.isAppHidden(this, app.packageName)) "👁️ Unhide App" else "🙈 Hide App")
        popup.menu.add(0, 4, 5, "Uninstall")

        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> {
                    val list = getDockPackages()
                    list.remove(app.packageName)
                    prefs.edit().putString("dock_packages", list.joinToString(",")).apply()
                    renderDock()
                    renderPages()
                    true
                }
                2 -> {
                    val list = getDockPackages()
                    if (!list.contains(app.packageName)) {
                        if (list.size >= 4) list.removeAt(list.lastIndex)
                        list.add(app.packageName)
                        prefs.edit().putString("dock_packages", list.joinToString(",")).apply()
                        renderDock()
                        renderPages()
                    }
                    true
                }
                3 -> {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.parse("package:${app.packageName}")
                    })
                    true
                }
                6 -> {
                    val locked = IosThemeEngine.toggleAppLocked(this, app.packageName)
                    Toast.makeText(this, if (locked) "${app.label} locked with Biometrics" else "${app.label} unlocked", Toast.LENGTH_SHORT).show()
                    true
                }
                7 -> {
                    val hidden = IosThemeEngine.toggleAppHidden(this, app.packageName)
                    Toast.makeText(this, if (hidden) "${app.label} moved to Hidden Apps" else "${app.label} restored", Toast.LENGTH_SHORT).show()
                    renderPages()
                    renderDock()
                    true
                }
                4 -> {
                    uninstallApp(app)
                    true
                }
                5 -> {
                    setJiggleMode(!isJiggleMode)
                    true
                }
                else -> false
            }
        }
        popup.show()
    }

    private fun evaluateSimpleMath(expr: String): String? {
        val clean = expr.replace(" ", "")
        val match = Regex("^(-?\\d+(?:\\.\\d+)?)([+\\-*/])(-?\\d+(?:\\.\\d+)?)$").matchEntire(clean) ?: return null
        val a = match.groupValues[1].toDoubleOrNull() ?: return null
        val op = match.groupValues[2]
        val b = match.groupValues[3].toDoubleOrNull() ?: return null
        val res = when (op) {
            "+" -> a + b
            "-" -> a - b
            "*" -> a * b
            "/" -> if (b != 0.0) a / b else return null
            else -> return null
        }
        return if (res == res.toLong().toDouble()) "= ${res.toLong()}" else String.format("= %.4f", res).trimEnd('0').trimEnd('.')
    }

    private fun setupSpotlight() {
        spotlightRecycler.layoutManager = GridLayoutManager(this, 4)
        searchPill.setOnClickListener { openSpotlight() }
        findViewById<TextView>(R.id.closeSpotlightBtn).setOnClickListener { closeSpotlight() }

        spotlightInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                filterSpotlight(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        spotlightInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO) {
                val query = spotlightInput.text.toString().trim().lowercase()
                val first = allApps.firstOrNull { it.label.lowercase().contains(query) }
                if (first != null) {
                    closeSpotlight()
                    launchApp(first)
                }
                true
            } else false
        }
    }

    private fun openSpotlight() {
        spotlightOverlay.visibility = View.VISIBLE
        spotlightInput.setText("")
        filterSpotlight("")
        spotlightInput.requestFocus()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(spotlightInput, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun closeSpotlight() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(spotlightInput.windowToken, 0)
        spotlightOverlay.visibility = View.GONE
    }

    private fun filterSpotlight(query: String) {
        val smartAnswer = evaluateSmartSearchOrAsk(query)
        if (smartAnswer != null) {
            spotlightCalcResult.text = smartAnswer
            spotlightCalcResult.visibility = View.VISIBLE
            spotlightCalcResult.setOnClickListener { handleSmartSearchAction(query) }
        } else {
            spotlightCalcResult.visibility = View.GONE
        }

        val q = query.trim().lowercase()
        val filtered = if (q.isEmpty()) allApps else allApps.filter { it.label.lowercase().contains(q) }
        spotlightRecycler.adapter = AppGridAdapter(
            apps = filtered,
            isJiggleMode = false,
            onAppClick = {
                closeSpotlight()
                launchApp(it)
            },
            onAppLongClick = { app, view -> showAppMenu(app, view, isDock = false) },
            onUninstallClick = { uninstallApp(it) }
        )
    }

    private fun setupSwipeDownGesture() {
        val detector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(
                e1: MotionEvent?,
                e2: MotionEvent,
                velocityX: Float,
                velocityY: Float
            ): Boolean {
                if (e1 != null) {
                    val dy = e2.y - e1.y
                    val dx = e2.x - e1.x
                    if (dy > 130 && abs(dy) > abs(dx) && velocityY > 350) {
                        val width = resources.displayMetrics.widthPixels
                        when {
                            e1.x > width * 0.65f -> openControlCenter()
                            e1.x < width * 0.30f -> toggleDynamicIslandExpanded()
                            else -> openSpotlight()
                        }
                        return true
                    }
                }
                return false
            }
        })
        homeViewPager.setOnTouchListener { _, event ->
            detector.onTouchEvent(event)
            false
        }
    }

    private fun toggleDynamicIslandExpanded() {
        if (islandExpandedOverlay.visibility == View.VISIBLE) {
            closeDynamicIslandExpanded()
        } else {
            onIslandDataChanged()
            islandExpandedOverlay.alpha = 0f
            islandExpandedOverlay.scaleX = 0.88f
            islandExpandedOverlay.scaleY = 0.88f
            islandExpandedOverlay.visibility = View.VISIBLE
            islandExpandedOverlay.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(180).start()
        }
    }

    private fun closeDynamicIslandExpanded() {
        islandExpandedOverlay.animate().alpha(0f).scaleX(0.9f).scaleY(0.9f).setDuration(140)
            .withEndAction { islandExpandedOverlay.visibility = View.GONE }.start()
    }

    override fun onNewNotificationPulse(item: LiveNotificationItem) {
        dynamicIslandText.text = "${item.appName}: ${item.title}"
        HardwareAccelerator.Taptic.islandMorph(this)
        HardwareAccelerator.SpringPhysics.springIslandPulse(dynamicIslandPill)
    }

    override fun onIslandDataChanged() {
        val hasAccess = IslandStateBus.isNotificationAccessEnabled(this)
        btnIslandEnableNotifs.visibility = if (hasAccess) View.GONE else View.VISIBLE

        val media = IslandStateBus.mediaState
        val notifs = IslandStateBus.notifications
        val recentAlert = IslandStateBus.latestAlert
        val alertFresh = recentAlert != null && (System.currentTimeMillis() - IslandStateBus.latestAlertTimeMs) < 6000L

        // Update compact pill text dynamically
        when {
            alertFresh && recentAlert != null -> dynamicIslandText.text = "🔔 ${recentAlert.appName}: ${recentAlert.title}"
            media.isPlaying && media.title.isNotEmpty() -> dynamicIslandText.text = "🎵 ${media.title}"
            notifs.isNotEmpty() -> dynamicIslandText.text = "🔔 ${notifs.size} Live Alerts"
        }

        // Update compact pill live album art
        if (media.isPlaying && media.albumArt != null) {
            islandCompactArt.setImageBitmap(media.albumArt)
            islandCompactArt.visibility = View.VISIBLE
        } else {
            islandCompactArt.visibility = View.GONE
        }

        // Update expanded Media row
        if (media.title.isNotEmpty() || media.isPlaying) {
            islandMediaRow.visibility = View.VISIBLE
            islandMediaTitle.text = if (media.title.isNotEmpty()) media.title else "Now Playing"
            islandMediaArtist.text = if (media.artist.isNotEmpty()) media.artist else media.packageName
            if (media.albumArt != null) {
                islandMediaArt.setImageBitmap(media.albumArt)
            } else {
                islandMediaArt.setImageResource(android.R.drawable.ic_media_play)
            }
            islandMediaPlay.setImageResource(
                if (media.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
            )
        } else {
            islandMediaRow.visibility = View.GONE
        }

        // Populate top 4 live notifications inside expanded Dynamic Island
        islandNotifsContainer.removeAllViews()
        for (item in notifs.take(4)) {
            val card = layoutInflater.inflate(R.layout.item_lock_notification, islandNotifsContainer, false)
            val iconV = card.findViewById<ImageView>(R.id.imgNotifIcon)
            if (item.icon != null) iconV.setImageBitmap(item.icon) else iconV.setImageResource(android.R.drawable.ic_dialog_info)
            card.findViewById<TextView>(R.id.txtNotifApp).text = item.appName
            card.findViewById<TextView>(R.id.txtNotifTime).text = ""
            card.findViewById<TextView>(R.id.txtNotifTitle).text = item.title
            val bodyV = card.findViewById<TextView>(R.id.txtNotifBody)
            bodyV.text = item.text
            bodyV.visibility = if (item.text.isNotEmpty()) View.VISIBLE else View.GONE
            card.setOnClickListener {
                closeDynamicIslandExpanded()
                try {
                    item.contentIntent?.send()
                } catch (_: Exception) {
                    packageManager.getLaunchIntentForPackage(item.packageName)?.let { startActivity(it) }
                }
            }
            card.findViewById<TextView>(R.id.btnNotifDismiss).setOnClickListener {
                IslandStateBus.dismiss(item.key)
            }
            islandNotifsContainer.addView(card)
        }
    }

    private fun toggleLockWakeService() {
        lockWakeEnabled = !lockWakeEnabled
        getSharedPreferences("ios_lock_prefs", Context.MODE_PRIVATE)
            .edit().putBoolean("wake_enabled", lockWakeEnabled).apply()
        val svcIntent = Intent(this, LockScreenWakeService::class.java)
        try {
            if (lockWakeEnabled) {
                androidx.core.content.ContextCompat.startForegroundService(this, svcIntent)
                Toast.makeText(this, "iOS Lock Screen on Wake enabled", Toast.LENGTH_SHORT).show()
            } else {
                stopService(svcIntent)
                Toast.makeText(this, "iOS Lock Screen on Wake disabled", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Wake service error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
        updateWakeToggleLabel()
    }

    private fun updateWakeToggleLabel() {
        btnIslandWakeToggle.text = if (lockWakeEnabled) "Lock on Wake: ON" else "Lock on Wake: OFF"
    }


    private fun setupIos27SuiteControls() {
        applyLiquidGlassSurfaces()
        refreshSuiteLabels()

        btnIslandFocus.setOnClickListener {
            val all = IosThemeEngine.FocusMode.values()
            val next = all[(IosThemeEngine.getFocusMode(this).ordinal + 1) % all.size]
            IosThemeEngine.setFocusMode(this, next)
            refreshSuiteLabels()
            Toast.makeText(this, "Focus: ${next.label}", Toast.LENGTH_SHORT).show()
        }

        findViewById<TextView>(R.id.btnIslandStandBy).setOnClickListener {
            closeDynamicIslandExpanded()
            startActivity(Intent(this, StandByActivity::class.java))
        }

        findViewById<TextView>(R.id.btnIslandLiquidGlass).setOnClickListener {
            closeDynamicIslandExpanded()
            liquidGlassOverlay.visibility = View.VISIBLE
        }

        btnIslandAmbient.setOnClickListener {
            val t = AmbientSoundEngine.cycleTrack()
            refreshSuiteLabels()
            Toast.makeText(this, "Ambient Music: ${t.label}", Toast.LENGTH_SHORT).show()
        }

        btnIslandEq.setOnClickListener {
            val eq = AmbientSoundEngine.cycleEqualizer()
            refreshSuiteLabels()
            Toast.makeText(this, "Audio Equalizer: ${eq.label}", Toast.LENGTH_SHORT).show()
        }

        findViewById<TextView>(R.id.btnIslandHiddenApps).setOnClickListener {
            closeDynamicIslandExpanded()
            IosThemeEngine.authenticateBiometric(
                this,
                "Hidden Apps",
                "Authenticate to view hidden apps"
            ) {
                val hiddenPkgs = IosThemeEngine.getHiddenApps(this)
                val hiddenList = allApps.filter { hiddenPkgs.contains(it.packageName) }
                if (hiddenList.isEmpty()) {
                    Toast.makeText(this, "No hidden apps yet (long-press any app → Hide App)", Toast.LENGTH_LONG).show()
                } else {
                    openCategoryFolder(AppCategoryFolder("🔒 Hidden Apps", hiddenList))
                }
            }
        }

        btnIslandActionBtn.setOnClickListener {
            closeDynamicIslandExpanded()
            executeActionButton()
        }
        btnIslandActionBtn.setOnLongClickListener {
            val all = IosThemeEngine.ActionButtonMode.values()
            val next = all[(IosThemeEngine.getActionButtonMode(this).ordinal + 1) % all.size]
            IosThemeEngine.setActionButtonMode(this, next)
            refreshSuiteLabels()
            Toast.makeText(this, "Action Button → ${next.label}", Toast.LENGTH_SHORT).show()
            true
        }

        // Liquid Glass Customizer Controls
        seekLiquidGlass.progress = (IosThemeEngine.getGlassLevel(this) * 100f).toInt()
        seekLiquidGlass.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                IosThemeEngine.setGlassLevel(this@MainActivity, (progress / 100f).coerceIn(0.15f, 1.0f))
                applyLiquidGlassSurfaces()
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {
                renderDock()
                renderPages()
            }
        })

        findViewById<TextView>(R.id.btnIconLight).setOnClickListener { setIconStyleAndRefresh(IosThemeEngine.IconAppearance.DEFAULT) }
        findViewById<TextView>(R.id.btnIconDark).setOnClickListener { setIconStyleAndRefresh(IosThemeEngine.IconAppearance.DARK) }
        findViewById<TextView>(R.id.btnIconClear).setOnClickListener { setIconStyleAndRefresh(IosThemeEngine.IconAppearance.CLEAR_GLASS) }
        findViewById<TextView>(R.id.btnIconTinted).setOnClickListener { setIconStyleAndRefresh(IosThemeEngine.IconAppearance.TINTED) }

        findViewById<View>(R.id.tintBlue).setOnClickListener { setIconTintAndRefresh("#0A84FF") }
        findViewById<View>(R.id.tintGold).setOnClickListener { setIconTintAndRefresh("#FFD60A") }
        findViewById<View>(R.id.tintMint).setOnClickListener { setIconTintAndRefresh("#30D158") }
        findViewById<View>(R.id.tintRose).setOnClickListener { setIconTintAndRefresh("#FF375F") }
        findViewById<View>(R.id.tintPurple).setOnClickListener { setIconTintAndRefresh("#BF5AF2") }

        btnToggleLockCamSetting.setOnClickListener {
            val next = !IosThemeEngine.isLockCameraEnabled(this)
            IosThemeEngine.setLockCameraEnabled(this, next)
            refreshSuiteLabels()
        }

        findViewById<TextView>(R.id.btnGlassDone).setOnClickListener {
            liquidGlassOverlay.visibility = View.GONE
        }
    }

    private fun setIconStyleAndRefresh(style: IosThemeEngine.IconAppearance) {
        IosThemeEngine.setIconAppearance(this, style)
        renderDock()
        renderPages()
        Toast.makeText(this, "Icons: ${style.label}", Toast.LENGTH_SHORT).show()
    }

    private fun setIconTintAndRefresh(hex: String) {
        IosThemeEngine.setTintColor(this, Color.parseColor(hex))
        IosThemeEngine.setIconAppearance(this, IosThemeEngine.IconAppearance.TINTED)
        renderDock()
        renderPages()
    }

    private fun applyLiquidGlassSurfaces() {
        val g = IosThemeEngine.getGlassLevel(this)
        dockContainer.alpha = (0.58f + g * 0.42f).coerceIn(0.58f, 1.0f)
        searchPill.alpha = (0.55f + g * 0.45f).coerceIn(0.55f, 1.0f)
        dynamicIslandPill.alpha = (0.72f + g * 0.28f).coerceIn(0.72f, 1.0f)
    }

    private fun refreshSuiteLabels() {
        val focus = IosThemeEngine.getFocusMode(this)
        btnIslandFocus.text = if (focus == IosThemeEngine.FocusMode.OFF) "Focus: Off" else "${focus.icon} ${focus.label}"
        btnIslandAmbient.text = "🎧 ${AmbientSoundEngine.currentTrack.label}"
        btnIslandEq.text = "🎛️ EQ: ${AmbientSoundEngine.currentEq.label}"
        val ab = IosThemeEngine.getActionButtonMode(this)
        btnIslandActionBtn.text = "⚡ Action: ${ab.label} (Hold to remap)"
        btnToggleLockCamSetting.text = if (IosThemeEngine.isLockCameraEnabled(this)) {
            "Lock Screen Camera Button: ON"
        } else {
            "Lock Screen Camera Button: OFF"
        }
    }

    private fun executeActionButton() {
        when (IosThemeEngine.getActionButtonMode(this)) {
            IosThemeEngine.ActionButtonMode.CAMERA -> startActivity(Intent(this, IosCameraActivity::class.java))
            IosThemeEngine.ActionButtonMode.FLASHLIGHT -> toggleFlashlight()
            IosThemeEngine.ActionButtonMode.STANDBY -> startActivity(Intent(this, StandByActivity::class.java))
            IosThemeEngine.ActionButtonMode.FOCUS -> {
                val all = IosThemeEngine.FocusMode.values()
                val next = all[(IosThemeEngine.getFocusMode(this).ordinal + 1) % all.size]
                IosThemeEngine.setFocusMode(this, next)
                refreshSuiteLabels()
                Toast.makeText(this, "Focus: ${next.label}", Toast.LENGTH_SHORT).show()
            }
            IosThemeEngine.ActionButtonMode.AMBIENT -> {
                val t = AmbientSoundEngine.cycleTrack()
                refreshSuiteLabels()
                Toast.makeText(this, "Ambient: ${t.label}", Toast.LENGTH_SHORT).show()
            }
            IosThemeEngine.ActionButtonMode.LOCK_SCREEN -> startActivity(Intent(this, IosLockScreenActivity::class.java))
        }
    }

    private fun evaluateSmartSearchOrAsk(raw: String): String? {
        val q = raw.trim()
        if (q.isEmpty()) return null
        val lower = q.lowercase()

        // 1. Live math calculator
        val math = evaluateSimpleMath(q)
        if (math != null) return "$q  $math"

        // 2. Unit conversions (km/mi, c/f, kg/lb)
        val unitRegex = Regex("^(\\d+(?:\\.\\d+)?)\\s*(km|mi|c|f|kg|lb)$")
        val m = unitRegex.find(lower)
        if (m != null) {
            val v = m.groupValues[1].toDoubleOrNull()
            val u = m.groupValues[2]
            if (v != null) {
                return when (u) {
                    "km" -> String.format(Locale.US, "%.2f km = %.2f mi", v, v * 0.621371)
                    "mi" -> String.format(Locale.US, "%.2f mi = %.2f km", v, v * 1.60934)
                    "c" -> String.format(Locale.US, "%.1f °C = %.1f °F", v, v * 9.0 / 5.0 + 32.0)
                    "f" -> String.format(Locale.US, "%.1f °F = %.1f °C", v, (v - 32.0) * 5.0 / 9.0)
                    "kg" -> String.format(Locale.US, "%.2f kg = %.2f lb", v, v * 2.20462)
                    "lb" -> String.format(Locale.US, "%.2f lb = %.2f kg", v, v * 0.453592)
                    else -> null
                }
            }
        }

        // 3. Instant iOS 27 Action Commands
        return when {
            lower.contains("camera") -> "📷 Tap to launch Pro iOS Camera"
            lower.contains("standby") -> "🕒 Tap to launch iOS StandBy Mode"
            lower.contains("lock") -> "🔒 Tap to open iOS Lock Screen"
            lower.contains("flash") || lower.contains("torch") -> "🔦 Tap to toggle Flashlight"
            lower.contains("airdrop") -> "📡 Tap to open LAN AirDrop"
            lower.contains("glass") || lower.contains("theme") -> "💎 Tap to open Liquid Glass Customizer"
            q.length >= 3 -> "✨ Ask AI / Search Web for \"$q\""
            else -> null
        }
    }

    private fun handleSmartSearchAction(raw: String) {
        val lower = raw.trim().lowercase()
        closeSpotlight()
        when {
            lower.contains("camera") -> startActivity(Intent(this, IosCameraActivity::class.java))
            lower.contains("standby") -> startActivity(Intent(this, StandByActivity::class.java))
            lower.contains("lock") -> startActivity(Intent(this, IosLockScreenActivity::class.java))
            lower.contains("flash") || lower.contains("torch") -> toggleFlashlight()
            lower.contains("airdrop") -> openControlCenter()
            lower.contains("glass") || lower.contains("theme") -> liquidGlassOverlay.visibility = View.VISIBLE
            else -> {
                try {
                    val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(raw.trim())))
                    startActivity(web)
                } catch (_: Exception) {
                }
            }
        }
    }


    private fun setupV6HardwareControls() {
        fun refreshV6Labels() {
            val large = IosThemeEngine.isLargeIconsEnabled(this)
            btnToggleLargeIcons.text = if (large) "Large Icons: ON" else "Large Icons: OFF"
            val bt = IosThemeEngine.isBackTapEnabled(this)
            btnToggleBackTap.text = if (bt) "Back Tap: ON" else "Back Tap: OFF"
            btnToggleSystemIsland.text = if (DynamicIslandOverlayService.isRunning) {
                "🏝 System-Wide Dynamic Island: ON"
            } else {
                "🏝 System-Wide Dynamic Island: OFF"
            }
        }
        refreshV6Labels()

        btnToggleLargeIcons.setOnClickListener {
            HardwareAccelerator.Taptic.tick(this)
            val next = !IosThemeEngine.isLargeIconsEnabled(this)
            IosThemeEngine.setLargeIconsEnabled(this, next)
            refreshV6Labels()
            renderPages()
        }

        btnToggleBackTap.setOnClickListener {
            HardwareAccelerator.Taptic.tick(this)
            val next = !IosThemeEngine.isBackTapEnabled(this)
            IosThemeEngine.setBackTapEnabled(this, next)
            if (next) backTapDetector.start() else backTapDetector.stop()
            refreshV6Labels()
            Toast.makeText(this, if (next) "Double-tap back of phone enabled" else "Back Tap off", Toast.LENGTH_SHORT).show()
        }

        btnToggleSystemIsland.setOnClickListener {
            HardwareAccelerator.Taptic.click(this)
            if (DynamicIslandOverlayService.isRunning) {
                stopService(Intent(this, DynamicIslandOverlayService::class.java))
                btnToggleSystemIsland.text = "🏝 System-Wide Dynamic Island: OFF"
            } else if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Grant 'Display over other apps' for System Dynamic Island", Toast.LENGTH_LONG).show()
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            } else {
                ContextCompat.startForegroundService(this, Intent(this, DynamicIslandOverlayService::class.java))
                btnToggleSystemIsland.text = "🏝 System-Wide Dynamic Island: ON"
            }
        }
    }
}
