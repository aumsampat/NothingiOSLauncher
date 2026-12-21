package com.aum.nothingioslauncher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class StandByActivity : AppCompatActivity(), IslandStateBus.Listener {

    private lateinit var txtStandByClock: TextView
    private lateinit var txtStandByDate: TextView
    private lateinit var txtStandByBat: TextView
    private lateinit var txtStandByFocus: TextView
    private lateinit var txtStandByMediaTitle: TextView
    private lateinit var txtStandByAmbient: TextView
    private lateinit var btnStandByNightRed: TextView
    private lateinit var btnStandByPlay: ImageButton
    private lateinit var standByCardRight: LinearLayout

    private var nightRedMode = false
    private var clockStyleIdx = 0
    private val handler = Handler(Looper.getMainLooper())

    private val ticker = object : Runnable {
        override fun run() {
            val now = Date()
            txtStandByClock.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
            txtStandByDate.text = SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(now)
            handler.postDelayed(this, 1000L)
        }
    }

    private val batReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent == null) return
            val lv = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val sc = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            val st = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val chg = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
            val pct = if (lv >= 0 && sc > 0) (lv * 100) / sc else 100
            txtStandByBat.text = if (chg) "⚡ Charging · $pct%" else "Battery · $pct%"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        HardwareAccelerator.lockMaxRefreshRate(this)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        setContentView(R.layout.activity_standby)

        txtStandByClock = findViewById(R.id.txtStandByClock)
        txtStandByDate = findViewById(R.id.txtStandByDate)
        txtStandByBat = findViewById(R.id.txtStandByBattery)
        txtStandByFocus = findViewById(R.id.txtStandByFocus)
        txtStandByMediaTitle = findViewById(R.id.txtStandByMediaTitle)
        txtStandByAmbient = findViewById(R.id.btnStandByAmbient)
        btnStandByNightRed = findViewById(R.id.btnStandByNightRed)
        btnStandByPlay = findViewById(R.id.btnStandByMediaPlay)
        standByCardRight = findViewById(R.id.standByRightCard)

        txtStandByClock.setOnClickListener {
            clockStyleIdx = (clockStyleIdx + 1) % 3
            applyColorsAndStyle()
        }

        btnStandByNightRed.setOnClickListener {
            nightRedMode = !nightRedMode
            applyColorsAndStyle()
        }

        txtStandByAmbient.setOnClickListener {
            val t = AmbientSoundEngine.cycleTrack()
            txtStandByAmbient.text = "🎧 ${t.label}"
        }

        findViewById<ImageButton>(R.id.btnStandByMediaPrev).setOnClickListener { IslandStateBus.mediaPrev(this) }
        btnStandByPlay.setOnClickListener { IslandStateBus.mediaPlayPause(this) }
        findViewById<ImageButton>(R.id.btnStandByMediaNext).setOnClickListener { IslandStateBus.mediaNext(this) }
        findViewById<TextView>(R.id.btnStandByClose).setOnClickListener { finish() }

        applyColorsAndStyle()
    }

    private fun applyColorsAndStyle() {
        val primary = if (nightRedMode) Color.parseColor("#FF3B30") else Color.WHITE
        val secondary = if (nightRedMode) Color.parseColor("#B3FF3B30") else Color.parseColor("#CCFFFFFF")
        val accent = if (nightRedMode) Color.parseColor("#FF453A") else Color.parseColor("#FFD60A")

        txtStandByClock.setTextColor(primary)
        txtStandByDate.setTextColor(accent)
        txtStandByBat.setTextColor(secondary)
        txtStandByFocus.setTextColor(secondary)
        txtStandByMediaTitle.setTextColor(primary)
        btnStandByNightRed.text = if (nightRedMode) "Night Red: ON" else "Night Red: OFF"
        btnStandByNightRed.setTextColor(accent)

        when (clockStyleIdx) {
            1 -> txtStandByClock.typeface = Typeface.create("serif", Typeface.BOLD)
            2 -> txtStandByClock.typeface = Typeface.create("monospace", Typeface.BOLD)
            else -> txtStandByClock.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        }
    }

    override fun onResume() {
        super.onResume()
        IslandStateBus.addListener(this)
        handler.post(ticker)
        registerReceiver(batReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val f = IosThemeEngine.getFocusMode(this)
        txtStandByFocus.text = if (f == IosThemeEngine.FocusMode.OFF) "Focus: None" else "${f.icon} ${f.label}"
        txtStandByAmbient.text = "🎧 ${AmbientSoundEngine.currentTrack.label}"
        onIslandDataChanged()
    }

    override fun onPause() {
        super.onPause()
        IslandStateBus.removeListener(this)
        handler.removeCallbacks(ticker)
        try { unregisterReceiver(batReceiver) } catch (_: Exception) {}
    }

    override fun onIslandDataChanged() {
        val media = IslandStateBus.mediaState
        txtStandByMediaTitle.text = if (media.title.isNotEmpty()) media.title else "Nothing Playing"
        btnStandByPlay.setImageResource(
            if (media.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        )
    }
}
