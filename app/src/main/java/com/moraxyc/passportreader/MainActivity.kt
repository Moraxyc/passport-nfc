/*
 * Copyright 2016 - 2022 Anton Tananaev (anton.tananaev@gmail.com)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.moraxyc.passportreader

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.transition.TransitionManager
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.transition.MaterialFadeThrough
import com.moraxyc.passportreader.databinding.ActivityMainBinding
import com.moraxyc.passportreader.input.NfcDispatch
import com.moraxyc.passportreader.input.PassportForm
import com.moraxyc.passportreader.result.ResultScreen
import com.moraxyc.passportreader.result.toResultIntent
import com.moraxyc.passportreader.scan.ScanError
import com.moraxyc.passportreader.scan.ScanMode
import com.moraxyc.passportreader.scan.ScanState
import com.moraxyc.passportreader.scan.ScanViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private lateinit var form: PassportForm
    private lateinit var nfc: NfcDispatch
    private val scanner by lazy { ViewModelProvider(this)[ScanViewModel::class.java] }
    private val backToForm = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = scanner.reset()
    }
    private var restoredTab = 0
    private var resultScreen: ResultScreen? = null
    private var previousState: ScanState? = null
    private var visiblePane: View? = null
    private val scanMrz = registerForActivityResult(MrzScanActivity.Contract()) { key ->
        if (key != null) {
            form.fill(key)
            Snackbar.make(binding.root, R.string.mrz_filled, Snackbar.LENGTH_SHORT).show()
        }
    }
    private val exportSod = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        val scan = scanner.state.value as? ScanState.Complete
        if (uri != null && scan != null) {
            lifecycleScope.launch {
                val message = withContext(Dispatchers.IO) {
                    try {
                        val stream = checkNotNull(contentResolver.openOutputStream(uri, "wt"))
                        stream.use { it.write(scan.passport.files.sodBytes) }
                        R.string.export_done
                    } catch (_: Exception) {
                        R.string.export_failed
                    }
                }
                Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        showScreen(binding.root, binding.appBar, binding.toolbar, binding.mainLayout, binding.loadingLayout)
        restoredTab = savedInstanceState?.getInt("resultTab") ?: 0
        onBackPressedDispatcher.addCallback(this, backToForm)
        scanner.state.observe(this, ::render)
        form = PassportForm(binding, supportFragmentManager, intent.takeIf { savedInstanceState == null })
        nfc = NfcDispatch(this, binding)
        binding.scanMrzButton.setOnClickListener { scanMrz.launch(Unit) }
        binding.nfcSettings.setOnClickListener { startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) }
    }

    override fun onResume() {
        super.onResume()
        nfc.resume()
    }

    override fun onPause() {
        nfc.pause()
        super.onPause()
    }

    public override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (scanner.state.value != ScanState.Idle) return
        val isoDep = nfc.tag(intent) ?: return
        val key = form.validatedKey() ?: return
        WindowInsetsControllerCompat(window, binding.root).hide(WindowInsetsCompat.Type.ime())
        val mode = when {
            callingActivity == null -> ScanMode.LOCAL
            this.intent.getBooleanExtra("photoAsBase64", false) -> ScanMode.CALLER_BASE64
            else -> ScanMode.CALLER_BITMAP
        }
        scanner.scan(isoDep, key, mode)
    }

    private fun render(state: ScanState) {
        val previous = previousState
        previousState = state
        if (previous == ScanState.Reading && state == ScanState.Verifying) {
            val feedback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.CONFIRM
            } else {
                HapticFeedbackConstants.VIRTUAL_KEY
            }
            binding.root.performHapticFeedback(feedback)
        }
        if (state is ScanState.Complete && callingActivity != null) {
            setResult(RESULT_OK, state.toResultIntent())
            finish()
            return
        }
        val busy = state == ScanState.Reading || state == ScanState.Verifying
        val showingResult = state is ScanState.Complete
        val nextPane = when {
            showingResult -> binding.resultHost
            busy -> binding.loadingLayout
            else -> binding.mainLayout
        }
        if (visiblePane != null && visiblePane !== nextPane) {
            TransitionManager.beginDelayedTransition(binding.contentHost, MaterialFadeThrough())
        }
        visiblePane = nextPane
        backToForm.isEnabled = busy || showingResult
        supportActionBar?.apply {
            setDisplayHomeAsUpEnabled(busy || showingResult)
            setTitle(if (showingResult) R.string.result_title else R.string.app_name)
        }
        if (!showingResult) {
            binding.resultHost.removeAllViews()
            resultScreen = null
        }
        binding.resultHost.isVisible = showingResult
        binding.mainLayout.isVisible = !busy && !showingResult
        binding.loadingLayout.isVisible = busy
        when (state) {
            ScanState.Idle -> Unit
            ScanState.Reading -> binding.progressText.setText(R.string.info_loading)
            ScanState.Verifying -> binding.progressText.setText(R.string.info_verifying)
            is ScanState.Failed -> {
                scanner.reset()
                Snackbar.make(binding.root, state.error.message, Snackbar.LENGTH_LONG).show()
            }
            is ScanState.Complete -> {
                resultScreen = ResultScreen(this, binding.resultHost, state, restoredTab, scanner::reset) {
                    exportSod.launch("EF_SOD.bin")
                }
                restoredTab = 0
            }
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        scanner.reset()
        return true
    }

    override fun onSaveInstanceState(outState: Bundle) {
        resultScreen?.let { outState.putInt("resultTab", it.selectedTab) }
        super.onSaveInstanceState(outState)
    }
}

private val ScanError.message: Int get() = when (this) {
    ScanError.AUTH_FAILED -> R.string.error_auth
    ScanError.TAG_LOST -> R.string.error_tag_lost
    ScanError.READ_FAILED -> R.string.error_read
}
