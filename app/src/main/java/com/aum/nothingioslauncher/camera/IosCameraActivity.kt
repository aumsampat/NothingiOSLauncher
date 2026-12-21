package com.aum.nothingioslauncher

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.net.Uri
import android.os.Bundle
import android.os.CountDownTimer
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.MediaStore
import android.util.Range
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.atan2

class IosCameraActivity : AppCompatActivity(), SensorEventListener {

    enum class CameraMode(val label: String) {
        CINEMATIC("CINEMATIC"),
        VIDEO("VIDEO"),
        PHOTO("PHOTO"),
        PORTRAIT("PORTRAIT"),
        NIGHT("NIGHT"),
        PANO("PANO")
    }

    private lateinit var previewView: PreviewView
    private lateinit var focusOverlay: FocusOverlayView
    private lateinit var shutterFlashView: View

    private lateinit var btnFlash: TextView
    private lateinit var btnLivePhoto: TextView
    private lateinit var btnProToggle: TextView
    private lateinit var btnVisualAsk: TextView
    private lateinit var proManualBar: LinearLayout
    private lateinit var btnProIso: TextView
    private lateinit var btnProShutter: TextView
    private lateinit var btnProWb: TextView
    private lateinit var btnTopDrawer: TextView
    private lateinit var btnVideoSpec: TextView
    private lateinit var txtRecordTimer: TextView
    private lateinit var txtStatusBanner: TextView
    private lateinit var txtCountdownBig: TextView

    private lateinit var topDrawerPanel: LinearLayout
    private lateinit var btnDrawerHdr: TextView
    private lateinit var btnDrawerTimer: TextView
    private lateinit var btnDrawerAspect: TextView
    private lateinit var btnDrawerStyle: TextView
    private lateinit var btnDrawerGrid: TextView

    private lateinit var portraitControlBar: LinearLayout
    private lateinit var txtFStopValue: TextView
    private lateinit var seekFStop: SeekBar
    private lateinit var btnPortraitLighting: TextView

    private lateinit var zoom05: TextView
    private lateinit var zoom1: TextView
    private lateinit var zoom2: TextView
    private lateinit var zoom5: TextView

    private lateinit var modeCinematic: TextView
    private lateinit var modeVideo: TextView
    private lateinit var modePhoto: TextView
    private lateinit var modePortrait: TextView
    private lateinit var modeNight: TextView
    private lateinit var modePano: TextView

    private lateinit var imgLastThumb: ImageView
    private lateinit var shutterInner: View
    private lateinit var shutterOuter: View
    private lateinit var btnFlipCamera: ImageButton
    private lateinit var btnCloseCamera: TextView

    private var cameraProvider: ProcessCameraProvider? = null
    private var extensionsManager: ExtensionsManager? = null
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var activeRecording: Recording? = null

    private lateinit var cameraExecutor: ExecutorService
    private lateinit var sensorManager: SensorManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var currentMode: CameraMode = CameraMode.PHOTO
    private var lensFacing: Int = CameraSelector.LENS_FACING_BACK
    private var flashMode: Int = ImageCapture.FLASH_MODE_AUTO
    private var livePhotoEnabled: Boolean = false
    private var hdrEnabled: Boolean = true
    private var timerSeconds: Int = 0
    private var aspectMode: String = "4:3"
    private var photoStyle: CameraImageProcessor.PhotoStyle = CameraImageProcessor.PhotoStyle.STANDARD
    private var portraitLighting: CameraImageProcessor.PortraitLighting = CameraImageProcessor.PortraitLighting.NATURAL
    private var portraitFStop: Float = 2.8f
    private var video4k: Boolean = true
    private var video60fps: Boolean = true
    private var proManualEnabled: Boolean = false
    private val isoSteps = listOf(0, 100, 200, 400, 800, 1600, 3200)
    private var isoIdx = 0
    private val shutterStepsNs = listOf(0L, 1_000_000L, 4_000_000L, 16_666_666L, 66_666_666L, 250_000_000L)
    private val shutterLabels = listOf("Auto", "1/1000", "1/250", "1/60", "1/15", "1/4")
    private var shutterIdx = 0
    private val wbModes = listOf(
        CameraMetadata.CONTROL_AWB_MODE_AUTO to "Auto",
        CameraMetadata.CONTROL_AWB_MODE_DAYLIGHT to "Day",
        CameraMetadata.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT to "Cloud",
        CameraMetadata.CONTROL_AWB_MODE_INCANDESCENT to "Warm",
        CameraMetadata.CONTROL_AWB_MODE_FLUORESCENT to "Cool"
    )
    private var wbIdx = 0

    private var currentZoomRatio: Float = 1.0f
    private var minZoomRatio: Float = 1.0f
    private var maxZoomRatio: Float = 8.0f
    private var lastFocusNormX: Float = 0.5f
    private var lastFocusNormY: Float = 0.45f
    private var currentEvNorm: Float = 0.5f
    private var evDragStartY: Float = 0f
    private var isDraggingEv: Boolean = false

    private var isRecordingVideo: Boolean = false
    private var recordStartMs: Long = 0L
    private var isBusyCapturing: Boolean = false

    // Panorama state
    private var isCapturingPano: Boolean = false
    private val panoFrames = mutableListOf<Bitmap>()
    private var panoYawAccum = 0f
    private var lastGyroTimeNs = 0L
    private var lastPanoCaptureYaw = 0f

    // Last saved media for bottom-left iOS gallery thumbnail
    private var lastSavedUri: Uri? = null
    private var lastSavedIsVideo: Boolean = false

    private val recordTimerRunnable = object : Runnable {
        override fun run() {
            if (!isRecordingVideo) return
            val elapsedSec = ((System.currentTimeMillis() - recordStartMs) / 1000L).toInt()
            val mins = elapsedSec / 60
            val secs = elapsedSec % 60
            txtRecordTimer.text = String.format(Locale.US, "%02d:%02d", mins, secs)
            mainHandler.postDelayed(this, 500L)
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants[Manifest.permission.CAMERA] == true) {
            initCameraProvider()
        } else {
            Toast.makeText(this, "Camera permission is required for iOS Camera", Toast.LENGTH_LONG).show()
            finish()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        HardwareAccelerator.lockMaxRefreshRate(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        setContentView(R.layout.activity_ios_camera)

        cameraExecutor = Executors.newSingleThreadExecutor()
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager

        bindViews()
        setupControls()
        setupTouchGestures()
        updateModeUi()

        val needed = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.CAMERA)
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.RECORD_AUDIO)
        }
        if (needed.isNotEmpty()) {
            permissionLauncher.launch(needed.toTypedArray())
        } else {
            initCameraProvider()
        }
    }

    private fun bindViews() {
        previewView = findViewById(R.id.camPreviewView)
        focusOverlay = findViewById(R.id.camFocusOverlay)
        shutterFlashView = findViewById(R.id.camShutterFlash)

        btnFlash = findViewById(R.id.btnCamFlash)
        btnLivePhoto = findViewById(R.id.btnCamLive)
        btnProToggle = findViewById(R.id.btnCamProToggle)
        btnVisualAsk = findViewById(R.id.btnCamVisualAsk)
        proManualBar = findViewById(R.id.camProManualBar)
        btnProIso = findViewById(R.id.btnProIso)
        btnProShutter = findViewById(R.id.btnProShutter)
        btnProWb = findViewById(R.id.btnProWb)
        btnTopDrawer = findViewById(R.id.btnCamDrawerToggle)
        btnVideoSpec = findViewById(R.id.btnCamVideoSpec)
        txtRecordTimer = findViewById(R.id.txtCamRecordTimer)
        txtStatusBanner = findViewById(R.id.txtCamStatusBanner)
        txtCountdownBig = findViewById(R.id.txtCamCountdown)

        topDrawerPanel = findViewById(R.id.camTopDrawer)
        btnDrawerHdr = findViewById(R.id.btnDrawerHdr)
        btnDrawerTimer = findViewById(R.id.btnDrawerTimer)
        btnDrawerAspect = findViewById(R.id.btnDrawerAspect)
        btnDrawerStyle = findViewById(R.id.btnDrawerStyle)
        btnDrawerGrid = findViewById(R.id.btnDrawerGrid)

        portraitControlBar = findViewById(R.id.camPortraitBar)
        txtFStopValue = findViewById(R.id.txtPortraitFStop)
        seekFStop = findViewById(R.id.seekPortraitFStop)
        btnPortraitLighting = findViewById(R.id.btnPortraitLighting)

        zoom05 = findViewById(R.id.btnZoom05)
        zoom1 = findViewById(R.id.btnZoom1)
        zoom2 = findViewById(R.id.btnZoom2)
        zoom5 = findViewById(R.id.btnZoom5)

        modeCinematic = findViewById(R.id.modeCinematic)
        modeVideo = findViewById(R.id.modeVideo)
        modePhoto = findViewById(R.id.modePhoto)
        modePortrait = findViewById(R.id.modePortrait)
        modeNight = findViewById(R.id.modeNight)
        modePano = findViewById(R.id.modePano)

        imgLastThumb = findViewById(R.id.imgCamGalleryThumb)
        shutterInner = findViewById(R.id.btnCamShutterInner)
        shutterOuter = findViewById(R.id.btnCamShutterOuter)
        btnFlipCamera = findViewById(R.id.btnCamFlip)
        btnCloseCamera = findViewById(R.id.btnCamClose)
    }

    private fun setupControls() {
        btnCloseCamera.setOnClickListener { finish() }

        btnProToggle.setOnClickListener {
            hapticTick()
            proManualEnabled = !proManualEnabled
            proManualBar.visibility = if (proManualEnabled) View.VISIBLE else View.GONE
            btnProToggle.setTextColor(if (proManualEnabled) Color.parseColor("#FFD60A") else Color.argb(180, 255, 255, 255))
            applyProManualControls()
        }

        btnProIso.setOnClickListener {
            hapticTick()
            isoIdx = (isoIdx + 1) % isoSteps.size
            btnProIso.text = if (isoSteps[isoIdx] == 0) "ISO: Auto" else "ISO: ${isoSteps[isoIdx]}"
            applyProManualControls()
        }

        btnProShutter.setOnClickListener {
            hapticTick()
            shutterIdx = (shutterIdx + 1) % shutterStepsNs.size
            btnProShutter.text = "S: ${shutterLabels[shutterIdx]}"
            applyProManualControls()
        }

        btnProWb.setOnClickListener {
            hapticTick()
            wbIdx = (wbIdx + 1) % wbModes.size
            btnProWb.text = "WB: ${wbModes[wbIdx].second}"
            applyProManualControls()
        }

        // iOS 27 Visual Intelligence / Siri Mode in Camera
        btnVisualAsk.setOnClickListener {
            hapticTick()
            runVisualIntelligenceCapture()
        }

        btnFlash.setOnClickListener {
            hapticTick()
            flashMode = when (flashMode) {
                ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
                ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_OFF
                else -> ImageCapture.FLASH_MODE_AUTO
            }
            imageCapture?.flashMode = flashMode
            updateTopBarLabels()
        }

        btnLivePhoto.setOnClickListener {
            hapticTick()
            livePhotoEnabled = !livePhotoEnabled
            updateTopBarLabels()
            showStatusPill(if (livePhotoEnabled) "LIVE ON" else "LIVE OFF")
            bindCameraUseCases()
        }

        btnTopDrawer.setOnClickListener {
            hapticTick()
            val show = topDrawerPanel.visibility != View.VISIBLE
            topDrawerPanel.visibility = if (show) View.VISIBLE else View.GONE
            btnTopDrawer.text = if (show) "⌄" else "⌃"
        }

        btnVideoSpec.setOnClickListener {
            hapticTick()
            if (video4k && video60fps) {
                video4k = true; video60fps = false
            } else if (video4k && !video60fps) {
                video4k = false; video60fps = true
            } else if (!video4k && video60fps) {
                video4k = false; video60fps = false
            } else {
                video4k = true; video60fps = true
            }
            updateTopBarLabels()
            bindCameraUseCases()
        }

        btnDrawerHdr.setOnClickListener {
            hdrEnabled = !hdrEnabled
            updateTopBarLabels()
            bindCameraUseCases()
        }

        btnDrawerTimer.setOnClickListener {
            timerSeconds = when (timerSeconds) { 0 -> 3; 3 -> 10; else -> 0 }
            updateTopBarLabels()
        }

        btnDrawerAspect.setOnClickListener {
            aspectMode = when (aspectMode) { "4:3" -> "16:9"; "16:9" -> "1:1"; else -> "4:3" }
            updateTopBarLabels()
        }

        btnDrawerStyle.setOnClickListener {
            val all = CameraImageProcessor.PhotoStyle.values()
            photoStyle = all[(photoStyle.ordinal + 1) % all.size]
            updateTopBarLabels()
            showStatusPill("Style: ${photoStyle.label}")
        }

        btnDrawerGrid.setOnClickListener {
            focusOverlay.showGrid = !focusOverlay.showGrid
            updateTopBarLabels()
        }

        seekFStop.max = 100
        seekFStop.progress = 20
        seekFStop.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                portraitFStop = 1.4f + (progress / 100f) * 14.6f
                txtFStopValue.text = String.format(Locale.US, "ƒ/%.1f", portraitFStop)
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        btnPortraitLighting.setOnClickListener {
            hapticTick()
            val all = CameraImageProcessor.PortraitLighting.values()
            portraitLighting = all[(portraitLighting.ordinal + 1) % all.size]
            btnPortraitLighting.text = portraitLighting.label
        }

        zoom05.setOnClickListener { setZoomTarget(minZoomRatio.coerceAtMost(0.6f)) }
        zoom1.setOnClickListener { setZoomTarget(1.0f) }
        zoom2.setOnClickListener { setZoomTarget(2.0f) }
        zoom5.setOnClickListener { setZoomTarget(5.0f) }

        modeCinematic.setOnClickListener { switchMode(CameraMode.CINEMATIC) }
        modeVideo.setOnClickListener { switchMode(CameraMode.VIDEO) }
        modePhoto.setOnClickListener { switchMode(CameraMode.PHOTO) }
        modePortrait.setOnClickListener { switchMode(CameraMode.PORTRAIT) }
        modeNight.setOnClickListener { switchMode(CameraMode.NIGHT) }
        modePano.setOnClickListener { switchMode(CameraMode.PANO) }

        shutterOuter.setOnClickListener { onShutterPressed() }
        shutterInner.setOnClickListener { onShutterPressed() }

        btnFlipCamera.setOnClickListener {
            if (isRecordingVideo || isCapturingPano) return@setOnClickListener
            hapticTick()
            lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                CameraSelector.LENS_FACING_FRONT
            } else {
                CameraSelector.LENS_FACING_BACK
            }
            bindCameraUseCases()
        }

        imgLastThumb.setOnClickListener {
            val uri = lastSavedUri
            if (uri != null) {
                val i = Intent(this, IosGalleryActivity::class.java).apply {
                    putExtra("media_uri", uri.toString())
                    putExtra("is_video", lastSavedIsVideo)
                }
                startActivity(i)
            } else {
                Toast.makeText(this, "Capture a photo or video first", Toast.LENGTH_SHORT).show()
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupTouchGestures() {
        val scaleDetector = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val target = (currentZoomRatio * detector.scaleFactor).coerceIn(minZoomRatio, maxZoomRatio)
                camera?.cameraControl?.setZoomRatio(target)
                currentZoomRatio = target
                updateZoomPills()
                return true
            }
        })

        previewView.setOnTouchListener { _, event ->
            scaleDetector.onTouchEvent(event)
            if (event.pointerCount > 1) return@setOnTouchListener true

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    evDragStartY = event.y
                    isDraggingEv = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = evDragStartY - event.y
                    if (abs(dy) > 26f) {
                        isDraggingEv = true
                        adjustExposureByDelta(dy / 650f)
                        evDragStartY = event.y
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (!isDraggingEv) {
                        triggerTapToFocus(event.x, event.y)
                    }
                }
            }
            true
        }
    }

    private fun triggerTapToFocus(x: Float, y: Float) {
        val cam = camera ?: return
        lastFocusNormX = (x / previewView.width.coerceAtLeast(1)).coerceIn(0.15f, 0.85f)
        lastFocusNormY = (y / previewView.height.coerceAtLeast(1)).coerceIn(0.15f, 0.85f)
        val point = previewView.meteringPointFactory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
            .setAutoCancelDuration(4, TimeUnit.SECONDS)
            .build()
        cam.cameraControl.startFocusAndMetering(action)
        focusOverlay.showFocusAt(x, y, currentEvNorm)
        hapticTick()
    }

    private fun adjustExposureByDelta(deltaNorm: Float) {
        val cam = camera ?: return
        val expState = cam.cameraInfo.exposureState
        if (!expState.isExposureCompensationSupported) return
        currentEvNorm = (currentEvNorm + deltaNorm).coerceIn(0f, 1f)
        val range = expState.exposureCompensationRange
        val idx = (range.lower + ((range.upper - range.lower) * currentEvNorm).toInt())
            .coerceIn(range.lower, range.upper)
        cam.cameraControl.setExposureCompensationIndex(idx)
        focusOverlay.updateExposureVisual(currentEvNorm)
    }

    private fun initCameraProvider() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                cameraProvider = future.get()
                val extFuture = ExtensionsManager.getInstanceAsync(this, cameraProvider!!)
                extFuture.addListener({
                    try {
                        extensionsManager = extFuture.get()
                    } catch (_: Exception) {
                        extensionsManager = null
                    }
                    bindCameraUseCases()
                }, ContextCompat.getMainExecutor(this))
            } catch (e: Exception) {
                Toast.makeText(this, "Camera init failed: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun bindCameraUseCases() {
        val provider = cameraProvider ?: return
        provider.unbindAll()

        val baseSelector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
        val extMgr = extensionsManager

        val needsVideo = currentMode == CameraMode.VIDEO ||
            currentMode == CameraMode.CINEMATIC ||
            (currentMode == CameraMode.PHOTO && livePhotoEnabled)

        // Choose real hardware Vendor Extension when supported & compatible
        var activeSelector = baseSelector
        var hwExtLabel = ""
        if (!needsVideo && extMgr != null && currentMode != CameraMode.PANO) {
            val wantedExt = when (currentMode) {
                CameraMode.NIGHT -> ExtensionMode.NIGHT
                CameraMode.PORTRAIT -> ExtensionMode.BOKEH
                CameraMode.PHOTO -> if (hdrEnabled) ExtensionMode.HDR else ExtensionMode.NONE
                else -> ExtensionMode.NONE
            }
            if (wantedExt != ExtensionMode.NONE && extMgr.isExtensionAvailable(baseSelector, wantedExt)) {
                activeSelector = extMgr.getExtensionEnabledCameraSelector(baseSelector, wantedExt)
                hwExtLabel = when (wantedExt) {
                    ExtensionMode.NIGHT -> "HW Night"
                    ExtensionMode.BOKEH -> "HW Bokeh"
                    ExtensionMode.HDR -> "HW HDR"
                    else -> ""
                }
            }
        }

        val previewBuilder = Preview.Builder()
        val previewExt = Camera2Interop.Extender(previewBuilder)
        previewExt.setCaptureRequestOption(
            CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
            CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON
        )
        previewExt.setCaptureRequestOption(
            CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
            CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON
        )
        if (currentMode == CameraMode.VIDEO && video60fps) {
            previewExt.setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, Range(60, 60))
        } else if (currentMode == CameraMode.CINEMATIC) {
            previewExt.setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, Range(24, 30))
        }
        val preview = previewBuilder.build().also {
            it.setSurfaceProvider(previewView.surfaceProvider)
        }

        val icBuilder = ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setFlashMode(flashMode)
        val icExt = Camera2Interop.Extender(icBuilder)
        icExt.setCaptureRequestOption(CaptureRequest.NOISE_REDUCTION_MODE, CameraMetadata.NOISE_REDUCTION_MODE_HIGH_QUALITY)
        icExt.setCaptureRequestOption(CaptureRequest.EDGE_MODE, CameraMetadata.EDGE_MODE_HIGH_QUALITY)
        icExt.setCaptureRequestOption(CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE, CameraMetadata.COLOR_CORRECTION_ABERRATION_MODE_HIGH_QUALITY)
        val ic = icBuilder.build()
        imageCapture = ic

        val quality = if (video4k && currentMode != CameraMode.PHOTO) Quality.UHD else Quality.FHD
        val recorder = Recorder.Builder()
            .setQualitySelector(QualitySelector.from(quality, FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)))
            .build()
        val vc = VideoCapture.withOutput(recorder)
        videoCapture = vc

        try {
            camera = if (needsVideo) {
                provider.bindToLifecycle(this, baseSelector, preview, ic, vc)
            } else {
                provider.bindToLifecycle(this, activeSelector, preview, ic)
            }
            val zs = camera?.cameraInfo?.zoomState?.value
            minZoomRatio = zs?.minZoomRatio ?: 1.0f
            maxZoomRatio = (zs?.maxZoomRatio ?: 8.0f).coerceAtMost(20.0f)
            currentZoomRatio = 1.0f.coerceIn(minZoomRatio, maxZoomRatio)
            camera?.cameraControl?.setZoomRatio(currentZoomRatio)
            zoom05.visibility = if (minZoomRatio <= 0.75f) View.VISIBLE else View.GONE
            updateZoomPills()
            if (hwExtLabel.isNotEmpty()) showStatusPill(hwExtLabel)
            mainHandler.postDelayed({ checkLensCleanlinessHint() }, 1800L)
        } catch (_: Exception) {
            // Safe fallback if a device doesn't support Video+ImageCapture simultaneously
            try {
                provider.unbindAll()
                camera = if (currentMode == CameraMode.VIDEO || currentMode == CameraMode.CINEMATIC) {
                    provider.bindToLifecycle(this, baseSelector, preview, vc)
                } else {
                    provider.bindToLifecycle(this, baseSelector, preview, ic)
                }
            } catch (e2: Exception) {
                Toast.makeText(this, "Camera bind error: ${e2.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun switchMode(newMode: CameraMode) {
        if (isRecordingVideo || isCapturingPano || isBusyCapturing) return
        if (currentMode == newMode) return
        hapticTick()
        currentMode = newMode
        updateModeUi()
        bindCameraUseCases()
    }

    private fun updateModeUi() {
        val activeColor = Color.parseColor("#FFD60A")
        val inactiveColor = Color.argb(190, 255, 255, 255)
        val pairs = listOf(
            modeCinematic to CameraMode.CINEMATIC,
            modeVideo to CameraMode.VIDEO,
            modePhoto to CameraMode.PHOTO,
            modePortrait to CameraMode.PORTRAIT,
            modeNight to CameraMode.NIGHT,
            modePano to CameraMode.PANO
        )
        for ((tv, m) in pairs) {
            tv.setTextColor(if (m == currentMode) activeColor else inactiveColor)
        }

        focusOverlay.cinematicLetterbox = currentMode == CameraMode.CINEMATIC
        focusOverlay.panoGuideActive = currentMode == CameraMode.PANO
        portraitControlBar.visibility = if (currentMode == CameraMode.PORTRAIT) View.VISIBLE else View.GONE

        val isVid = currentMode == CameraMode.VIDEO || currentMode == CameraMode.CINEMATIC
        btnVideoSpec.visibility = if (isVid) View.VISIBLE else View.GONE
        btnLivePhoto.visibility = if (currentMode == CameraMode.PHOTO) View.VISIBLE else View.GONE

        shutterInner.setBackgroundColor(if (isVid) Color.parseColor("#FF3B30") else Color.WHITE)
        updateTopBarLabels()
    }

    private fun updateTopBarLabels() {
        btnFlash.text = when (flashMode) {
            ImageCapture.FLASH_MODE_ON -> "⚡ON"
            ImageCapture.FLASH_MODE_OFF -> "⚡OFF"
            else -> "⚡AUTO"
        }
        btnFlash.setTextColor(if (flashMode == ImageCapture.FLASH_MODE_ON) Color.parseColor("#FFD60A") else Color.WHITE)

        btnLivePhoto.text = if (livePhotoEnabled) "◎ LIVE" else "◎"
        btnLivePhoto.setTextColor(if (livePhotoEnabled) Color.parseColor("#FFD60A") else Color.argb(180, 255, 255, 255))

        val resTxt = if (video4k) "4K" else "HD"
        val fpsTxt = if (currentMode == CameraMode.CINEMATIC) "24" else if (video60fps) "60" else "30"
        btnVideoSpec.text = "$resTxt · $fpsTxt"

        btnDrawerHdr.text = if (hdrEnabled) "HDR: Auto" else "HDR: Off"
        btnDrawerTimer.text = if (timerSeconds == 0) "Timer: Off" else "Timer: ${timerSeconds}s"
        btnDrawerAspect.text = "Ratio: $aspectMode"
        btnDrawerStyle.text = "Style: ${photoStyle.label}"
        btnDrawerGrid.text = if (focusOverlay.showGrid) "Grid: On" else "Grid: Off"
    }

    private fun setZoomTarget(target: Float) {
        val clamped = target.coerceIn(minZoomRatio, maxZoomRatio)
        camera?.cameraControl?.setZoomRatio(clamped)
        currentZoomRatio = clamped
        hapticTick()
        updateZoomPills()
    }

    private fun updateZoomPills() {
        val pills = listOf(zoom05 to 0.5f, zoom1 to 1.0f, zoom2 to 2.0f, zoom5 to 5.0f)
        val closest = pills.minByOrNull { abs(it.second - currentZoomRatio) }?.first
        for ((tv, stop) in pills) {
            val active = tv == closest
            tv.setBackgroundResource(if (active) R.drawable.bg_zoom_pill_active else R.drawable.bg_zoom_pill)
            tv.setTextColor(if (active) Color.parseColor("#FFD60A") else Color.WHITE)
            tv.text = if (active) {
                String.format(Locale.US, "%.1f×", currentZoomRatio)
            } else {
                if (stop < 1f) ".5" else "${stop.toInt()}"
            }
        }
    }

    private fun onShutterPressed() {
        hapticTick()
        when (currentMode) {
            CameraMode.VIDEO, CameraMode.CINEMATIC -> toggleVideoRecording()
            CameraMode.PANO -> togglePanoramaCapture()
            else -> {
                if (isBusyCapturing) return
                if (timerSeconds > 0) {
                    runCountdownThenCapture(timerSeconds)
                } else {
                    executePhotoCapture()
                }
            }
        }
    }

    private fun runCountdownThenCapture(seconds: Int) {
        isBusyCapturing = true
        txtCountdownBig.visibility = View.VISIBLE
        object : CountDownTimer(seconds * 1000L, 1000L) {
            override fun onTick(millisUntilFinished: Long) {
                val sec = ((millisUntilFinished + 900L) / 1000L).toInt()
                txtCountdownBig.text = sec.toString()
                hapticTick()
            }
            override fun onFinish() {
                txtCountdownBig.visibility = View.GONE
                isBusyCapturing = false
                executePhotoCapture()
            }
        }.start()
    }

    private fun executePhotoCapture() {
        val ic = imageCapture ?: return
        isBusyCapturing = true
        flashShutterFeedback()

        if (currentMode == CameraMode.NIGHT) {
            captureNightModeBurst(ic)
            return
        }

        // If Live Photo is enabled in PHOTO mode, record a 1.8s motion clip alongside the still!
        var liveVideoUriStr: String? = null
        if (currentMode == CameraMode.PHOTO && livePhotoEnabled && videoCapture != null) {
            startLivePhotoClip { savedVidUri ->
                liveVideoUriStr = savedVidUri?.toString()
            }
        }

        ic.takePicture(cameraExecutor, object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                try {
                    val rawBmp = imageProxyToBitmap(image)
                    val rot = image.imageInfo.rotationDegrees
                    image.close()

                    if (rawBmp != null) {
                        var processed = CameraImageProcessor.rotateAndCrop(
                            rawBmp, rot, lensFacing == CameraSelector.LENS_FACING_FRONT, aspectMode
                        )
                        if (currentMode == CameraMode.PORTRAIT) {
                            val port = CameraImageProcessor.applyPortraitEffect(
                                processed, lastFocusNormX, lastFocusNormY, portraitFStop, portraitLighting
                            )
                            if (port != processed) processed.recycle()
                            processed = port
                        } else if (photoStyle != CameraImageProcessor.PhotoStyle.STANDARD) {
                            val styled = CameraImageProcessor.applyPhotographicStyle(processed, photoStyle)
                            if (styled != processed) processed.recycle()
                            processed = styled
                        }

                        val prefix = when (currentMode) {
                            CameraMode.PORTRAIT -> "PORTRAIT"
                            else -> if (livePhotoEnabled) "LIVE" else "IMG"
                        }
                        val savedUri = CameraImageProcessor.saveBitmapToGallery(this@IosCameraActivity, processed, prefix)
                        val thumb = Bitmap.createScaledBitmap(processed, 120, 120, true)
                        processed.recycle()

                        mainHandler.post {
                            if (savedUri != null) {
                                lastSavedUri = savedUri
                                lastSavedIsVideo = false
                                imgLastThumb.setImageBitmap(thumb)
                                // Link Live Photo clip if recorded
                                if (livePhotoEnabled) {
                                    mainHandler.postDelayed({
                                        val vid = liveVideoUriStr
                                        if (vid != null) {
                                            getSharedPreferences("live_photos_map", Context.MODE_PRIVATE)
                                                .edit().putString(savedUri.toString(), vid).apply()
                                        }
                                    }, 2100L)
                                }
                            }
                            isBusyCapturing = false
                        }
                    } else {
                        mainHandler.post { isBusyCapturing = false }
                    }
                } catch (_: Exception) {
                    try { image.close() } catch (_: Exception) {}
                    mainHandler.post { isBusyCapturing = false }
                }
            }

            override fun onError(exception: ImageCaptureException) {
                mainHandler.post {
                    Toast.makeText(this@IosCameraActivity, "Capture error: ${exception.message}", Toast.LENGTH_SHORT).show()
                    isBusyCapturing = false
                }
            }
        })
    }

    private fun captureNightModeBurst(ic: ImageCapture) {
        showStatusPill("🌙 Hold Still (Night Mode)...")
        val burstFrames = mutableListOf<Bitmap>()
        val targetCount = 4

        fun captureNext(remaining: Int) {
            if (remaining <= 0) {
                cameraExecutor.execute {
                    try {
                        val merged = CameraImageProcessor.mergeNightBurst(burstFrames)
                        burstFrames.forEach { it.recycle() }
                        val savedUri = CameraImageProcessor.saveBitmapToGallery(this, merged, "NIGHT")
                        val thumb = Bitmap.createScaledBitmap(merged, 120, 120, true)
                        merged.recycle()
                        mainHandler.post {
                            if (savedUri != null) {
                                lastSavedUri = savedUri
                                lastSavedIsVideo = false
                                imgLastThumb.setImageBitmap(thumb)
                            }
                            showStatusPill("🌙 Night Photo Saved")
                            isBusyCapturing = false
                        }
                    } catch (_: Exception) {
                        mainHandler.post { isBusyCapturing = false }
                    }
                }
                return
            }

            ic.takePicture(cameraExecutor, object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val bmp = imageProxyToBitmap(image)
                    val rot = image.imageInfo.rotationDegrees
                    image.close()
                    if (bmp != null) {
                        val rotated = CameraImageProcessor.rotateAndCrop(
                            bmp, rot, lensFacing == CameraSelector.LENS_FACING_FRONT, aspectMode
                        )
                        // Downscale slightly if >2400px so 4-frame merge stays ultra fast and OOM-safe
                        val finalFrame = if (rotated.width > 2000 || rotated.height > 2000) {
                            val scale = 2000f / maxOf(rotated.width, rotated.height)
                            val s = Bitmap.createScaledBitmap(
                                rotated, (rotated.width * scale).toInt(), (rotated.height * scale).toInt(), true
                            )
                            rotated.recycle()
                            s
                        } else rotated
                        burstFrames.add(finalFrame)
                    }
                    captureNext(remaining - 1)
                }

                override fun onError(exception: ImageCaptureException) {
                    captureNext(0)
                }
            })
        }

        captureNext(targetCount)
    }

    @SuppressLint("MissingPermission")
    private fun startLivePhotoClip(onSaved: (Uri?) -> Unit) {
        val vc = videoCapture ?: return
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val cv = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "LIVE_CLIP_${ts}.mp4")
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "DCIM/NothingiOSCamera")
        }
        val opts = MediaStoreOutputOptions.Builder(contentResolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
            .setContentValues(cv).build()
        val prep = vc.output.prepareRecording(this, opts)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            prep.withAudioEnabled()
        }
        val liveRec = prep.start(ContextCompat.getMainExecutor(this)) { event ->
            if (event is VideoRecordEvent.Finalize && !event.hasError()) {
                onSaved(event.outputResults.outputUri)
            }
        }
        mainHandler.postDelayed({
            try { liveRec.stop() } catch (_: Exception) {}
        }, 1700L)
    }

    @SuppressLint("MissingPermission")
    private fun toggleVideoRecording() {
        if (isRecordingVideo) {
            activeRecording?.stop()
            activeRecording = null
            isRecordingVideo = false
            txtRecordTimer.visibility = View.GONE
            shutterInner.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
            return
        }

        val vc = videoCapture ?: return
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val prefix = if (currentMode == CameraMode.CINEMATIC) "CINEMA" else "VID"
        val cv = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "${prefix}_${ts}.mp4")
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "DCIM/NothingiOSCamera")
        }
        val opts = MediaStoreOutputOptions.Builder(contentResolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
            .setContentValues(cv).build()
        val prep = vc.output.prepareRecording(this, opts)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            prep.withAudioEnabled()
        }

        isRecordingVideo = true
        recordStartMs = System.currentTimeMillis()
        txtRecordTimer.visibility = View.VISIBLE
        txtRecordTimer.text = "00:00"
        mainHandler.post(recordTimerRunnable)
        shutterInner.animate().scaleX(0.55f).scaleY(0.55f).setDuration(140).start()

        activeRecording = prep.start(ContextCompat.getMainExecutor(this)) { event ->
            if (event is VideoRecordEvent.Finalize) {
                isRecordingVideo = false
                txtRecordTimer.visibility = View.GONE
                shutterInner.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
                if (!event.hasError()) {
                    lastSavedUri = event.outputResults.outputUri
                    lastSavedIsVideo = true
                    showStatusPill(if (currentMode == CameraMode.CINEMATIC) "🎬 Cinematic Video Saved" else "Video Saved")
                }
            }
        }
    }

    private fun togglePanoramaCapture() {
        if (!isCapturingPano) {
            panoFrames.forEach { it.recycle() }
            panoFrames.clear()
            panoYawAccum = 0f
            lastPanoCaptureYaw = 0f
            lastGyroTimeNs = 0L
            isCapturingPano = true
            focusOverlay.panoProgress = 0f
            shutterInner.setBackgroundColor(Color.parseColor("#FF3B30"))
            showStatusPill("Pan slowly left → right")
            captureOnePanoFrame()
        } else {
            finishPanoramaCapture()
        }
    }

    private fun captureOnePanoFrame() {
        val bmp = previewView.bitmap ?: return
        val copy = bmp.copy(Bitmap.Config.ARGB_8888, false)
        panoFrames.add(copy)
        if (panoFrames.size >= 22) {
            finishPanoramaCapture()
        }
    }

    private fun finishPanoramaCapture() {
        if (!isCapturingPano) return
        isCapturingPano = false
        shutterInner.setBackgroundColor(Color.WHITE)
        showStatusPill("Stitching Panorama...")
        val snapshot = panoFrames.toList()
        panoFrames.clear()

        cameraExecutor.execute {
            val stitched = CameraImageProcessor.stitchPanorama(snapshot)
            snapshot.forEach { it.recycle() }
            val uri = if (stitched != null) CameraImageProcessor.saveBitmapToGallery(this, stitched, "PANO") else null
            val thumb = stitched?.let { Bitmap.createScaledBitmap(it, 120, 120, true) }
            stitched?.recycle()
            mainHandler.post {
                if (uri != null && thumb != null) {
                    lastSavedUri = uri
                    lastSavedIsVideo = false
                    imgLastThumb.setImageBitmap(thumb)
                    showStatusPill("Panorama Saved")
                }
                focusOverlay.panoProgress = 0f
            }
        }
    }

    private fun imageProxyToBitmap(image: ImageProxy): Bitmap? {
        return try {
            val plane = image.planes.firstOrNull() ?: return null
            val buf = plane.buffer
            val bytes = ByteArray(buf.remaining())
            buf.get(bytes)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    private fun flashShutterFeedback() {
        shutterFlashView.alpha = 0.85f
        shutterFlashView.visibility = View.VISIBLE
        shutterFlashView.animate().alpha(0f).setDuration(140).withEndAction {
            shutterFlashView.visibility = View.GONE
        }.start()
    }

    private val hideStatusRunnable = Runnable {
        txtStatusBanner.visibility = View.GONE
    }

    private fun showStatusPill(msg: String) {
        txtStatusBanner.text = msg
        txtStatusBanner.visibility = View.VISIBLE
        txtStatusBanner.removeCallbacks(hideStatusRunnable)
        txtStatusBanner.postDelayed(hideStatusRunnable, 2200L)
    }

    private fun hapticTick() {
        try {
            val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            v.vibrate(VibrationEffect.createOneShot(16, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (_: Exception) {
        }
    }

    override fun onResume() {
        super.onResume()
        sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
        sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    override fun onPause() {
        super.onPause()
        sensorManager.unregisterListener(this)
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return
        when (event.sensor.type) {
            Sensor.TYPE_GRAVITY -> {
                val gx = event.values[0]
                val gy = event.values[1]
                val angleRad = atan2(gx.toDouble(), gy.toDouble())
                focusOverlay.rollDegrees = Math.toDegrees(angleRad).toFloat()
                if (isCapturingPano) {
                    focusOverlay.panoTiltOffsetPx = (event.values[2] * 5f).coerceIn(-38f, 38f)
                }
            }
            Sensor.TYPE_GYROSCOPE -> {
                if (!isCapturingPano) return
                if (lastGyroTimeNs != 0L) {
                    val dt = (event.timestamp - lastGyroTimeNs) / 1_000_000_000f
                    val yawDeltaDeg = Math.toDegrees((abs(event.values[1]) * dt).toDouble()).toFloat()
                    panoYawAccum += yawDeltaDeg
                    focusOverlay.panoProgress = (panoYawAccum / 120f).coerceIn(0f, 1f)
                    if (panoYawAccum - lastPanoCaptureYaw >= 6.5f) {
                        lastPanoCaptureYaw = panoYawAccum
                        mainHandler.post { captureOnePanoFrame() }
                    }
                    if (panoYawAccum >= 120f) {
                        mainHandler.post { finishPanoramaCapture() }
                    }
                }
                lastGyroTimeNs = event.timestamp
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun applyProManualControls() {
        val cam = camera ?: return
        try {
            val c2 = Camera2CameraControl.from(cam.cameraControl)
            val optBuilder = CaptureRequestOptions.Builder()
            if (proManualEnabled && (isoSteps[isoIdx] > 0 || shutterStepsNs[shutterIdx] > 0L)) {
                optBuilder.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_OFF)
                val iso = if (isoSteps[isoIdx] > 0) isoSteps[isoIdx] else 400
                val exp = if (shutterStepsNs[shutterIdx] > 0L) shutterStepsNs[shutterIdx] else 16_666_666L
                optBuilder.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, iso)
                optBuilder.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, exp)
            } else {
                optBuilder.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_ON)
            }
            optBuilder.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, wbModes[wbIdx].first)
            c2.setCaptureRequestOptions(optBuilder.build())
        } catch (_: Exception) {
        }
    }

    private fun runVisualIntelligenceCapture() {
        val bmp = previewView.bitmap
        if (bmp == null) {
            Toast.makeText(this, "Aim camera at an object first", Toast.LENGTH_SHORT).show()
            return
        }
        showStatusPill("👁️ Visual Intelligence...")
        cameraExecutor.execute {
            val copy = bmp.copy(Bitmap.Config.ARGB_8888, false)
            val uri = CameraImageProcessor.saveBitmapToGallery(this, copy, "VISUAL_ASK")
            copy.recycle()
            mainHandler.post {
                if (uri != null) {
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = "image/jpeg"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivity(Intent.createChooser(share, "Visual Intelligence — Ask Gemini / Lens"))
                }
            }
        }
    }

    private fun checkLensCleanlinessHint() {
        val bmp = previewView.bitmap ?: return
        val small = Bitmap.createScaledBitmap(bmp, 64, 64, true)
        var sum = 0L; var sumSq = 0L
        val px = IntArray(64 * 64)
        small.getPixels(px, 0, 64, 0, 0, 64, 64)
        small.recycle()
        for (p in px) {
            val luma = (((p shr 16) and 0xFF) * 299 + ((p shr 8) and 0xFF) * 587 + (p and 0xFF) * 114) / 1000
            sum += luma
            sumSq += luma * luma
        }
        val mean = sum / px.size.toDouble()
        val variance = (sumSq / px.size.toDouble()) - (mean * mean)
        // Very low contrast in bright light often indicates a smudged lens
        if (mean > 85.0 && variance < 110.0) {
            showStatusPill("✨ Tip: Clean Camera Lens for Sharper Shots")
        }
    }

}
