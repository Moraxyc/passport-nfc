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
package com.tananaev.passportreader

import android.graphics.Bitmap
import android.os.Bundle
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.IntentCompat
import androidx.core.view.isVisible
import com.google.android.material.color.MaterialColors
import com.tananaev.passportreader.databinding.ActivityResultBinding
import com.tananaev.passportreader.databinding.ResultRowBinding

class ResultActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivityResultBinding.inflate(layoutInflater)
        showScreen(binding.root, binding.toolbar)
        supportActionBar?.apply {
            setTitle(R.string.result_title)
            setDisplayHomeAsUpEnabled(true)
        }
        binding.scanAgain.setOnClickListener { finish() }
        binding.outputFirstName.show(R.string.result_first_name, intent.getStringExtra(KEY_FIRST_NAME))
        binding.outputLastName.show(R.string.result_last_name, intent.getStringExtra(KEY_LAST_NAME))
        val gender = when (intent.getStringExtra(KEY_GENDER)?.uppercase()) {
            "MALE" -> R.string.male
            "FEMALE" -> R.string.female
            else -> R.string.unknown
        }
        binding.outputGender.show(R.string.result_gender, getString(gender))
        binding.outputState.show(R.string.result_state, intent.getStringExtra(KEY_STATE))
        binding.outputNationality.show(R.string.result_nationality, intent.getStringExtra(KEY_NATIONALITY))
        val photo = IntentCompat.getParcelableExtra(intent, KEY_PHOTO, Bitmap::class.java)
        binding.viewPhoto.isVisible = photo != null
        binding.viewPhoto.setImageBitmap(photo)

        binding.outputPassiveAuth.showAuthentication(R.string.result_passive_auth, KEY_PASSIVE_AUTH)
        binding.outputChipAuth.showAuthentication(R.string.result_chip_auth, KEY_CHIP_AUTH)
        val revocation = Revocation.entries.firstOrNull { it.name == intent.getStringExtra(KEY_REVOCATION) }
        val status = when (revocation) {
            Revocation.REVOKED -> R.string.revoked
            Revocation.NOT_REVOKED -> R.string.not_revoked
            Revocation.UNKNOWN -> R.string.unknown
            else -> R.string.not_checked
        }
        binding.outputRevocation.show(R.string.result_revocation, getString(status), revocation == Revocation.REVOKED)
        val note = when (revocation) {
            Revocation.REVOKED -> R.string.revoked_note
            Revocation.UNKNOWN -> R.string.unknown_note
            Revocation.NOT_REVOKED -> null
            else -> R.string.failed_note
        }
        if (note != null) {
            binding.verificationNote.isVisible = true
            binding.verificationNote.setText(note)
        }
    }

    private fun ResultRowBinding.showAuthentication(@StringRes title: Int, extra: String) {
        val result = Authentication.entries.firstOrNull { it.wireValue == intent.getStringExtra(extra) }
            ?: Authentication.UNKNOWN
        show(title, getString(result.label), result == Authentication.FAILED)
    }

    private fun ResultRowBinding.show(@StringRes title: Int, text: String?, error: Boolean = false) {
        label.setText(title)
        value.text = text
        if (error) value.setTextColor(MaterialColors.getColor(value, androidx.appcompat.R.attr.colorError))
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    companion object {
        const val KEY_FIRST_NAME = "firstName"
        const val KEY_LAST_NAME = "lastName"
        const val KEY_GENDER = "gender"
        const val KEY_STATE = "state"
        const val KEY_NATIONALITY = "nationality"
        const val KEY_PHOTO = "photo"
        const val KEY_PHOTO_BASE64 = "photoBase64"
        const val KEY_PASSIVE_AUTH = "passiveAuth"
        const val KEY_REVOCATION = "revocation"
        const val KEY_CHIP_AUTH = "chipAuth"
    }
}
