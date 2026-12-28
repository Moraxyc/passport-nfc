package com.tananaev.passportreader

import android.view.LayoutInflater
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.StringRes
import com.google.android.material.color.MaterialColors
import com.tananaev.passportreader.databinding.ResultFieldBinding
import com.tananaev.passportreader.databinding.ResultRowBinding

internal fun LinearLayout.heading(@StringRes title: Int) {
    val view = LayoutInflater.from(context).inflate(R.layout.section_title, this, false) as TextView
    view.setText(title)
    addView(view)
}

internal fun LinearLayout.row(@StringRes title: Int, text: String?, error: Boolean = false) =
    row(context.getString(title), text, error)

internal fun LinearLayout.row(title: String, text: String?, error: Boolean = false) {
    if (text.isNullOrBlank()) return
    val row = ResultRowBinding.inflate(LayoutInflater.from(context), this, true)
    row.label.text = title
    row.value.text = text
    if (error) row.value.setTextColor(MaterialColors.getColor(row.value, androidx.appcompat.R.attr.colorError))
}

internal fun LinearLayout.field(@StringRes title: Int, text: String?) {
    if (text.isNullOrBlank()) return
    val item = ResultFieldBinding.inflate(LayoutInflater.from(context), this, true)
    item.label.setText(title)
    item.value.text = text
}

internal fun LinearLayout.showAdditional(passport: PassportData) {
    passport.personal?.let { data ->
        heading(R.string.more_personal)
        row(R.string.full_name, data.nameOfHolder?.let(::formatMrzName))
        row(R.string.other_names, data.otherNames?.joinToString())
        row(R.string.personal_no, data.personalNumber)
        if (passport.birthDate == null) row(R.string.input_date_of_birth, data.fullDateOfBirth)
        row(R.string.birth_place, data.placeOfBirth?.joinToString())
        row(R.string.address, data.permanentAddress?.joinToString())
        row(R.string.phone, data.telephone)
        row(R.string.profession, data.profession)
        row(R.string.title, data.title)
        row(R.string.summary, data.personalSummary)
        row(R.string.other_documents, data.otherValidTDNumbers?.joinToString())
        row(R.string.custody, data.custodyInformation)
    }
    passport.document?.let { data ->
        heading(R.string.more_document)
        row(R.string.authority, data.issuingAuthority)
        if (passport.issueDate == null) row(R.string.issue_date, data.dateOfIssue)
        row(R.string.other_people, data.namesOfOtherPersons?.joinToString())
        row(R.string.endorsements, data.endorsementsAndObservations)
        row(R.string.tax, data.taxOrExitRequirements)
        row(R.string.personalized, data.dateAndTimeOfPersonalization)
        row(R.string.system_serial, data.personalizationSystemSerialNumber)
    }
}
