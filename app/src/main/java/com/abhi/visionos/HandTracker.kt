package com.abhi.visionos

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.PointF
import android.os.SystemClock
import android.util.Log
import androidx.camera.core.ImageProxy
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult
import kotlin.math.hypot

class HandTracker(
    context: Context,
    private val onTrackingResult: (hands: List<List<PointF>>, cursor: PointF?, isPinching: Boolean) -> Unit
) {
    private var handLandmarker: HandLandmarker? = null
    var screenWidth: Int = 1920
    var screenHeight: Int = 1080
    var isFrontCamera: Boolean = false
    var isReady: Boolean = false
        private set

    private var smoothX = -1f
    private var smoothY = -1f
    private var wasPinching = false

    init {
        try {
            val baseOptions = BaseOptions.builder()
                .setModelAssetPath("hand_landmarker.task")
                .build()
            val options = HandLandmarker.HandLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setNumHands(2)
                .setMinHandDetectionConfidence(0.5f)
                .setMinHandPresenceConfidence(0.5f)
                .setMinTrackingConfidence(0.5f)
                .setResultListener { result, _ -> processResult(result) }
                .setErrorListener { e -> Log.e("HandTracker", "MediaPipe error", e) }
                .build()
            handLandmarker = HandLandmarker.createFromOptions(context, options)
            isReady = true
        } catch (e: Exception) {
            Log.e("HandTracker", "hand_landmarker.task missing or init failed: ${e.message}")
            isReady = false
        }
    }

    fun analyzeImage(imageProxy: ImageProxy) {
        val landmarker = handLandmarker
        if (landmarker == null) {
            imageProxy.close()
            return
        }
        try {
            val bitmap = imageProxy.toBitmap()
            val matrix = Matrix().apply {
                postRotate(imageProxy.imageInfo.rotationDegrees.toFloat())
                if (isFrontCamera) {
                    postScale(-1f, 1f, bitmap.width / 2f, bitmap.height / 2f)
                }
            }
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            val mpImage = BitmapImageBuilder(rotated).build()
            landmarker.detectAsync(mpImage, SystemClock.uptimeMillis())
        } catch (e: Exception) {
            Log.e("HandTracker", "Frame error: ${e.message}")
        } finally {
            imageProxy.close()
        }
    }

    private fun processResult(result: HandLandmarkerResult) {
        val allHands = result.landmarks()
        if (allHands.isEmpty()) {
            wasPinching = false
            onTrackingResult(emptyList(), null, false)
            return
        }

        val mappedHands = allHands.map { hand ->
            hand.map { lm -> PointF(lm.x() * screenWidth, lm.y() * screenHeight) }
        }

        val primary = allHands[0]
        val thumbTip = primary[4]
        val indexTip = primary[8]
        val midX = ((thumbTip.x() + indexTip.x()) * 0.5f) * screenWidth
        val midY = ((thumbTip.y() + indexTip.y()) * 0.5f) * screenHeight

        if (smoothX < 0f) {
            smoothX = midX
            smoothY = midY
        } else {
            val alpha = 0.35f
            smoothX += (midX - smoothX) * alpha
            smoothY += (midY - smoothY) * alpha
        }

        val pinchDist = hypot(
            (thumbTip.x() - indexTip.x()).toDouble(),
            (thumbTip.y() - indexTip.y()).toDouble()
        ).toFloat()

        val pinching = if (wasPinching) pinchDist < 0.085f else pinchDist < 0.055f
        wasPinching = pinching

        onTrackingResult(mappedHands, PointF(smoothX, smoothY), pinching)
    }

    fun close() {
        handLandmarker?.close()
    }
}
