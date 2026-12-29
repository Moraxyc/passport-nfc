package com.moraxyc.passportreader.trust

import org.bouncycastle.asn1.ASN1OctetString
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x500.style.BCStyle
import org.bouncycastle.asn1.x509.CRLDistPoint
import org.bouncycastle.asn1.x509.DistributionPointName
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.GeneralName
import org.bouncycastle.asn1.x509.GeneralNames
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.GeneralSecurityException
import java.security.cert.CertificateFactory
import java.security.cert.X509CRL
import java.security.cert.X509Certificate
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

internal enum class Revocation { NOT_CHECKED, UNKNOWN, REVOKED, NOT_REVOKED }

internal class CrlResult(
    val status: Revocation,
    val url: URL? = null,
    val issued: Date? = null,
    val nextUpdate: Date? = null,
    val revokedAt: Date? = null,
)

internal class RevocationChecker(private val download: (URL) -> ByteArray = ::downloadCrl) {
    private class VerifiedList(val crl: X509CRL, val url: URL, val fetchedAt: Long) {
        fun check(signer: X509Certificate): CrlResult {
            val entry = crl.getRevokedCertificate(signer.serialNumber)
            val status = if (entry != null) Revocation.REVOKED else Revocation.NOT_REVOKED
            return CrlResult(status, url, crl.thisUpdate, crl.nextUpdate, entry?.revocationDate)
        }
    }

    private var cached: VerifiedList? = null

    @Synchronized
    fun check(signer: X509Certificate, issuers: List<X509Certificate>, now: Date = Date()): CrlResult {
        val issuer = signer.issuerX500Principal
        val authorities = issuers.filter { it.subjectX500Principal == issuer }
        if (authorities.isEmpty()) return CrlResult(Revocation.UNKNOWN)
        cached?.let { list ->
            val crl = list.crl
            if (now.time - list.fetchedAt in 0 until TimeUnit.HOURS.toMillis(1) &&
                crl.issuerX500Principal == issuer && crl.currentAt(now) && authorities.any { it.signed(crl, now) }
            ) return list.check(signer)
        }
        val file = try {
            crlFile(signer, authorities)
        } catch (_: IllegalArgumentException) {
            null
        } ?: return CrlResult(Revocation.UNKNOWN)
        for (mirror in listOf(1, 2)) {
            try {
                val url = URL("https://pkddownload$mirror.icao.int/CRLs/$file.crl")
                val bytes = download(url)
                val factory = CertificateFactory.getInstance("X.509", passportProvider)
                val crl = factory.generateCRL(bytes.inputStream()) as X509CRL
                if (crl.issuerX500Principal != issuer || !crl.currentAt(now)) continue
                // Only a complete, direct CRL can establish that a serial is absent.
                if (crl.hasUnsupportedCriticalExtension() ||
                    crl.getExtensionValue(Extension.deltaCRLIndicator.id) != null ||
                    crl.getExtensionValue(Extension.issuingDistributionPoint.id) != null) continue

                // After CSCA rollover the current CRL also covers older DSCs from the same issuer.
                if (authorities.none { it.signed(crl, now) }) continue
                val list = VerifiedList(crl, url, now.time)
                cached = list
                return list.check(signer)
            } catch (_: Exception) {
                // A mirror may be offline or return malformed data. Try the other one.
            }
        }
        return CrlResult(Revocation.UNKNOWN)
    }

    private fun X509CRL.currentAt(now: Date) = !thisUpdate.after(now) && nextUpdate?.after(now) == true

    private fun X509Certificate.signed(crl: X509CRL, now: Date): Boolean {
        if (basicConstraints < 0 || keyUsage?.get(6) == false) return false
        return try {
            checkValidity(now)
            crl.verify(publicKey)
            true
        } catch (_: GeneralSecurityException) {
            false
        }
    }
}

private val icaoPoint = Regex("https?://pkddownload[12][.]icao[.]int/CRLs/([A-Z]{3}(?:_[A-Z]{3})?)[.]crl")

internal fun crlFile(signer: X509Certificate, authorities: List<X509Certificate>): String? {
    for (certificate in listOf(signer) + authorities) {
        val extension = certificate.getExtensionValue(Extension.cRLDistributionPoints.id) ?: continue
        val points = CRLDistPoint.getInstance(ASN1OctetString.getInstance(extension).octets)
        for (point in points.distributionPoints) {
            val name = point.distributionPoint ?: continue
            if (name.type != DistributionPointName.FULL_NAME) continue
            for (entry in GeneralNames.getInstance(name.name).names) {
                if (entry.tagNo != GeneralName.uniformResourceIdentifier) continue
                val file = icaoPoint.matchEntire(entry.name.toString())?.groupValues?.get(1) ?: continue
                // Mainland certificates advertise CHN_CHN.crl, which returns 404 on both mirrors.
                return if (file == "CHN_CHN") "CHN" else file
            }
        }
    }
    val issuer = X500Name.getInstance(signer.issuerX500Principal.encoded)
    val country = issuer.getRDNs(BCStyle.C).singleOrNull()?.first?.value?.toString() ?: return null
    if (country !in Locale.getISOCountries()) return null
    return Locale.Builder().setRegion(country).build().getISO3Country()
}

private const val MAX_CRL_BYTES = 2L * 1024 * 1024
private const val TIMEOUT_MS = 3000

private fun downloadCrl(url: URL): ByteArray {
    val connection = url.openConnection() as HttpURLConnection
    try {
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(2L * TIMEOUT_MS)
        connection.instanceFollowRedirects = false
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        connection.useCaches = false
        require(connection.responseCode == HttpURLConnection.HTTP_OK)
        return connection.inputStream.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                check(System.nanoTime() < deadline)
                val count = input.read(buffer)
                if (count < 0) break
                require(output.size() + count <= MAX_CRL_BYTES)
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
    } finally {
        connection.disconnect()
    }
}
