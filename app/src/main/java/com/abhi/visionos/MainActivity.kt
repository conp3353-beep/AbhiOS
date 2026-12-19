package com.abhi.visionos

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.PointF
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var rootContainer: FrameLayout
    private lateinit var cameraPreview: PreviewView
    private lateinit var windowsContainer: FrameLayout
    private lateinit var handOverlay: HandOverlayView
    private lateinit var statusText: TextView
    private lateinit var dockContainer: LinearLayout
    private lateinit var btnHandToggle: Button

    private val openWindows = mutableListOf<SpatialWindowView>()
    private val cameraExecutor = Executors.newSingleThreadExecutor()
    private var handTracker: HandTracker? = null

    private var useFrontCamera = false
    private var handTrackingEnabled = true

    private var virtualDownTime = 0L
    private var isVirtualTouching = false
    private var lastCursor = PointF(0f, 0f)

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startCamera() else {
            statusText.text = "Abhi Vision OS  |  Camera Denied"
            Toast.makeText(this, "Camera permission needed for AR & Hand Tracking", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
        )

        rootContainer = findViewById(R.id.rootContainer)
        cameraPreview = findViewById(R.id.cameraPreview)
        windowsContainer = findViewById(R.id.windowsContainer)
        handOverlay = findViewById(R.id.handOverlay)
        statusText = findViewById(R.id.statusText)
        dockContainer = findViewById(R.id.dockContainer)
        btnHandToggle = findViewById(R.id.btnHandToggle)

        setupDock()
        setupTopButtons()

        handTracker = HandTracker(this) { hands, cursor, isPinching ->
            runOnUiThread {
                if (!handTrackingEnabled) return@runOnUiThread
                handOverlay.updateHands(hands, cursor, isPinching)
                statusText.text = if (hands.isNotEmpty()) {
                    "Abhi Vision OS  |  Hands: ${hands.size} ${if (isPinching) "(PINCH)" else ""}"
                } else {
                    "Abhi Vision OS  |  Searching Hand..."
                }
                handleVirtualPinchTouch(cursor, isPinching)
            }
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }

        windowsContainer.post {
            handTracker?.screenWidth = rootContainer.width
            handTracker?.screenHeight = rootContainer.height
            openAppWindow("YouTube", "https://m.youtube.com", 480, 300)
            openAppWindow("Google", "https://www.google.com", 360, 290)
            arrangeWindows()
        }
    }

    private fun setupTopButtons() {
        findViewById<Button>(R.id.btnFlipCam).setOnClickListener {
            useFrontCamera = !useFrontCamera
            handTracker?.isFrontCamera = useFrontCamera
            startCamera()
        }

        findViewById<Button>(R.id.btnArrange).setOnClickListener {
            arrangeWindows()
        }

        btnHandToggle.setOnClickListener {
            handTrackingEnabled = !handTrackingEnabled
            btnHandToggle.text = if (handTrackingEnabled) "Hand: ON" else "Hand: OFF"
            if (!handTrackingEnabled) {
                handOverlay.clear()
                statusText.text = "Abhi Vision OS  |  Touch Mode"
            }
        }
    }

    private fun setupDock() {
        val apps = listOf(
            Triple("▶ YouTube", "https://m.youtube.com", "#DC2626"),
            Triple("G Google", "https://www.google.com", "#2563EB"),
            Triple("♫ Spotify", "https://open.spotify.com", "#16A34A"),
            Triple("◎ Insta", "https://www.instagram.com", "#DB2777"),
            Triple("📍 Maps", "https://maps.google.com", "#D97706"),
            Triple("✕ Clear All", "CLEAR", "#475569")
        )

        val density = resources.displayMetrics.density
        for ((label, url, colorHex) in apps) {
            val btn = TextView(this).apply {
                text = label
                setTextColor(Color.WHITE)
                textSize = 13f
                gravity = Gravity.CENTER
                setPadding((14 * density).toInt(), (9 * density).toInt(), (14 * density).toInt(), (9 * density).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginEnd = (8 * density).toInt()
                }
                background = GradientDrawable().apply {
                    setColor(Color.parseColor(colorHex))
                    cornerRadius = 14f * density
                }
                setOnClickListener {
                    if (url == "CLEAR") {
                        openWindows.toList().forEach { win ->
                            win.webView.destroy()
                            windowsContainer.removeView(win)
                        }
                        openWindows.clear()
                    } else {
                        val isWide = label.contains("YouTube")
                        openAppWindow(label, url, if (isWide) 480 else 360, 295)
                    }
                }
            }
            dockContainer.addView(btn)
        }
    }

    private fun openAppWindow(title: String, url: String, widthDp: Int, heightDp: Int) {
        val win = SpatialWindowView(this, title, url, widthDp, heightDp) { closing ->
            windowsContainer.removeView(closing)
            openWindows.remove(closing)
        }
        val offset = (openWindows.size % 4) * 35f
        win.x = (windowsContainer.width * 0.2f) + offset
        win.y = 140f + offset
        windowsContainer.addView(win)
        openWindows.add(win)
        win.post { win.applySpatialWallTilt() }
    }

    private fun arrangeWindows() {
        val count = openWindows.size
        if (count == 0) return
        val totalW = windowsContainer.width.toFloat()
        val totalH = windowsContainer.height.toFloat()
        val spacing = totalW / (count + 1)

        openWindows.forEachIndexed { idx, win ->
            val targetX = spacing * (idx + 1) - (win.width / 2f)
            val targetY = (totalH - win.height) / 2f - 20f
            win.animate()
                .x(targetX.coerceIn(20f, (totalW - win.width - 20f).coerceAtLeast(20f)))
                .y(targetY.coerceIn(90f, (totalH - win.height - 90f).coerceAtLeast(90f)))
                .setDuration(250)
                .withEndAction { win.applySpatialWallTilt() }
                .start()
        }
    }

    private fun handleVirtualPinchTouch(cursor: PointF?, isPinching: Boolean) {
        val now = SystemClock.uptimeMillis()
        if (cursor != null && isPinching) {
            lastCursor = cursor
            if (!isVirtualTouching) {
                virtualDownTime = now
                isVirtualTouching = true
                val down = MotionEvent.obtain(virtualDownTime, now, MotionEvent.ACTION_DOWN, cursor.x, cursor.y, 0)
                rootContainer.dispatchTouchEvent(down)
                down.recycle()
            } else {
                val move = MotionEvent.obtain(virtualDownTime, now, MotionEvent.ACTION_MOVE, cursor.x, cursor.y, 0)
                rootContainer.dispatchTouchEvent(move)
                move.recycle()
            }
        } else if (isVirtualTouching) {
            isVirtualTouching = false
            val up = MotionEvent.obtain(virtualDownTime, now, MotionEvent.ACTION_UP, lastCursor.x, lastCursor.y, 0)
            rootContainer.dispatchTouchEvent(up)
            up.recycle()
        }
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(cameraPreview.surfaceProvider)
            }

            val imageAnalysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .build()
                .also { analysis ->
                    analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                        if (handTrackingEnabled && handTracker?.isReady == true) {
                            handTracker?.analyzeImage(imageProxy)
                        } else {
                            imageProxy.close()
                        }
                    }
                }

            val selector = if (useFrontCamera) {
                CameraSelector.DEFAULT_FRONT_CAMERA
            } else {
                CameraSelector.DEFAULT_BACK_CAMERA
            }

            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(this, selector, preview, imageAnalysis)
                if (handTracker?.isReady == false) {
                    statusText.text = "Abhi Vision OS  |  AR Ready (Touch)"
                }
            } catch (e: Exception) {
                statusText.text = "Camera Error: ${e.localizedMessage}"
            }
        }, ContextCompat.getMainExecutor(this))
    }

    override fun onDestroy() {
        super.onDestroy()
        handTracker?.close()
        cameraExecutor.shutdown()
    }
}
