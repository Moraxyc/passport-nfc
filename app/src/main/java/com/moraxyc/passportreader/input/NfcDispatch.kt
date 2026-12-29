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

import android.app.PendingIntent
import android.content.Intent
import android.content.res.ColorStateList
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.IsoDep
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import com.google.android.material.R as MaterialR
import com.google.android.material.color.MaterialColors
import com.moraxyc.passportreader.R
import com.moraxyc.passportreader.databinding.ActivityMainBinding

internal class NfcDispatch(private val activity: AppCompatActivity, private val binding: ActivityMainBinding) {
    private val adapter = NfcAdapter.getDefaultAdapter(activity)

    fun resume() {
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
                val target = Intent(activity, activity.javaClass).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                val pending = PendingIntent.getActivity(activity, 0, target, PendingIntent.FLAG_MUTABLE)
                nfc.enableForegroundDispatch(activity, pending, null, arrayOf(arrayOf(IsoDep::class.java.name)))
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

    fun pause() {
        adapter?.disableForegroundDispatch(activity)
    }

    fun tag(intent: Intent): IsoDep? {
        if (intent.action != NfcAdapter.ACTION_TECH_DISCOVERED) return null
        val tag = intent.getParcelableExtra<Tag>(NfcAdapter.EXTRA_TAG) ?: return null
        return IsoDep.get(tag)
    }
}
