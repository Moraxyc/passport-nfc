package com.tananaev.passportreader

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
import java.security.cert.PKIXParameters
import java.security.cert.TrustAnchor
import java.security.cert.X509Certificate
import java.util.Date

internal val passportProvider = BouncyCastleProvider()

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

    fun verifySigner(signer: X509Certificate, now: Date = Date()) {
        // A DSC is an end entity. Older CHN signers omit Basic Constraints entirely.
        require(signer.basicConstraints < 0 && signer.keyUsage?.get(0) != false)
        val anchors = issuers(signer).mapTo(mutableSetOf()) { TrustAnchor(it, null) }
        val parameters = PKIXParameters(anchors).apply {
            date = now
            // Check the issuer-wide ICAO CRL after verifying CMS, including across CSCA rollover.
            isRevocationEnabled = false
        }
        val path = CertificateFactory.getInstance("X.509", passportProvider).generateCertPath(listOf(signer))
        CertPathValidator.getInstance("PKIX").validate(path, parameters)
    }

    fun authenticate(sod: SODFile, groups: Map<Int, ByteArray>): X509Certificate {
        val digest = MessageDigest.getInstance(sod.digestAlgorithm)
        val hashes = sod.dataGroupHashes
        require(groups.keys.containsAll(listOf(1, 2)))
        for ((number, bytes) in groups) {
            require(digest.digest(bytes).contentEquals(hashes[number])) { "DG$number digest mismatch" }
        }

        // The SOD signer and signature algorithm come from CMS, not the CSCA signature on the DSC.
        val cms = CMSSignedData(ASN1ApplicationSpecific.getInstance(sod.encoded).contents)
        val info = cms.signerInfos.signers.single()
        val holder = cms.certificates.getMatches(null).single { info.sid.match(it) }
        val signer = CertificateFactory.getInstance("X.509", passportProvider)
            .generateCertificate(holder.encoded.inputStream()) as X509Certificate
        verifySigner(signer)
        require(info.verify(JcaSimpleSignerInfoVerifierBuilder().setProvider(passportProvider).build(signer))) { "Invalid SOD signature" }
        return signer
    }
}
