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

package com.moraxyc.passportreader.input

import android.content.Intent
import android.preference.PreferenceManager
import android.text.InputFilter
import androidx.core.content.edit
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.FragmentManager
import com.google.android.material.datepicker.CalendarConstraints
import com.google.android.material.datepicker.DateValidatorPointBackward
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputLayout
import com.moraxyc.passportreader.R
import com.moraxyc.passportreader.chip.parseChipDate
import com.moraxyc.passportreader.databinding.ActivityMainBinding
import com.moraxyc.passportreader.mrz.MrzAccessKey
import java.time.Instant
import java.time.ZoneOffset

internal class PassportForm(
    private val binding: ActivityMainBinding,
    private val fragments: FragmentManager,
    initialIntent: Intent?,
) {
    private val preferences = PreferenceManager.getDefaultSharedPreferences(binding.root.context)

    init {
        if (initialIntent != null) {
            preferences.edit {
                initialIntent.getStringExtra("dateOfBirth")?.let { putString(KEY_BIRTH_DATE, it) }
                initialIntent.getStringExtra("dateOfExpiry")?.let { putString(KEY_EXPIRATION_DATE, it) }
                initialIntent.getStringExtra("passportNumber")?.let { putString(KEY_PASSPORT_NUMBER, it) }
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
    }

    fun fill(key: MrzAccessKey) {
        val birth = key.dateOfBirth.toString()
        val expiry = key.dateOfExpiry.toString()
        binding.inputPassportNumber.setText(key.documentNumber)
        binding.inputDateOfBirth.setText(birth)
        binding.inputExpirationDate.setText(expiry)
        preferences.edit {
            putString(KEY_BIRTH_DATE, birth)
            putString(KEY_EXPIRATION_DATE, expiry)
        }
        setFieldError(binding.inputPassportNumberLayout, null)
        setFieldError(binding.inputDateOfBirthLayout, null)
        setFieldError(binding.inputExpirationDateLayout, null)
    }

    fun validatedKey(): MrzAccessKey? {
        val number = binding.inputPassportNumber.text.toString().trim().uppercase()
        val birth = parseDate(binding.inputDateOfBirth.text.toString())
        val expiry = parseDate(binding.inputExpirationDate.text.toString())
        val required = binding.root.context.getString(R.string.field_required)
        setFieldError(binding.inputPassportNumberLayout, if (number.isEmpty()) required else null)
        setFieldError(binding.inputDateOfBirthLayout, if (birth == null) required else null)
        setFieldError(binding.inputExpirationDateLayout, if (expiry == null) required else null)
        if (number.isEmpty() || birth == null || expiry == null) {
            Snackbar.make(binding.root, R.string.error_input, Snackbar.LENGTH_LONG).show()
            return null
        }
        return MrzAccessKey(number, birth, expiry)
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
        val restored = fragments.findFragmentByTag(key) as? MaterialDatePicker<Long>
        restored?.let { listen(it) }
        input.setOnClickListener {
            if (fragments.findFragmentByTag(key) != null) return@setOnClickListener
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
            picker.show(fragments, key)
        }
        field.setEndIconOnClickListener { input.performClick() }
    }

    private fun parseDate(input: String) = parseChipDate(input.replace("-", ""))

    private fun setFieldError(layout: TextInputLayout, message: String?) {
        layout.error = message
        if (message == null) {
            layout.isErrorEnabled = false
        }
    }

    companion object {
        private const val KEY_PASSPORT_NUMBER = "passportNumber"
        private const val KEY_EXPIRATION_DATE = "expirationDate"
        private const val KEY_BIRTH_DATE = "birthDate"
    }
}
