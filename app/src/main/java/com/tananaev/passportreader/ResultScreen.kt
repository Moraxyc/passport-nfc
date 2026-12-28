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
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import com.google.android.material.color.MaterialColors
import com.google.android.material.tabs.TabLayout
import com.tananaev.passportreader.databinding.AuthStatusBinding
import com.tananaev.passportreader.databinding.ScanResultBinding
import java.time.LocalDate
import java.time.Period
import java.time.temporal.ChronoUnit

internal class ResultScreen(
    private val activity: AppCompatActivity,
    host: ViewGroup,
    private val result: ScanState.Complete,
    initialTab: Int,
    reset: () -> Unit,
    export: () -> Unit,
) {
    private val binding = ScanResultBinding.inflate(activity.layoutInflater, host, true)
    private val passport = result.passport
    val selectedTab get() = binding.tabs.selectedTabPosition

    init {
        binding.scanAgain.setOnClickListener { reset() }
        binding.exportSod.setOnClickListener { export() }
        bindSummary()
        bindIdentity()
        val sections = listOf(binding.overview, binding.verification, binding.chip)
        var trustShown = false
        var filesShown = false
        val tabs = binding.tabs
        for (title in listOf(R.string.overview, R.string.verification, R.string.chip)) {
            tabs.addTab(tabs.newTab().setText(title), false)
        }
        tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                sections.forEachIndexed { index, view -> view.isVisible = index == tab.position }
                binding.authSummary.isVisible = tab.position != 2
                binding.authSummary.isClickable = tab.position == 0
                binding.authSummary.isFocusable = tab.position == 0
                binding.verificationNote.isVisible = tab.position != 2 && binding.verificationNote.text.isNotEmpty()
                if (tab.position == 1 && !trustShown) {
                    binding.verification.showTrust(result)
                    trustShown = true
                }
                if (tab.position == 2 && !filesShown) {
                    binding.chip.showFiles(activity, passport)
                    filesShown = true
                }
                binding.scroll.scrollTo(0, 0)
            }
            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = binding.scroll.smoothScrollTo(0, 0)
        })
        binding.authSummary.setOnClickListener { tabs.getTabAt(1)?.select() }
        tabs.getTabAt(initialTab)?.select()
    }

    private fun bindSummary() {
        val chip = passport.files.chipAuth
        val passive = result.passiveAuth
        binding.outputPassiveAuth.show(R.string.result_passive_auth, passive.label)
        binding.outputChipAuth.show(R.string.result_chip_auth, chip.label)
        val status = when (result.crl.status) {
            Revocation.REVOKED -> R.string.revoked
            Revocation.NOT_REVOKED -> R.string.not_revoked
            Revocation.UNKNOWN -> R.string.unknown
            Revocation.NOT_CHECKED -> R.string.not_checked
        }
        binding.outputRevocation.show(R.string.result_revocation, status)
        when (result.crl.status) {
            Revocation.UNKNOWN -> binding.verificationNote.setText(R.string.unknown_note)
            Revocation.NOT_CHECKED -> binding.verificationNote.setText(R.string.failed_note)
            else -> Unit
        }
    }

    private fun AuthStatusBinding.show(title: Int, status: Int) {
        label.setText(title)
        value.setText(status)
        val color = when (status) {
            R.string.failed, R.string.revoked -> androidx.appcompat.R.attr.colorError
            R.string.pass, R.string.not_revoked -> androidx.appcompat.R.attr.colorPrimary
            else -> com.google.android.material.R.attr.colorOnSurfaceVariant
        }
        value.setTextColor(MaterialColors.getColor(value, color))
    }

    private fun bindIdentity() {
        val mrz = passport.mrz
        binding.names.field(R.string.result_last_name, formatMrzName(mrz.primaryIdentifier))
        binding.names.field(R.string.result_first_name, formatMrzName(mrz.secondaryIdentifier))
        binding.viewPhoto.isVisible = result.photo != null
        binding.viewPhoto.setImageBitmap(result.photo)
        binding.viewPhoto.setOnClickListener {
            passport.images.firstOrNull { it.group == 2 || it.group == 5 }?.showPreview(activity)
        }
        val today = LocalDate.now()
        with(binding.identity) {
            row(R.string.input_passport_number, mrz.documentNumber)
            row(R.string.result_gender, context.getString(when (mrz.gender.toString().uppercase()) {
                "MALE" -> R.string.male
                "FEMALE" -> R.string.female
                else -> R.string.unknown
            }))
            val birth = passport.birthDate
            val age = birth?.let { Period.between(it, today).years }
            val dob = if (age != null && age >= 0 && !birth.isAfter(today)) {
                context.getString(R.string.with_detail, birth, context.getString(R.string.name_age, age))
            } else mrz.dateOfBirth
            row(R.string.input_date_of_birth, dob)
            row(R.string.result_nationality, mrz.nationality)
            row(R.string.result_state, mrz.issuingState)
            val issue = passport.issueDate
            val expiry = passport.expiryDate
            row(R.string.issue_date, issue?.toString())
            val days = expiry?.let { ChronoUnit.DAYS.between(today, it) }
            val end = when {
                days == null -> mrz.dateOfExpiry
                days < 0 -> context.getString(R.string.with_detail, expiry, context.getString(R.string.expired))
                days == 0L -> context.getString(R.string.with_detail, expiry, context.getString(R.string.expires_today))
                else -> context.getString(R.string.with_detail, expiry, resources.getQuantityString(R.plurals.remaining, days.toInt(), days))
            }
            row(R.string.input_expiration_date, end, days != null && days < 0)
            if (issue != null && expiry != null && issue < expiry) {
                binding.validity.apply {
                    isVisible = true
                    max = ChronoUnit.DAYS.between(issue, expiry).toInt()
                    progress = ChronoUnit.DAYS.between(issue, today).toInt().coerceIn(0, max)
                    contentDescription = context.getString(R.string.validity)
                }
            }
        }
        binding.additional.showAdditional(passport)
    }
}
