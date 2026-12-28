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
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.edit
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.ViewModelProvider
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputLayout
import com.tananaev.passportreader.databinding.ActivityMainBinding
import org.jmrtd.BACKey
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal fun formatMrzName(identifier: String): String =
    identifier.split('<', ' ').filter { it.isNotBlank() }.joinToString(" ")

abstract class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private val preferences by lazy { PreferenceManager.getDefaultSharedPreferences(this) }
    private val adapter by lazy { NfcAdapter.getDefaultAdapter(this) }
    private val scanner by lazy { ViewModelProvider(this)[ScanViewModel::class.java] }
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
        isLenient = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        showScreen(binding.root, binding.toolbar)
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
                val value = dateFormat.format(Date(selection))
                preferences.edit { putString(key, value) }
                input.setText(value)
            }
        }
        @Suppress("UNCHECKED_CAST")
        val restored = supportFragmentManager.findFragmentByTag(key) as? MaterialDatePicker<Long>
        restored?.let { listen(it) }
        input.setOnClickListener {
            val builder = MaterialDatePicker.Builder.datePicker().setTitleText(field.hint)
            parseDate(input.text.toString())?.let { builder.setSelection(it.time) }
            val picker = builder.build()
            listen(picker)
            picker.show(supportFragmentManager, key)
        }
        field.setEndIconOnClickListener { input.performClick() }
    }

    private fun parseDate(input: String): Date? {
        val date = dateFormat.parse(input, ParsePosition(0)) ?: return null
        return date.takeIf { dateFormat.format(it) == input }
    }

    private fun mrzDate(input: String): String? = parseDate(input)?.let {
        input.substring(2).replace("-", "")
    }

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
        if (intent.action != NfcAdapter.ACTION_TECH_DISCOVERED || binding.loadingLayout.isVisible) return
        val tag = intent.getParcelableExtra<Tag>(NfcAdapter.EXTRA_TAG) ?: return
        val isoDep = IsoDep.get(tag) ?: return
        val number = binding.inputPassportNumber.text.toString().trim().uppercase(Locale.ROOT)
        val birth = mrzDate(binding.inputDateOfBirth.text.toString())
        val expiry = mrzDate(binding.inputExpirationDate.text.toString())
        if (number.isEmpty() || birth == null || expiry == null) {
            Snackbar.make(binding.root, R.string.error_input, Snackbar.LENGTH_LONG).show()
            return
        }
        WindowInsetsControllerCompat(window, binding.root).hide(WindowInsetsCompat.Type.ime())
        val encodePhoto = callingActivity != null && this.intent.getBooleanExtra("photoAsBase64", false)
        scanner.scan(isoDep, BACKey(number, birth, expiry), encodePhoto)
    }

    private fun render(state: ScanState) {
        val busy = state == ScanState.Reading || state == ScanState.Verifying
        binding.mainLayout.isVisible = !busy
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
                scanner.reset()
                showResult(state)
            }
        }
    }

    private fun showResult(result: ScanState.Complete) {
        val data = Intent().apply {
            putExtra(ResultActivity.KEY_FIRST_NAME, formatMrzName(result.mrz.secondaryIdentifier))
            putExtra(ResultActivity.KEY_LAST_NAME, formatMrzName(result.mrz.primaryIdentifier))
            putExtra(ResultActivity.KEY_GENDER, result.mrz.gender.toString())
            putExtra(ResultActivity.KEY_STATE, result.mrz.issuingState)
            putExtra(ResultActivity.KEY_NATIONALITY, result.mrz.nationality)
            putExtra(ResultActivity.KEY_PASSIVE_AUTH, result.passiveAuth.wireValue)
            putExtra(ResultActivity.KEY_REVOCATION, result.revocation.name)
            putExtra(ResultActivity.KEY_CHIP_AUTH, result.chipAuth.wireValue)
            result.photo?.let { putExtra(ResultActivity.KEY_PHOTO, it) }
            result.photoBase64?.let { putExtra(ResultActivity.KEY_PHOTO_BASE64, it) }
        }
        if (callingActivity != null) {
            setResult(RESULT_OK, data)
            finish()
        } else {
            startActivity(data.setClass(this, ResultActivity::class.java))
        }
    }

    companion object {
        private const val KEY_PASSPORT_NUMBER = "passportNumber"
        private const val KEY_EXPIRATION_DATE = "expirationDate"
        private const val KEY_BIRTH_DATE = "birthDate"
    }
}
