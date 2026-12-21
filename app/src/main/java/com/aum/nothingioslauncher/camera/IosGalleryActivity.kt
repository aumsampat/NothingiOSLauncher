package com.aum.nothingioslauncher

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import android.widget.VideoView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat

class IosGalleryActivity : AppCompatActivity() {

    private lateinit var imgViewer: ImageView
    private lateinit var videoViewer: VideoView
    private lateinit var liveBadge: TextView
    private lateinit var txtHint: TextView

    private var mediaUri: Uri? = null
    private var liveVideoUri: Uri? = null
    private var isVideo: Boolean = false

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        setContentView(R.layout.activity_ios_gallery)

        imgViewer = findViewById(R.id.galleryImageView)
        videoViewer = findViewById(R.id.galleryVideoView)
        liveBadge = findViewById(R.id.galleryLiveBadge)
        txtHint = findViewById(R.id.galleryLiveHint)

        val uriStr = intent.getStringExtra("media_uri")
        isVideo = intent.getBooleanExtra("is_video", false)
        mediaUri = uriStr?.let { Uri.parse(it) }

        if (mediaUri == null) {
            finish()
            return
        }

        val liveMap = getSharedPreferences("live_photos_map", Context.MODE_PRIVATE)
        val liveClipStr = liveMap.getString(mediaUri.toString(), null)
        liveVideoUri = liveClipStr?.let { Uri.parse(it) }

        if (isVideo) {
            imgViewer.visibility = View.GONE
            videoViewer.visibility = View.VISIBLE
            videoViewer.setVideoURI(mediaUri)
            videoViewer.setOnPreparedListener { mp ->
                mp.isLooping = true
                videoViewer.start()
            }
        } else {
            imgViewer.visibility = View.VISIBLE
            videoViewer.visibility = View.GONE
            imgViewer.setImageURI(mediaUri)

            if (liveVideoUri != null) {
                liveBadge.visibility = View.VISIBLE
                txtHint.visibility = View.VISIBLE
                imgViewer.setOnTouchListener { _, event ->
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            videoViewer.visibility = View.VISIBLE
                            videoViewer.setVideoURI(liveVideoUri)
                            videoViewer.setOnPreparedListener { mp ->
                                mp.isLooping = true
                                videoViewer.start()
                            }
                            true
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            try { videoViewer.stopPlayback() } catch (_: Exception) {}
                            videoViewer.visibility = View.GONE
                            true
                        }
                        else -> false
                    }
                }
            }
        }

        findViewById<TextView>(R.id.btnGalleryClose).setOnClickListener { finish() }

        val btnEnhance = findViewById<TextView>(R.id.btnGalleryEnhance)
        val btnSaveFrame = findViewById<TextView>(R.id.btnGallerySaveFrame)
        btnEnhance.visibility = if (isVideo) View.GONE else View.VISIBLE
        btnSaveFrame.visibility = if (isVideo) View.VISIBLE else View.GONE

        // iOS 26/27 One-Tap Auto-Enhance Retouch
        btnEnhance.setOnClickListener {
            val u = mediaUri ?: return@setOnClickListener
            try {
                val orig = contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it) }
                if (orig != null) {
                    val enhanced = CameraImageProcessor.applyPhotographicStyle(
                        orig, CameraImageProcessor.PhotoStyle.RICH_CONTRAST
                    )
                    val newUri = CameraImageProcessor.saveBitmapToGallery(this, enhanced, "ENHANCED")
                    orig.recycle()
                    if (newUri != null) {
                        mediaUri = newUri
                        imgViewer.setImageBitmap(enhanced)
                        Toast.makeText(this, "Enhanced copy saved to DCIM/NothingiOSCamera", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (_: Exception) {
                Toast.makeText(this, "Could not enhance image", Toast.LENGTH_SHORT).show()
            }
        }

        // iOS 27 Save Any Video Frame as High-Res Photo
        btnSaveFrame.setOnClickListener {
            val u = mediaUri ?: return@setOnClickListener
            try {
                val retriever = MediaMetadataRetriever()
                retriever.setDataSource(this, u)
                val posUs = videoViewer.currentPosition.toLong() * 1000L
                val frame = retriever.getFrameAtTime(posUs, MediaMetadataRetriever.OPTION_CLOSEST)
                retriever.release()
                if (frame != null) {
                    CameraImageProcessor.saveBitmapToGallery(this, frame, "VIDEO_FRAME")
                    frame.recycle()
                    Toast.makeText(this, "Video frame saved as Photo!", Toast.LENGTH_SHORT).show()
                }
            } catch (_: Exception) {
                Toast.makeText(this, "Could not extract frame", Toast.LENGTH_SHORT).show()
            }
        }

        findViewById<TextView>(R.id.btnGalleryShare).setOnClickListener {
            val u = mediaUri ?: return@setOnClickListener
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = if (isVideo) "video/*" else "image/*"
                putExtra(Intent.EXTRA_STREAM, u)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(shareIntent, "Share or AirDrop"))
        }

        findViewById<TextView>(R.id.btnGalleryDelete).setOnClickListener {
            try {
                mediaUri?.let { contentResolver.delete(it, null, null) }
                Toast.makeText(this, "Deleted", Toast.LENGTH_SHORT).show()
                finish()
            } catch (_: Exception) {
                Toast.makeText(this, "Could not delete item", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
