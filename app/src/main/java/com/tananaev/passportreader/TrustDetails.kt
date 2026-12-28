package com.tananaev.passportreader

import android.view.LayoutInflater
import android.widget.LinearLayout
import androidx.core.view.isVisible
import com.google.android.material.button.MaterialButton
import com.tananaev.passportreader.databinding.ChainStepBinding
import java.security.MessageDigest
import java.security.PublicKey
import java.security.cert.X509Certificate
import java.security.interfaces.ECPublicKey
import java.security.interfaces.RSAPublicKey
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Date

internal fun PublicKey.description() = when (this) {
    is RSAPublicKey -> "RSA · " + modulus.bitLength()
    is ECPublicKey -> "EC · " + params.curve.field.fieldSize
    else -> algorithm
}

private fun Date.utc(): String = toInstant().atZone(ZoneOffset.UTC).format(DateTimeFormatter.ISO_LOCAL_DATE)

private fun ByteArray.hex() = joinToString(":") { "%02X".format(it) }

private fun LinearLayout.certificate(cert: X509Certificate) {
    field(R.string.subject, cert.subjectX500Principal.name)
    val button = LayoutInflater.from(context).inflate(R.layout.detail_toggle, this, false) as MaterialButton
    addView(button)
    val details = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        isVisible = false
        if (cert.issuerX500Principal != cert.subjectX500Principal) field(R.string.issuer, cert.issuerX500Principal.name)
        field(R.string.serial, cert.serialNumber.toString(16).uppercase())
        field(R.string.validity, "${cert.notBefore.utc()} – ${cert.notAfter.utc()}")
        row(R.string.key, cert.publicKey.description())
        row(R.string.algorithm, cert.sigAlgName)
        field(R.string.fingerprint, MessageDigest.getInstance("SHA-256").digest(cert.encoded).hex())
    }
    addView(details)
    button.setOnClickListener {
        details.isVisible = !details.isVisible
        button.setText(if (details.isVisible) R.string.collapse else R.string.cert_details)
    }
}

private fun LinearLayout.step(number: Int, title: Int): LinearLayout {
    val item = ChainStepBinding.inflate(LayoutInflater.from(context), this, true)
    item.step.text = "%d".format(number)
    item.title.setText(title)
    item.connector.isVisible = number < 3
    return item.content
}

internal fun LinearLayout.showTrust(result: ScanState.Complete) {
    val verification = result.verification
    val files = result.passport.files
    val sod = files.sod
    heading(R.string.chain)
    with(step(1, R.string.anchor)) {
        if (verification?.anchor != null) certificate(verification.anchor)
        else row(R.string.verification, context.getString(R.string.untrusted), true)
    }
    with(step(2, R.string.signer)) {
        if (verification?.signer != null) certificate(verification.signer)
        else row(R.string.verification, context.getString(R.string.unknown_signer), true)
    }
    with(step(3, R.string.sod_signature)) {
        val signature = when (verification?.signatureValid) {
            true -> R.string.signed
            false -> R.string.failed
            null -> R.string.not_checked
        }
        row(R.string.verification, context.getString(signature), signature == R.string.failed)
        row(R.string.algorithm, sod?.digestEncryptionAlgorithm)
        row(R.string.digest, sod?.digestAlgorithm)
    }
    val crl = result.crl
    heading(R.string.crl)
    field(R.string.source, crl.url?.toString())
    row(R.string.updated, crl.issued?.utc())
    row(R.string.next_update, crl.nextUpdate?.utc())
    row(R.string.revoked_at, crl.revokedAt?.utc(), true)
    if (crl.url == null) {
        val status = if (crl.status == Revocation.NOT_CHECKED) R.string.not_checked else R.string.unknown
        row(R.string.result_revocation, context.getString(status))
    }
    heading(R.string.group_checks)
    val matches = verification?.groupMatches.orEmpty()
    if (matches.isNotEmpty()) {
        field(R.string.hash_coverage, context.getString(R.string.group_count, matches.values.count { it }, matches.size))
    }
    val hashes = sod?.dataGroupHashes.orEmpty()
    for (number in files.advertised) {
        val status = when {
            isRestricted(number) -> R.string.restricted
            number !in files.groups -> R.string.unread
            number !in hashes -> R.string.no_hash
            matches[number] == true -> R.string.matched
            matches[number] == false -> R.string.mismatch
            else -> R.string.not_checked
        }
        row("DG$number", context.getString(status), matches[number] == false)
    }
    if (hashes.isNotEmpty()) {
        field(R.string.hashes, hashes.toSortedMap().entries.joinToString("\n\n") { (number, hash) ->
            "DG$number\n" + hash.hex()
        })
    }
}
