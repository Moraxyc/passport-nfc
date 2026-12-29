package com.moraxyc.passportreader

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.util.Size
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.Surface
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import com.google.android.material.snackbar.Snackbar
import com.moraxyc.passportreader.databinding.ActivityMrzScanBinding
import com.moraxyc.passportreader.mrz.MrzAccessKey
import com.moraxyc.passportreader.mrz.MrzConsensus
import java.time.LocalDate
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class MrzScanActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMrzScanBinding
    private val ocrExecutor = Executors.newSingleThreadExecutor()
    private val ocrEngine by lazy { MrzOcrEngine() }
    private val consensus = MrzConsensus()
    private val pausedForPhoto = AtomicBoolean(false)
    private val finished = AtomicBoolean(false)
    private val ocrReady = AtomicBoolean(false)
    private var ocrModelState: OcrModelState? = null
    @StringRes private var statusHint = R.string.scan_mrz_hint

    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var torchEnabled = false
    private var cropBitmap: Bitmap? = null
    private var permissionRequested = false
    private var lastDisplayRotation = Surface.ROTATION_0
    private var displayManager: DisplayManager? = null

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
            val rotation = currentDisplayRotation()
            if (rotation != lastDisplayRotation) {
                lastDisplayRotation = rotation
                imageAnalysis?.targetRotation = rotation
                consensus.reset()
                binding.mrzOverlay.setLocking(false)
            }
        }
    }

    private val requestCameraPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            startCamera()
        } else {
            showCameraUnavailable(needsSettings = !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA))
        }
    }

    private val pickPhoto = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            processGalleryPhoto(uri)
        }
    }

    private val backHandler = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            if (cropBitmap != null) {
                exitCropMode()
            } else {
                finish()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        binding = ActivityMrzScanBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyInsets()
        applyOrientationSpacing(resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
        onBackPressedDispatcher.addCallback(this, backHandler)

        displayManager = getSystemService(DisplayManager::class.java)
        lastDisplayRotation = currentDisplayRotation()
        displayManager?.registerDisplayListener(displayListener, Handler(Looper.getMainLooper()))

        binding.closeButton.setOnClickListener { backHandler.handleOnBackPressed() }
        binding.torchButton.setOnClickListener { toggleTorch() }
        binding.pickPhotoButton.setOnClickListener { launchPhotoPicker() }
        binding.repickPhotoButton.setOnClickListener { launchPhotoPicker() }
        binding.rotatePhotoButton.setOnClickListener { rotateCropPhoto() }
        binding.recognizeCropButton.setOnClickListener { recognizeManualCrop() }
        binding.cameraPermissionButton.setOnClickListener { onCameraPermissionAction() }
        setupTapToFocus()
        binding.pickPhotoButton.isEnabled = false
        // Pre-warm ML Kit recognizer in parallel with camera startup.
        ocrExecutor.execute {
            ocrEngine.ensureModel(applicationContext) { state ->
                runOnUiThread { applyOcrModelState(state) }
            }
        }

        if (hasCameraPermission()) {
            startCamera()
        } else {
            permissionRequested = true
            requestCameraPermission.launch(Manifest.permission.CAMERA)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val rotation = currentDisplayRotation()
        lastDisplayRotation = rotation
        imageAnalysis?.targetRotation = rotation
        consensus.reset()
        binding.mrzOverlay.setLocking(false)
        applyOrientationSpacing(newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE)
        ViewCompat.requestApplyInsets(binding.scanRoot)
    }

    override fun onResume() {
        super.onResume()
        if (cropBitmap == null && camera == null && hasCameraPermission()) {
            startCamera()
        }
    }

    override fun onDestroy() {
        finished.set(true)
        displayManager?.unregisterDisplayListener(displayListener)
        cameraProvider?.unbindAll()
        clearCropBitmap()
        ocrExecutor.execute { ocrEngine.close() }
        ocrExecutor.shutdown()
        super.onDestroy()
    }

    private fun currentDisplayRotation(): Int {
        val fromView = binding.previewView.display?.rotation
        if (fromView != null) return fromView
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display?.rotation ?: Surface.ROTATION_0
        } else {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.rotation
        }
    }

    private fun applyOrientationSpacing(landscape: Boolean) {
        val d = resources.displayMetrics.density
        val topPad = ((if (landscape) 8 else 16) * d).toInt()
        val bottomBase = ((if (landscape) 12 else 24) * d).toInt()
        binding.bottomControls.tag = bottomBase
        binding.bottomControls.updatePadding(top = topPad)
    }

    private fun applyInsets() {
        val topBase = binding.topBar.paddingTop
        val leftTopBase = binding.topBar.paddingLeft
        val rightTopBase = binding.topBar.paddingRight
        val leftBottomBase = binding.bottomControls.paddingLeft
        val rightBottomBase = binding.bottomControls.paddingRight

        ViewCompat.setOnApplyWindowInsetsListener(binding.scanRoot) { _, insets ->
            val safe = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
            )
            val bottomBase = (binding.bottomControls.tag as? Int) ?: binding.bottomControls.paddingBottom
            binding.topBar.updatePadding(
                top = topBase + safe.top,
                left = leftTopBase + safe.left,
                right = rightTopBase + safe.right,
            )
            binding.bottomControls.updatePadding(
                bottom = bottomBase + safe.bottom,
                left = leftBottomBase + safe.left,
                right = rightBottomBase + safe.right,
            )
            insets
        }
        ViewCompat.requestApplyInsets(binding.scanRoot)
    }

    private fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    private fun onCameraPermissionAction() {
        if (permissionRequested && !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)) {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", packageName, null)
                },
            )
        } else {
            permissionRequested = true
            requestCameraPermission.launch(Manifest.permission.CAMERA)
        }
    }

    private fun showCameraUnavailable(needsSettings: Boolean, noCameraHardware: Boolean = false) {
        binding.previewView.isVisible = false
        binding.mrzOverlay.isVisible = false
        binding.torchButton.isVisible = false
        binding.cameraUnavailablePanel.isVisible = true
        if (noCameraHardware) {
            binding.cameraUnavailableText.setText(R.string.no_camera_hint)
            binding.cameraPermissionButton.isVisible = false
        } else {
            binding.cameraUnavailableText.setText(R.string.camera_permission_hint)
            binding.cameraPermissionButton.isVisible = true
            binding.cameraPermissionButton.setText(
                if (needsSettings) R.string.open_app_settings else R.string.grant_camera_permission,
            )
        }
        showStatus(R.string.choose_photo_fallback_hint)
    }

    private fun applyOcrModelState(state: OcrModelState) {
        if (isDestroyed || isFinishing) return
        ocrModelState = state
        ocrReady.set(state == OcrModelState.Ready)
        binding.pickPhotoButton.isEnabled = state == OcrModelState.Ready
        renderStatus()
    }

    private fun showStatus(@StringRes hint: Int) {
        statusHint = hint
        renderStatus()
    }

    private fun renderStatus() {
        when (val state = ocrModelState) {
            is OcrModelState.Downloading -> binding.scanStatusText.text = state.percent
                ?.let { getString(R.string.ocr_model_downloading_progress, it) }
                ?: getString(R.string.ocr_model_downloading)
            OcrModelState.Unavailable -> binding.scanStatusText.setText(R.string.ocr_model_unavailable)
            OcrModelState.Ready, null -> binding.scanStatusText.setText(statusHint)
        }
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            if (isDestroyed || isFinishing) return@addListener
            val provider = try {
                future.get()
            } catch (e: Exception) {
                Log.w(TAG, "CameraProvider unavailable", e)
                showCameraUnavailable(needsSettings = false, noCameraHardware = true)
                return@addListener
            }
            cameraProvider = provider
            if (!provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                showCameraUnavailable(needsSettings = false, noCameraHardware = true)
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
                    setAnalyzer(ocrExecutor, ::analyzeFrame)
                }

            try {
                provider.unbindAll()
                val bound = provider.bindToLifecycle(
                    this,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis,
                )
                camera = bound
                imageAnalysis = analysis
                torchEnabled = false
                if (cropBitmap == null) {
                    binding.cameraUnavailablePanel.isVisible = false
                    binding.previewView.isVisible = true
                    binding.mrzOverlay.isVisible = true
                    showStatus(R.string.scan_mrz_hint)
                    binding.torchButton.isVisible = bound.cameraInfo.hasFlashUnit()
                    updateTorchIcon()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to bind camera use cases", e)
                showCameraUnavailable(needsSettings = false, noCameraHardware = true)
            }
        }, ContextCompat.getMainExecutor(this))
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

    private fun analyzeFrame(imageProxy: ImageProxy) {
        if (finished.get() || pausedForPhoto.get() || !ocrReady.get()) {
            imageProxy.close()
            return
        }
        val frameW = imageProxy.width
        val frameH = imageProxy.height
        ocrEngine.recognizeImageProxy(imageProxy, ocrExecutor) { key, elapsedMs ->
            Log.d(TAG, "Frame ${frameW}x${frameH} ms=$elapsedMs hit=${key != null}")
            if (finished.get() || pausedForPhoto.get()) return@recognizeImageProxy

            val nowMs = System.currentTimeMillis()
            if (key == null) {
                if (!consensus.hasPending(nowMs)) {
                    runOnUiThread {
                        if (!isDestroyed && !isFinishing && cropBitmap == null) {
                            binding.mrzOverlay.setLocking(false)
                        }
                    }
                }
                return@recognizeImageProxy
            }

            val confirmed = consensus.record(key, nowMs)
            if (confirmed != null) {
                if (finished.compareAndSet(false, true)) {
                    runOnUiThread { deliverResult(confirmed) }
                }
            } else {
                runOnUiThread {
                    if (!isDestroyed && !isFinishing && cropBitmap == null) {
                        binding.mrzOverlay.setLocking(true)
                    }
                }
            }
        }
    }

    private fun launchPhotoPicker() {
        pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    private fun processGalleryPhoto(uri: Uri) {
        pausedForPhoto.set(true)
        consensus.reset()
        binding.mrzOverlay.setLocking(false)
        binding.busyScrim.isVisible = true
        ocrExecutor.execute {
            val bitmap = MrzOcrEngine.decodeGalleryBitmap(this, uri)
            if (bitmap == null) {
                runOnUiThread {
                    if (isDestroyed || isFinishing) return@runOnUiThread
                    binding.busyScrim.isVisible = false
                    if (cropBitmap == null) pausedForPhoto.set(false)
                    Snackbar.make(binding.root, R.string.photo_load_failed, Snackbar.LENGTH_LONG).show()
                }
                return@execute
            }

            val autoResult = ocrEngine.recognizeFullPhoto(bitmap)
            runOnUiThread {
                if (isDestroyed || isFinishing) {
                    bitmap.recycle()
                    return@runOnUiThread
                }
                binding.busyScrim.isVisible = false
                if (autoResult != null && finished.compareAndSet(false, true)) {
                    bitmap.recycle()
                    deliverResult(autoResult)
                } else {
                    enterCropMode(bitmap)
                }
            }
        }
    }

    private fun enterCropMode(bitmap: Bitmap) {
        clearCropBitmap()
        cropBitmap = bitmap
        pausedForPhoto.set(true)
        binding.previewView.isVisible = false
        binding.cameraUnavailablePanel.isVisible = false
        binding.torchButton.isVisible = false
        binding.photoCropView.isVisible = true
        binding.photoCropView.setBitmap(bitmap)
        binding.mrzOverlay.isVisible = true
        binding.mrzOverlay.setLocking(false)
        binding.liveActions.isVisible = false
        binding.cropActions.isVisible = true
        showStatus(R.string.scan_mrz_crop_hint)
    }

    private fun exitCropMode() {
        clearCropBitmap()
        consensus.reset()
        binding.photoCropView.setBitmap(null)
        binding.photoCropView.isVisible = false
        binding.cropActions.isVisible = false
        binding.liveActions.isVisible = true
        binding.mrzOverlay.setLocking(false)
        pausedForPhoto.set(false)

        val activeCamera = camera
        if (activeCamera != null) {
            binding.previewView.isVisible = true
            binding.mrzOverlay.isVisible = true
            binding.torchButton.isVisible = activeCamera.cameraInfo.hasFlashUnit()
            showStatus(R.string.scan_mrz_hint)
        } else if (hasCameraPermission()) {
            startCamera()
        } else {
            showCameraUnavailable(needsSettings = !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA))
        }
    }

    private fun rotateCropPhoto() {
        val current = cropBitmap ?: return
        val rotated = MrzOcrEngine.rotateBitmap(current, 90)
        if (rotated !== current) {
            current.recycle()
        }
        cropBitmap = rotated
        binding.photoCropView.setBitmap(rotated)
    }

    private fun recognizeManualCrop() {
        val guideRect = binding.mrzOverlay.getGuideRect()
        val cropped = binding.photoCropView.cropRegion(guideRect) ?: return
        binding.busyScrim.isVisible = true
        ocrExecutor.execute {
            val result = try {
                ocrEngine.recognizeCropBitmap(cropped)
            } finally {
                cropped.recycle()
            }
            runOnUiThread {
                if (isDestroyed || isFinishing) return@runOnUiThread
                binding.busyScrim.isVisible = false
                if (result != null && finished.compareAndSet(false, true)) {
                    deliverResult(result)
                } else {
                    Snackbar.make(binding.root, R.string.mrz_not_found, Snackbar.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun clearCropBitmap() {
        cropBitmap?.recycle()
        cropBitmap = null
    }

    private fun deliverResult(key: MrzAccessKey) {
        val feedback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.VIRTUAL_KEY
        }
        binding.root.performHapticFeedback(feedback)
        val data = Intent().apply {
            putExtra(EXTRA_DOCUMENT_NUMBER, key.documentNumber)
            putExtra(EXTRA_DATE_OF_BIRTH, key.dateOfBirth.toString())
            putExtra(EXTRA_DATE_OF_EXPIRY, key.dateOfExpiry.toString())
        }
        setResult(RESULT_OK, data)
        finish()
    }

    internal class Contract : ActivityResultContract<Unit, MrzAccessKey?>() {
        override fun createIntent(context: Context, input: Unit): Intent =
            Intent(context, MrzScanActivity::class.java)

        override fun parseResult(resultCode: Int, intent: Intent?): MrzAccessKey? {
            if (resultCode != RESULT_OK || intent == null) return null
            val number = intent.getStringExtra(EXTRA_DOCUMENT_NUMBER) ?: return null
            val birth = intent.getStringExtra(EXTRA_DATE_OF_BIRTH)?.let(LocalDate::parse) ?: return null
            val expiry = intent.getStringExtra(EXTRA_DATE_OF_EXPIRY)?.let(LocalDate::parse) ?: return null
            return MrzAccessKey(number, birth, expiry)
        }
    }

    companion object {
        private const val TAG = "MrzScanActivity"
        private const val EXTRA_DOCUMENT_NUMBER = "documentNumber"
        private const val EXTRA_DATE_OF_BIRTH = "dateOfBirth"
        private const val EXTRA_DATE_OF_EXPIRY = "dateOfExpiry"
    }
}
