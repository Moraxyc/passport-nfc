package com.moraxyc.passportreader.result

import android.animation.ValueAnimator
import android.content.res.ColorStateList
import android.graphics.drawable.RotateDrawable
import android.transition.TransitionManager
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import com.google.android.material.button.MaterialButton
import com.google.android.material.color.MaterialColors
import com.moraxyc.passportreader.R
import com.moraxyc.passportreader.chip.isRestricted
import com.moraxyc.passportreader.databinding.ChainStepBinding
import com.moraxyc.passportreader.scan.ScanState
import org.bouncycastle.asn1.ASN1ObjectIdentifier
import org.bouncycastle.asn1.ASN1String
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x500.style.BCStyle
import java.security.MessageDigest
import java.security.PublicKey
import java.security.cert.X509Certificate
import java.security.interfaces.ECPublicKey
import java.security.interfaces.RSAPublicKey
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Date

private enum class StepStatus { PASS, FAIL, NOT_CHECKED }

internal fun PublicKey.description() = when (this) {
    is RSAPublicKey -> "RSA " + modulus.bitLength()
    is ECPublicKey -> "EC " + params.curve.field.fieldSize
    else -> algorithm
}

internal fun formatCertificateSummary(name: X500Name, fallback: String = name.toString()): String {
    fun value(oid: ASN1ObjectIdentifier): String? =
        name.getRDNs(oid)
            .flatMap { it.typesAndValues.asList() }
            .firstOrNull { it.type == oid }
            ?.value
            ?.let { if (it is ASN1String) it.string else it.toString() }
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

    val cn = value(BCStyle.CN)
    val meta = listOfNotNull(value(BCStyle.O), value(BCStyle.C)).joinToString(" · ")
    val lines = listOfNotNull(cn, meta.takeIf { it.isNotEmpty() })
    return if (lines.isNotEmpty()) lines.joinToString("\n") else fallback
}

internal fun formatCertificateSummary(dn: String): String {
    val trimmed = dn.trim()
    if (trimmed.isEmpty()) return ""
    val parsed = try {
        X500Name(trimmed)
    } catch (_: Exception) {
        return trimmed
    }
    return formatCertificateSummary(parsed, trimmed)
}

private fun X509Certificate.subjectSummary(): String {
    val raw = subjectX500Principal.name
    val parsed = try {
        X500Name.getInstance(subjectX500Principal.encoded)
    } catch (_: Exception) {
        null
    } ?: return formatCertificateSummary(raw)
    return formatCertificateSummary(parsed, raw)
}

private fun Date.utc(): String = toInstant().atZone(ZoneOffset.UTC).format(DateTimeFormatter.ISO_LOCAL_DATE)

private fun ByteArray.hex() = joinToString(":") { "%02X".format(it) }

private fun MaterialButton.attachExpandIcon(): RotateDrawable? {
    val base = icon ?: return null
    return RotateDrawable().apply {
        drawable = base
        fromDegrees = 0f
        toDegrees = 180f
    }.also { icon = it }
}

private fun RotateDrawable.animateTo(expanded: Boolean) {
    val target = if (expanded) 10000 else 0
    ValueAnimator.ofInt(level, target).apply {
        duration = 200L
        addUpdateListener { level = it.animatedValue as Int }
        start()
    }
}

private fun LinearLayout.certificate(cert: X509Certificate) {
    field(R.string.subject, cert.subjectSummary())
    val button = LayoutInflater.from(context).inflate(R.layout.detail_toggle, this, false) as MaterialButton
    val chevron = button.attachExpandIcon()
    addView(button)
    val details = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        isVisible = false
        field(R.string.subject, cert.subjectX500Principal.name)
        if (cert.issuerX500Principal != cert.subjectX500Principal) field(R.string.issuer, cert.issuerX500Principal.name)
        field(R.string.serial, cert.serialNumber.toString(16).uppercase())
        field(R.string.validity, "${cert.notBefore.utc()} – ${cert.notAfter.utc()}")
        row(R.string.key, cert.publicKey.description())
        row(R.string.algorithm, cert.sigAlgName)
        field(R.string.fingerprint, MessageDigest.getInstance("SHA-256").digest(cert.encoded).hex())
    }
    addView(details)
    val transitionRoot = (parent?.parent as? ViewGroup) ?: this
    button.setOnClickListener {
        val expanded = !details.isVisible
        TransitionManager.beginDelayedTransition(transitionRoot)
        details.isVisible = expanded
        button.setText(if (expanded) R.string.collapse else R.string.cert_details)
        chevron?.animateTo(expanded)
    }
}

private fun LinearLayout.step(number: Int, title: Int, status: StepStatus): LinearLayout {
    val item = ChainStepBinding.inflate(LayoutInflater.from(context), this, true)
    item.step.text = "%d".format(number)
    val (bgAttr, fgAttr) = when (status) {
        StepStatus.PASS -> com.google.android.material.R.attr.colorPrimaryContainer to
            com.google.android.material.R.attr.colorOnPrimaryContainer
        StepStatus.FAIL -> com.google.android.material.R.attr.colorErrorContainer to
            com.google.android.material.R.attr.colorOnErrorContainer
        StepStatus.NOT_CHECKED -> com.google.android.material.R.attr.colorSurfaceContainerHighest to
            com.google.android.material.R.attr.colorOnSurfaceVariant
    }
    item.step.backgroundTintList = ColorStateList.valueOf(MaterialColors.getColor(item.step, bgAttr))
    item.step.setTextColor(MaterialColors.getColor(item.step, fgAttr))
    item.title.setText(title)
    item.connector.isVisible = number < 3
    return item.content
}

internal fun LinearLayout.showTrust(result: ScanState.Complete) {
    val verification = result.authentication.verification
    val files = result.passport.files
    val sod = files.sod
    heading(R.string.chain)
    with(step(1, R.string.anchor, if (verification?.anchor != null) StepStatus.PASS else StepStatus.FAIL)) {
        if (verification?.anchor != null) certificate(verification.anchor) else message(R.string.untrusted)
    }
    with(step(2, R.string.signer, if (verification?.signer != null) StepStatus.PASS else StepStatus.FAIL)) {
        if (verification?.signer != null) certificate(verification.signer) else message(R.string.unknown_signer)
    }
    val step3Status = when (verification?.signatureValid) {
        true -> StepStatus.PASS
        false -> StepStatus.FAIL
        null -> StepStatus.NOT_CHECKED
    }
    with(step(3, R.string.sod_signature, step3Status)) {
        val signature = when (verification?.signatureValid) {
            true -> R.string.valid
            false -> R.string.invalid
            null -> R.string.not_checked
        }
        val signatureColor = when (verification?.signatureValid) {
            true -> androidx.appcompat.R.attr.colorPrimary
            false -> androidx.appcompat.R.attr.colorError
            null -> com.google.android.material.R.attr.colorOnSurfaceVariant
        }
        row(
            R.string.signature,
            context.getString(signature),
            signature == R.string.invalid,
            statusColorAttr = signatureColor,
        )
        row(R.string.algorithm, sod?.digestEncryptionAlgorithm)
        row(R.string.digest, sod?.digestAlgorithm)
    }
    val crl = result.authentication.crl
    if (crl.url != null) {
        heading(R.string.crl)
        field(R.string.source, crl.url.toString())
        row(R.string.updated, crl.issued?.utc())
        row(R.string.next_update, crl.nextUpdate?.utc())
        row(R.string.revoked_at, crl.revokedAt?.utc(), true)
    }
    heading(R.string.group_checks)
    val matches = verification?.groupMatches.orEmpty()
    val hashes = sod?.dataGroupHashes.orEmpty()
    val digestViews = mutableListOf<TextView>()
    if (files.advertised.any { it in hashes }) {
        val toggle = LayoutInflater.from(context).inflate(R.layout.detail_toggle, this, false) as MaterialButton
        toggle.setText(R.string.show_hashes)
        val chevron = toggle.attachExpandIcon()
        addView(toggle)
        var hashesVisible = false
        toggle.setOnClickListener {
            hashesVisible = !hashesVisible
            TransitionManager.beginDelayedTransition(this)
            for (view in digestViews) view.isVisible = hashesVisible
            toggle.setText(if (hashesVisible) R.string.hide_hashes else R.string.show_hashes)
            chevron?.animateTo(hashesVisible)
        }
    }
    for (number in files.advertised) {
        val status = when {
            isRestricted(number) -> R.string.restricted
            number !in files.groups -> R.string.unread
            number !in hashes -> R.string.no_hash
            matches[number] == true -> R.string.matched
            matches[number] == false -> R.string.mismatch
            else -> R.string.not_checked
        }
        val statusColor = when (status) {
            R.string.matched -> androidx.appcompat.R.attr.colorPrimary
            R.string.mismatch -> androidx.appcompat.R.attr.colorError
            else -> com.google.android.material.R.attr.colorOnSurfaceVariant
        }
        val title = groupTitle(number)
        row(title, context.getString(status), status == R.string.mismatch, statusColorAttr = statusColor)
        hashes[number]?.let { bytes ->
            val view = digest(title, bytes.hex())
            view.isVisible = false
            digestViews.add(view)
        }
    }
}

private fun LinearLayout.digest(label: String, text: String): TextView {
    val view = LayoutInflater.from(context).inflate(R.layout.digest_text, this, false) as TextView
    view.text = text
    view.enableLongPressCopy(label, text)
    addView(view)
    return view
}
