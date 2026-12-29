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
package com.moraxyc.passportreader.result

import android.content.res.ColorStateList
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.core.widget.NestedScrollView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayoutMediator
import com.moraxyc.passportreader.R
import com.moraxyc.passportreader.databinding.AuthStatusBinding
import com.moraxyc.passportreader.databinding.ScanResultBinding
import com.moraxyc.passportreader.scan.Portrait
import com.moraxyc.passportreader.scan.ScanState
import com.moraxyc.passportreader.trust.Authentication
import com.moraxyc.passportreader.trust.Revocation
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
    val selectedTab: Int get() = binding.pager.currentItem

    init {
        val pages = listOf(binding.overviewScroll, binding.verificationScroll, binding.chipScroll)
        binding.pageHolder.removeAllViews()
        binding.root.removeView(binding.pageHolder)
        pages.forEach(::applyBottomSystemBarInset)

        binding.scanAgain.setOnClickListener { reset() }
        binding.exportSod.setOnClickListener { export() }
        binding.overviewAuthSummary.setOnClickListener { binding.pager.currentItem = 1 }

        bindSummary()
        bindIdentity()

        var trustShown = false
        var filesShown = false
        val titles = listOf(R.string.overview, R.string.verification, R.string.chip)
        binding.pager.adapter = PageAdapter(pages) { position ->
            if (position == 1 && !trustShown) {
                binding.verification.showTrust(result)
                trustShown = true
            } else if (position == 2 && !filesShown) {
                binding.chip.showFiles(activity, passport)
                filesShown = true
            }
        }
        TabLayoutMediator(binding.tabs, binding.pager) { tab, position ->
            tab.setText(titles[position])
        }.attach()
        binding.tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) = Unit
            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) {
                pages.getOrNull(tab.position)?.smoothScrollTo(0, 0)
            }
        })
        binding.pager.setCurrentItem(initialTab.coerceIn(0, pages.lastIndex), false)
    }

    private fun applyBottomSystemBarInset(scroll: NestedScrollView) {
        val baseBottom = scroll.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(scroll) { view, insets ->
            val bottom = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom
            view.updatePadding(bottom = baseBottom + bottom)
            insets
        }
        scroll.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                ViewCompat.requestApplyInsets(v)
            }
            override fun onViewDetachedFromWindow(v: View) = Unit
        })
    }

    private fun bindSummary() {
        val chip = passport.files.chipAuth
        val passive = result.authentication.status
        val revocation = when (result.authentication.crl.status) {
            Revocation.REVOKED -> R.string.revoked
            Revocation.NOT_REVOKED -> R.string.not_revoked
            Revocation.UNKNOWN -> R.string.unknown
            Revocation.NOT_CHECKED -> R.string.not_checked
        }
        binding.overviewPassiveAuth.show(R.string.result_passive_auth, passive.label)
        binding.overviewRevocation.show(R.string.result_revocation, revocation)
        binding.overviewChipAuth.show(R.string.result_chip_auth, chip.label)

        binding.verificationPassiveAuth.show(R.string.result_passive_auth, passive.label)
        binding.verificationRevocation.show(R.string.result_revocation, revocation)
        binding.verificationChipAuth.show(R.string.result_chip_auth, chip.label)

        bindNote(binding.overviewNoteCard, binding.overviewNote)
        bindNote(binding.verificationNoteCard, binding.verificationNote)
    }

    private fun bindNote(card: MaterialCardView, textView: TextView) {
        val note = when (result.authentication.crl.status) {
            Revocation.REVOKED -> Triple(
                R.string.revoked_note,
                com.google.android.material.R.attr.colorErrorContainer,
                com.google.android.material.R.attr.colorOnErrorContainer,
            )
            Revocation.NOT_CHECKED -> Triple(
                R.string.failed_note,
                com.google.android.material.R.attr.colorErrorContainer,
                com.google.android.material.R.attr.colorOnErrorContainer,
            )
            Revocation.UNKNOWN -> Triple(
                R.string.unknown_note,
                com.google.android.material.R.attr.colorSurfaceContainerHigh,
                com.google.android.material.R.attr.colorOnSurfaceVariant,
            )
            Revocation.NOT_REVOKED -> null
        } ?: return
        val (messageRes, bgAttr, fgAttr) = note
        card.setCardBackgroundColor(MaterialColors.getColor(card, bgAttr))
        textView.setTextColor(MaterialColors.getColor(textView, fgAttr))
        textView.setText(messageRes)
        card.isVisible = true
    }

    private fun AuthStatusBinding.show(title: Int, status: Int) {
        label.setText(title)
        value.setText(status)
        val (iconRes, colorAttr) = when (status) {
            R.string.pass, R.string.not_revoked ->
                R.drawable.ic_status_pass to androidx.appcompat.R.attr.colorPrimary
            R.string.failed, R.string.revoked ->
                R.drawable.ic_status_fail to androidx.appcompat.R.attr.colorError
            R.string.unsupported ->
                R.drawable.ic_status_unsupported to com.google.android.material.R.attr.colorOnSurfaceVariant
            else ->
                R.drawable.ic_status_unknown to com.google.android.material.R.attr.colorOnSurfaceVariant
        }
        val color = MaterialColors.getColor(value, colorAttr)
        icon.setImageResource(iconRes)
        icon.imageTintList = ColorStateList.valueOf(color)
        value.setTextColor(color)
    }

    private fun bindIdentity() {
        val mrz = passport.mrz
        binding.names.field(R.string.result_last_name, formatMrzName(mrz.primaryIdentifier))
        binding.names.field(R.string.result_first_name, formatMrzName(mrz.secondaryIdentifier))
        val photo = (result.portrait as? Portrait.Preview)?.bitmap
        binding.viewPhoto.isVisible = photo != null
        binding.viewPhoto.setImageBitmap(photo)
        binding.viewPhoto.setOnClickListener {
            passport.images.firstOrNull { it.group == 2 || it.group == 5 }?.showPreview(activity)
        }
        val today = LocalDate.now()
        with(binding.identity) {
            row(R.string.input_passport_number, mrz.documentNumber)
            row(
                R.string.result_gender,
                context.getString(
                    when (mrz.gender.toString().uppercase()) {
                        "MALE" -> R.string.male
                        "FEMALE" -> R.string.female
                        else -> R.string.unknown
                    },
                ),
            )
            val birth = passport.birthDate
            val age = birth?.let { Period.between(it, today).years }
            if (age != null && age >= 0 && !birth.isAfter(today)) {
                row(R.string.input_date_of_birth, birth.toString(), detail = context.getString(R.string.name_age, age))
            } else {
                row(R.string.input_date_of_birth, mrz.dateOfBirth)
            }
            row(R.string.result_nationality, mrz.nationality)
            row(R.string.result_state, mrz.issuingState)
            val issue = passport.issueDate
            val expiry = passport.expiryDate
            row(R.string.issue_date, issue?.toString())
            val days = expiry?.let { ChronoUnit.DAYS.between(today, it) }
            val expired = days != null && days < 0
            val remaining = when {
                days == null -> null
                days < 0 -> context.getString(R.string.expired)
                days == 0L -> context.getString(R.string.expires_today)
                else -> resources.getQuantityString(R.plurals.remaining, days.toInt(), days)
            }
            row(R.string.input_expiration_date, expiry?.toString() ?: mrz.dateOfExpiry, expired, remaining)
            if (issue != null && expiry != null && issue < expiry) {
                binding.validity.apply {
                    isVisible = true
                    max = ChronoUnit.DAYS.between(issue, expiry).toInt()
                    progress = ChronoUnit.DAYS.between(issue, today).toInt().coerceIn(0, max)
                    if (expired) {
                        setIndicatorColor(MaterialColors.getColor(this, androidx.appcompat.R.attr.colorError))
                    }
                    contentDescription = context.getString(R.string.validity)
                }
                binding.validityDates.isVisible = true
                binding.validityStart.text = issue.toString()
                binding.validityEnd.text = expiry.toString()
            }
        }
        binding.additional.showAdditional(passport)
    }

    private class PageAdapter(
        private val pages: List<NestedScrollView>,
        private val onBind: (Int) -> Unit,
    ) : RecyclerView.Adapter<PageAdapter.Holder>() {
        class Holder(view: View) : RecyclerView.ViewHolder(view)

        override fun getItemCount(): Int = pages.size

        override fun getItemViewType(position: Int): Int = position

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val page = pages[viewType]
            (page.parent as? ViewGroup)?.removeView(page)
            page.layoutParams = RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            return Holder(page)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            onBind(position)
        }
    }
}

private val Authentication.label: Int get() = when (this) {
    Authentication.PASS -> R.string.pass
    Authentication.FAILED -> R.string.failed
    Authentication.UNKNOWN -> R.string.unknown
    Authentication.UNSUPPORTED -> R.string.unsupported
}
