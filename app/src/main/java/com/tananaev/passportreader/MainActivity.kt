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

package com.tananaev.passportreader

import android.app.PendingIntent
import android.content.Intent
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.IsoDep
import android.os.Bundle
import android.preference.PreferenceManager
import android.provider.Settings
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
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputLayout
import com.tananaev.passportreader.databinding.ActivityMainBinding
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jmrtd.BACKey

internal fun formatMrzName(identifier: String): String =
    identifier.split('<', ' ').filter { it.isNotBlank() }.joinToString(" ")

abstract class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private val preferences by lazy { PreferenceManager.getDefaultSharedPreferences(this) }
    private val adapter by lazy { NfcAdapter.getDefaultAdapter(this) }
    private val scanner by lazy { ViewModelProvider(this)[ScanViewModel::class.java] }
    private val backToForm = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = scanner.reset()
    }
    private var restoredTab = 0
    private var resultScreen: ResultScreen? = null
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
        showScreen(binding.root, binding.toolbar)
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
        binding.inputPassportNumber.setText(preferences.getString(KEY_PASSPORT_NUMBER, null))
        binding.inputPassportNumber.doAfterTextChanged { text ->
            preferences.edit { putString(KEY_PASSPORT_NUMBER, text.toString()) }
        }
        bindDate(binding.inputDateOfBirthLayout, KEY_BIRTH_DATE)
        bindDate(binding.inputExpirationDateLayout, KEY_EXPIRATION_DATE)
        binding.nfcSettings.setOnClickListener { startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) }
    }

    private fun bindDate(field: TextInputLayout, key: String) {
        val input = requireNotNull(field.editText)
        input.showSoftInputOnFocus = false
        input.setText(preferences.getString(key, null))
        fun listen(picker: MaterialDatePicker<Long>) {
            picker.addOnPositiveButtonClickListener { selection ->
                val value = Instant.ofEpochMilli(selection).atZone(ZoneOffset.UTC).toLocalDate().toString()
                preferences.edit { putString(key, value) }
                input.setText(value)
            }
        }
        @Suppress("UNCHECKED_CAST")
        val restored = supportFragmentManager.findFragmentByTag(key) as? MaterialDatePicker<Long>
        restored?.let { listen(it) }
        input.setOnClickListener {
            val builder = MaterialDatePicker.Builder.datePicker().setTitleText(field.hint)
            parseDate(input.text.toString())?.let {
                builder.setSelection(it.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
            }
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
            }
            !nfc.isEnabled -> {
                binding.scanTitle.setText(R.string.nfc_off)
                binding.scanHint.setText(R.string.nfc_hint)
            }
            else -> {
                binding.scanTitle.setText(R.string.scan_title)
                binding.scanHint.setText(R.string.info_scan_passport)
                val target = Intent(this, javaClass).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                val pending = PendingIntent.getActivity(this, 0, target, PendingIntent.FLAG_MUTABLE)
                nfc.enableForegroundDispatch(this, pending, null, arrayOf(arrayOf(IsoDep::class.java.name)))
            }
        }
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

    private fun render(state: ScanState) {
        val busy = state == ScanState.Reading || state == ScanState.Verifying
        val showingResult = state is ScanState.Complete && callingActivity == null
        backToForm.isEnabled = showingResult
        supportActionBar?.apply {
            setDisplayHomeAsUpEnabled(showingResult)
            setTitle(if (showingResult) R.string.result_title else R.string.app_name)
        }
        if (!showingResult) {
            binding.resultHost.removeAllViews()
            resultScreen = null
        }
        binding.resultHost.isVisible = showingResult
        binding.bottomContainer.isVisible = !showingResult && !busy
        binding.mainLayout.isVisible = !busy && !showingResult
        binding.loadingLayout.isVisible = busy
        when (state) {
            ScanState.Idle -> Unit
            ScanState.Reading -> binding.progressText.setText(R.string.info_loading)
            ScanState.Verifying -> binding.progressText.setText(R.string.info_verifying)
            ScanState.Failed -> {
                scanner.reset()
                Snackbar.make(binding.root, R.string.error_read, Snackbar.LENGTH_LONG).show()
            }
            is ScanState.Complete -> {
                if (callingActivity != null) {
                    returnResult(state)
                } else {
                    resultScreen = ResultScreen(this, binding.resultHost, state, restoredTab, scanner::reset) {
                        exportSod.launch("EF_SOD.bin")
                    }
                    restoredTab = 0
                }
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
            putExtra("passiveAuth", result.passiveAuth.wireValue)
            putExtra("revocation", result.crl.status.name)
            putExtra("chipAuth", result.passport.files.chipAuth.wireValue)
            result.photo?.let { putExtra("photo", it) }
            result.photoBase64?.let { putExtra("photoBase64", it) }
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
