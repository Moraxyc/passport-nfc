package com.moraxyc.passportreader.trust

import org.bouncycastle.asn1.ASN1ApplicationSpecific
import org.bouncycastle.asn1.ASN1InputStream
import org.bouncycastle.asn1.icao.CscaMasterList
import org.bouncycastle.cms.CMSSignedData
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder
import org.jmrtd.lds.SODFile
import org.spongycastle.jce.provider.BouncyCastleProvider
import java.io.InputStream
import java.security.MessageDigest
import java.security.cert.CertPathValidator
import java.security.cert.CertificateFactory
import java.security.cert.PKIXCertPathValidatorResult
import java.security.cert.PKIXParameters
import java.security.cert.TrustAnchor
import java.security.cert.X509Certificate
import java.util.Date

internal val passportProvider = BouncyCastleProvider()

internal class Verification(
    val signer: X509Certificate?,
    val anchor: X509Certificate?,
    val signatureValid: Boolean?,
    val groupMatches: Map<Int, Boolean>,
) {
    val authenticated: Boolean get() = anchor != null && signatureValid == true &&
        groupMatches[1] == true && groupMatches[2] == true && groupMatches.values.all { it }
}

internal class PassportTrust(masterList: InputStream) {
    private val authorities = ASN1InputStream(masterList).use { input ->
        val factory = CertificateFactory.getInstance("X.509", passportProvider)
        generateSequence { input.readObject() }.flatMap { list ->
            CscaMasterList.getInstance(list).certStructs.asSequence()
        }.map { certificate ->
            factory.generateCertificate(certificate.encoded.inputStream()) as X509Certificate
        }.groupBy { it.subjectX500Principal }
    }

    fun issuers(signer: X509Certificate) = authorities[signer.issuerX500Principal].orEmpty()

    fun verifySigner(signer: X509Certificate, now: Date = Date()): X509Certificate {
        // A DSC is an end entity. Older CHN signers omit Basic Constraints entirely.
        require(signer.basicConstraints < 0 && signer.keyUsage?.get(0) != false)
        val anchors = issuers(signer).mapTo(mutableSetOf()) { TrustAnchor(it, null) }
        val parameters = PKIXParameters(anchors).apply {
            date = now
            // Check the issuer-wide ICAO CRL after verifying CMS, including across CSCA rollover.
            isRevocationEnabled = false
        }
        val path = CertificateFactory.getInstance("X.509", passportProvider).generateCertPath(listOf(signer))
        val result = CertPathValidator.getInstance("PKIX").validate(path, parameters) as PKIXCertPathValidatorResult
        return result.trustAnchor.trustedCert
    }

    fun verify(sod: SODFile, groups: Map<Int, ByteArray>): Verification {
        val digest = MessageDigest.getInstance(sod.digestAlgorithm)
        val hashes = sod.dataGroupHashes
        val matches = groups.mapValues { (number, bytes) -> digest.digest(bytes).contentEquals(hashes[number]) }
        val cms = CMSSignedData(ASN1ApplicationSpecific.getInstance(sod.encoded).contents)
        val info = cms.signerInfos.signers.singleOrNull()
        val holder = info?.let { cms.certificates.getMatches(null).singleOrNull { cert -> it.sid.match(cert) } }
        if (info == null || holder == null) return Verification(null, null, null, matches)
        val signer = CertificateFactory.getInstance("X.509", passportProvider)
            .generateCertificate(holder.encoded.inputStream()) as X509Certificate
        // Keep the actual PKIX anchor: CSCA key rollovers can leave multiple certificates with the same name.
        val anchor = try {
            verifySigner(signer)
        } catch (_: java.security.GeneralSecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
        val valid = try {
            info.verify(JcaSimpleSignerInfoVerifierBuilder().setProvider(passportProvider).build(signer))
        } catch (_: org.bouncycastle.cms.CMSException) {
            false
        }
        return Verification(signer, anchor, valid, matches)
    }
}
