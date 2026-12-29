package com.moraxyc.passportreader.mrz

import android.annotation.SuppressLint
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.Size
import android.view.MotionEvent
import android.view.Surface
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import com.moraxyc.passportreader.R
import com.moraxyc.passportreader.databinding.ActivityMrzScanBinding
import java.util.concurrent.Executor

internal class MrzCamera(
    private val activity: AppCompatActivity,
    private val binding: ActivityMrzScanBinding,
    private val executor: Executor,
    private val analyzer: ImageAnalysis.Analyzer,
    private val onRotation: () -> Unit,
    private val onReady: () -> Unit,
    private val onUnavailable: () -> Unit,
) {
    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var torchEnabled = false
    private var starting = false
    val isBound get() = camera != null
    val hasFlash get() = camera?.cameraInfo?.hasFlashUnit() == true
    private val displayManager = activity.getSystemService(DisplayManager::class.java)
    private var lastDisplayRotation = currentDisplayRotation()

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
            if (currentDisplayRotation() != lastDisplayRotation) updateRotation()
        }
    }

    init {
        displayManager?.registerDisplayListener(displayListener, Handler(Looper.getMainLooper()))
        binding.torchButton.setOnClickListener { toggleTorch() }
        setupTapToFocus()
    }

    fun updateRotation() {
        lastDisplayRotation = currentDisplayRotation()
        imageAnalysis?.targetRotation = lastDisplayRotation
        onRotation()
    }

    fun close() {
        displayManager?.unregisterDisplayListener(displayListener)
        imageAnalysis?.clearAnalyzer()
        cameraProvider?.unbindAll()
    }

    private fun currentDisplayRotation(): Int {
        val fromView = binding.previewView.display?.rotation
        if (fromView != null) return fromView
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activity.display?.rotation ?: Surface.ROTATION_0
        } else {
            @Suppress("DEPRECATION")
            activity.windowManager.defaultDisplay.rotation
        }
    }

    fun start() {
        if (starting || isBound) return
        starting = true
        val future = ProcessCameraProvider.getInstance(activity)
        future.addListener({
            starting = false
            if (activity.isDestroyed || activity.isFinishing) return@addListener
            val provider = try {
                future.get()
            } catch (e: Exception) {
                Log.w("MrzCamera", "CameraProvider unavailable", e)
                onUnavailable()
                return@addListener
            }
            cameraProvider = provider
            if (!provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                onUnavailable()
                return@addListener
            }

            val rotation = currentDisplayRotation()
            lastDisplayRotation = rotation

            val preview = Preview.Builder()
                .setTargetRotation(rotation)
                .build()
                .apply {
                    surfaceProvider = binding.previewView.surfaceProvider
                }

            val resolutionSelector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                .setResolutionStrategy(
                    ResolutionStrategy(
                        Size(1920, 1080),
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER,
                    ),
                )
                .build()

            val analysis = ImageAnalysis.Builder()
                .setResolutionSelector(resolutionSelector)
                .setTargetRotation(rotation)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                .build()
                .apply {
                    setAnalyzer(executor, analyzer)
                }

            try {
                provider.unbindAll()
                val bound = provider.bindToLifecycle(
                    activity,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis,
                )
                camera = bound
                imageAnalysis = analysis
                torchEnabled = false
                updateTorchIcon()
                onReady()
            } catch (e: Exception) {
                Log.w("MrzCamera", "Failed to bind camera use cases", e)
                onUnavailable()
            }
        }, ContextCompat.getMainExecutor(activity))
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupTapToFocus() {
        binding.previewView.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_UP) {
                val activeCamera = camera ?: return@setOnTouchListener false
                val point = binding.previewView.meteringPointFactory.createPoint(event.x, event.y)
                val action = FocusMeteringAction.Builder(point).build()
                activeCamera.cameraControl.startFocusAndMetering(action)
            }
            true
        }
    }

    private fun toggleTorch() {
        val activeCamera = camera ?: return
        if (!activeCamera.cameraInfo.hasFlashUnit()) return
        torchEnabled = !torchEnabled
        activeCamera.cameraControl.enableTorch(torchEnabled)
        updateTorchIcon()
    }

    private fun updateTorchIcon() {
        binding.torchButton.setIconResource(
            if (torchEnabled) R.drawable.ic_flash_on else R.drawable.ic_flash_off,
        )
    }
}
