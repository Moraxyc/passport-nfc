package com.moraxyc.passportreader

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import com.google.android.material.snackbar.Snackbar
import com.moraxyc.passportreader.databinding.ActivityMrzScanBinding
import com.moraxyc.passportreader.mrz.MrzAccessKey
import com.moraxyc.passportreader.mrz.MrzCamera
import com.moraxyc.passportreader.mrz.MrzScanner
import com.moraxyc.passportreader.mrz.MrzSession
import com.moraxyc.passportreader.mrz.OcrModelState
import java.time.LocalDate

class MrzScanActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMrzScanBinding
    private lateinit var camera: MrzCamera
    private lateinit var scanner: MrzScanner
    private val session = MrzSession(
        onLocking = { binding.mrzOverlay.setLocking(it) },
        onResult = ::deliverResult,
    )
    private var permissionRequested = false
    @StringRes private var statusHint = R.string.scan_mrz_hint

    private val requestCameraPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            camera.start()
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
            if (binding.photoCropView.hasPhoto) {
                exitCropMode()
            } else {
                session.close()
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

        scanner = MrzScanner(applicationContext, session)
        camera = MrzCamera(
            this, binding, scanner.executor, scanner,
            onRotation = session::resetOrientation,
            onReady = ::showLiveCamera,
            onUnavailable = { showCameraUnavailable(needsSettings = false, noCameraHardware = true) },
        )

        binding.closeButton.setOnClickListener { backHandler.handleOnBackPressed() }
        binding.pickPhotoButton.setOnClickListener { launchPhotoPicker() }
        binding.repickPhotoButton.setOnClickListener { launchPhotoPicker() }
        binding.rotatePhotoButton.setOnClickListener { binding.photoCropView.rotate() }
        binding.recognizeCropButton.setOnClickListener { recognizeManualCrop() }
        binding.cameraPermissionButton.setOnClickListener { onCameraPermissionAction() }
        binding.pickPhotoButton.isEnabled = false
        scanner.start(::applyOcrModelState)

        if (hasCameraPermission()) {
            camera.start()
        } else {
            permissionRequested = true
            requestCameraPermission.launch(Manifest.permission.CAMERA)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        camera.updateRotation()
        applyOrientationSpacing(newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE)
        ViewCompat.requestApplyInsets(binding.scanRoot)
    }

    override fun onResume() {
        super.onResume()
        if (!binding.photoCropView.hasPhoto && hasCameraPermission()) {
            camera.start()
        }
    }

    override fun onDestroy() {
        camera.close()
        scanner.close()
        binding.photoCropView.setBitmap(null)
        super.onDestroy()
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
        if (binding.photoCropView.hasPhoto) return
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
        binding.pickPhotoButton.isEnabled = state == OcrModelState.Ready
        renderStatus()
    }

    private fun showStatus(@StringRes hint: Int) {
        statusHint = hint
        renderStatus()
    }

    private fun renderStatus() {
        when (val state = scanner.model) {
            is OcrModelState.Downloading -> binding.scanStatusText.text = state.percent
                ?.let { getString(R.string.ocr_model_downloading_progress, it) }
                ?: getString(R.string.ocr_model_downloading)
            OcrModelState.Unavailable -> binding.scanStatusText.setText(R.string.ocr_model_unavailable)
            OcrModelState.Ready, null -> binding.scanStatusText.setText(statusHint)
        }
    }

    private fun showLiveCamera() {
        if (binding.photoCropView.hasPhoto) return
        binding.cameraUnavailablePanel.isVisible = false
        binding.previewView.isVisible = true
        binding.mrzOverlay.isVisible = true
        binding.torchButton.isVisible = camera.hasFlash
        showStatus(R.string.scan_mrz_hint)
    }

    private fun launchPhotoPicker() {
        pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    private fun processGalleryPhoto(uri: Uri) {
        binding.busyScrim.isVisible = true
        scanner.readPhoto(uri) { bitmap ->
            binding.busyScrim.isVisible = false
            if (bitmap == null) {
                if (!binding.photoCropView.hasPhoto) session.resumeLive()
                Snackbar.make(binding.root, R.string.photo_load_failed, Snackbar.LENGTH_LONG).show()
            } else {
                enterCropMode(bitmap)
            }
        }
    }

    private fun enterCropMode(bitmap: Bitmap) {
        binding.previewView.isVisible = false
        binding.cameraUnavailablePanel.isVisible = false
        binding.torchButton.isVisible = false
        binding.photoCropView.isVisible = true
        binding.photoCropView.setBitmap(bitmap)
        binding.mrzOverlay.isVisible = true
        binding.liveActions.isVisible = false
        binding.cropActions.isVisible = true
        showStatus(R.string.scan_mrz_crop_hint)
    }

    private fun exitCropMode() {
        session.resumeLive()
        binding.busyScrim.isVisible = false
        binding.photoCropView.setBitmap(null)
        binding.photoCropView.isVisible = false
        binding.cropActions.isVisible = false
        binding.liveActions.isVisible = true
        when {
            camera.isBound -> showLiveCamera()
            hasCameraPermission() -> camera.start()
            else -> showCameraUnavailable(needsSettings = !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA))
        }
    }

    private fun recognizeManualCrop() {
        val guideRect = binding.mrzOverlay.getGuideRect()
        val cropped = binding.photoCropView.cropRegion(guideRect) ?: return
        binding.busyScrim.isVisible = true
        scanner.readCrop(cropped) {
            binding.busyScrim.isVisible = false
            Snackbar.make(binding.root, R.string.mrz_not_found, Snackbar.LENGTH_LONG).show()
        }
    }

    private fun deliverResult(key: MrzAccessKey) {
        if (isDestroyed || isFinishing) return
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
        private const val EXTRA_DOCUMENT_NUMBER = "documentNumber"
        private const val EXTRA_DATE_OF_BIRTH = "dateOfBirth"
        private const val EXTRA_DATE_OF_EXPIRY = "dateOfExpiry"
    }
}
