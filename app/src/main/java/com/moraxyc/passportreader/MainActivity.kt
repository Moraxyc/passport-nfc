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
@file:Suppress("DEPRECATION")

package com.moraxyc.passportreader

import android.app.PendingIntent
import android.content.Intent
import android.content.res.ColorStateList
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.IsoDep
import android.os.Build
import android.os.Bundle
import android.preference.PreferenceManager
import android.provider.Settings
import android.text.InputFilter
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.edit
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.transition.TransitionManager
import com.google.android.material.R as MaterialR
import com.google.android.material.color.MaterialColors
import com.google.android.material.datepicker.CalendarConstraints
import com.google.android.material.datepicker.DateValidatorPointBackward
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputLayout
import com.google.android.material.transition.MaterialFadeThrough
import com.moraxyc.passportreader.chip.parseChipDate
import com.moraxyc.passportreader.databinding.ActivityMainBinding
import com.moraxyc.passportreader.scan.Portrait
import com.moraxyc.passportreader.scan.ScanError
import com.moraxyc.passportreader.scan.ScanState
import com.moraxyc.passportreader.scan.ScanViewModel
import com.moraxyc.passportreader.trust.Authentication
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jmrtd.BACKey
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

internal fun formatMrzName(identifier: String): String =
    identifier.split('<', ' ').filter { it.isNotBlank() }.joinToString(" ")

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private val preferences by lazy { PreferenceManager.getDefaultSharedPreferences(this) }
    private val adapter by lazy { NfcAdapter.getDefaultAdapter(this) }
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
            val birth = key.dateOfBirth.toString()
            val expiry = key.dateOfExpiry.toString()
            binding.inputPassportNumber.setText(key.documentNumber)
            binding.inputDateOfBirth.setText(birth)
            binding.inputExpirationDate.setText(expiry)
            preferences.edit {
                putString(KEY_PASSPORT_NUMBER, key.documentNumber)
                putString(KEY_BIRTH_DATE, birth)
                putString(KEY_EXPIRATION_DATE, expiry)
            }
            setFieldError(binding.inputPassportNumberLayout, null)
            setFieldError(binding.inputDateOfBirthLayout, null)
            setFieldError(binding.inputExpirationDateLayout, null)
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
        if (savedInstanceState == null) {
            preferences.edit {
                intent.getStringExtra("dateOfBirth")?.let { putString(KEY_BIRTH_DATE, it) }
                intent.getStringExtra("dateOfExpiry")?.let { putString(KEY_EXPIRATION_DATE, it) }
                intent.getStringExtra("passportNumber")?.let { putString(KEY_PASSPORT_NUMBER, it) }
            }
        }
        binding.inputPassportNumber.filters += InputFilter.AllCaps()
        binding.inputPassportNumber.setText(preferences.getString(KEY_PASSPORT_NUMBER, null))
        binding.inputPassportNumber.doAfterTextChanged { text ->
            setFieldError(binding.inputPassportNumberLayout, null)
            preferences.edit { putString(KEY_PASSPORT_NUMBER, text.toString()) }
        }
        bindDate(binding.inputDateOfBirthLayout, KEY_BIRTH_DATE, restrictToPast = true)
        bindDate(binding.inputExpirationDateLayout, KEY_EXPIRATION_DATE, restrictToPast = false)
        binding.scanMrzButton.setOnClickListener { scanMrz.launch(Unit) }
        binding.nfcSettings.setOnClickListener { startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) }
    }

    private fun bindDate(field: TextInputLayout, key: String, restrictToPast: Boolean) {
        val input = requireNotNull(field.editText)
        input.showSoftInputOnFocus = false
        input.setText(preferences.getString(key, null))
        fun listen(picker: MaterialDatePicker<Long>) {
            picker.addOnPositiveButtonClickListener { selection ->
                val value = Instant.ofEpochMilli(selection).atZone(ZoneOffset.UTC).toLocalDate().toString()
                preferences.edit { putString(key, value) }
                input.setText(value)
                setFieldError(field, null)
            }
        }
        @Suppress("UNCHECKED_CAST")
        val restored = supportFragmentManager.findFragmentByTag(key) as? MaterialDatePicker<Long>
        restored?.let { listen(it) }
        input.setOnClickListener {
            if (supportFragmentManager.findFragmentByTag(key) != null) return@setOnClickListener
            val today = MaterialDatePicker.todayInUtcMilliseconds()
            val selected = parseDate(input.text.toString())
                ?.atStartOfDay(ZoneOffset.UTC)
                ?.toInstant()
                ?.toEpochMilli()
            val constraints = CalendarConstraints.Builder()
            val builder = MaterialDatePicker.Builder.datePicker().setTitleText(field.hint)
            if (restrictToPast) {
                constraints
                    .setEnd(today)
                    .setValidator(DateValidatorPointBackward.now())
                if (selected != null && selected <= today) {
                    builder.setSelection(selected)
                    constraints.setOpenAt(selected)
                } else {
                    constraints.setOpenAt(today)
                }
            } else {
                if (selected != null) {
                    builder.setSelection(selected)
                }
                constraints.setOpenAt(selected ?: today)
            }
            builder.setCalendarConstraints(constraints.build())
            val picker = builder.build()
            listen(picker)
            picker.show(supportFragmentManager, key)
        }
        field.setEndIconOnClickListener { input.performClick() }
    }

    private fun parseDate(input: String) = parseChipDate(input.replace("-", ""))

    override fun onResume() {
        super.onResume()
        val nfc = adapter
        binding.nfcSettings.isVisible = nfc?.isEnabled == false
        when {
            nfc == null -> {
                binding.scanTitle.setText(R.string.no_nfc)
                binding.scanHint.setText(R.string.no_nfc_hint)
                styleScanCard(
                    backgroundAttr = MaterialR.attr.colorSurfaceContainerHigh,
                    titleAttr = MaterialR.attr.colorOnSurface,
                    secondaryAttr = MaterialR.attr.colorOnSurfaceVariant,
                )
            }
            !nfc.isEnabled -> {
                binding.scanTitle.setText(R.string.nfc_off)
                binding.scanHint.setText(R.string.nfc_hint)
                styleScanCard(
                    backgroundAttr = MaterialR.attr.colorErrorContainer,
                    titleAttr = MaterialR.attr.colorOnErrorContainer,
                    secondaryAttr = MaterialR.attr.colorOnErrorContainer,
                )
            }
            else -> {
                binding.scanTitle.setText(R.string.scan_title)
                binding.scanHint.setText(R.string.info_scan_passport)
                styleScanCard(
                    backgroundAttr = MaterialR.attr.colorPrimaryContainer,
                    titleAttr = MaterialR.attr.colorOnPrimaryContainer,
                    secondaryAttr = MaterialR.attr.colorOnPrimaryContainer,
                )
                val target = Intent(this, javaClass).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                val pending = PendingIntent.getActivity(this, 0, target, PendingIntent.FLAG_MUTABLE)
                nfc.enableForegroundDispatch(this, pending, null, arrayOf(arrayOf(IsoDep::class.java.name)))
            }
        }
    }

    private fun styleScanCard(backgroundAttr: Int, titleAttr: Int, secondaryAttr: Int) {
        val card = binding.scanCard
        card.setCardBackgroundColor(MaterialColors.getColor(card, backgroundAttr))
        val titleColor = MaterialColors.getColor(card, titleAttr)
        val secondaryColor = MaterialColors.getColor(card, secondaryAttr)
        binding.scanIcon.imageTintList = ColorStateList.valueOf(secondaryColor)
        binding.scanTitle.setTextColor(titleColor)
        binding.scanHint.setTextColor(secondaryColor)
    }

    override fun onPause() {
        adapter?.disableForegroundDispatch(this)
        super.onPause()
    }

    public override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action != NfcAdapter.ACTION_TECH_DISCOVERED || scanner.state.value != ScanState.Idle) return
        val tag = intent.getParcelableExtra<Tag>(NfcAdapter.EXTRA_TAG) ?: return
        val isoDep = IsoDep.get(tag) ?: return
        val number = binding.inputPassportNumber.text.toString().trim().uppercase()
        val birth = parseDate(binding.inputDateOfBirth.text.toString())
        val expiry = parseDate(binding.inputExpirationDate.text.toString())
        val required = getString(R.string.field_required)
        setFieldError(binding.inputPassportNumberLayout, if (number.isEmpty()) required else null)
        setFieldError(binding.inputDateOfBirthLayout, if (birth == null) required else null)
        setFieldError(binding.inputExpirationDateLayout, if (expiry == null) required else null)
        if (number.isEmpty() || birth == null || expiry == null) {
            Snackbar.make(binding.root, R.string.error_input, Snackbar.LENGTH_LONG).show()
            return
        }
        WindowInsetsControllerCompat(window, binding.root).hide(WindowInsetsCompat.Type.ime())
        val encodePhoto = callingActivity != null && this.intent.getBooleanExtra("photoAsBase64", false)
        val format = DateTimeFormatter.BASIC_ISO_DATE
        val key = BACKey(number, birth.format(format).drop(2), expiry.format(format).drop(2))
        scanner.scan(isoDep, key, birth, expiry, callingActivity == null, encodePhoto)
    }

    private fun setFieldError(layout: TextInputLayout, message: String?) {
        layout.error = message
        if (message == null) {
            layout.isErrorEnabled = false
        }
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
            returnResult(state)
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

    private fun returnResult(result: ScanState.Complete) {
        val mrz = result.passport.mrz
        val data = Intent().apply {
            putExtra("firstName", formatMrzName(mrz.secondaryIdentifier))
            putExtra("lastName", formatMrzName(mrz.primaryIdentifier))
            putExtra("gender", mrz.gender.toString())
            putExtra("state", mrz.issuingState)
            putExtra("nationality", mrz.nationality)
            putExtra("passiveAuth", result.authentication.status.wireValue)
            putExtra("revocation", result.authentication.crl.status.name)
            putExtra("chipAuth", result.passport.files.chipAuth.wireValue)
            when (val portrait = result.portrait) {
                is Portrait.Preview -> putExtra("photo", portrait.bitmap)
                is Portrait.Encoded -> putExtra("photoBase64", portrait.base64)
                null -> Unit
            }
        }
        setResult(RESULT_OK, data)
        finish()
    }

    companion object {
        private const val KEY_PASSPORT_NUMBER = "passportNumber"
        private const val KEY_EXPIRATION_DATE = "expirationDate"
        private const val KEY_BIRTH_DATE = "birthDate"
    }
}

private val Authentication.wireValue: String get() = when (this) {
    Authentication.PASS -> "Pass"
    Authentication.FAILED -> "Failed"
    Authentication.UNKNOWN -> "Unknown"
    Authentication.UNSUPPORTED -> "Not supported"
}

private val ScanError.message: Int get() = when (this) {
    ScanError.AUTH_FAILED -> R.string.error_auth
    ScanError.TAG_LOST -> R.string.error_tag_lost
    ScanError.READ_FAILED -> R.string.error_read
}
