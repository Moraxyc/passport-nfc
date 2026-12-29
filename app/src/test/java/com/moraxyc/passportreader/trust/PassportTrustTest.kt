package com.moraxyc.passportreader.trust

import org.bouncycastle.asn1.icao.CscaMasterList
import org.bouncycastle.asn1.x509.Certificate
import org.jmrtd.lds.SODFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.cert.CertPathValidatorException
import java.util.Date

class PassportTrustTest {
    private val issuer = TestIssuer()
    private val trust = PassportTrust(CscaMasterList(arrayOf(
        Certificate.getInstance(issuer.certificate.encoded),
    )).encoded.inputStream())
    private val keys = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    private val signer = issuer.issue(keys.public)

    @Test fun verifiesCmsWithDifferentIssuerAlgorithmAndAbsentBasicConstraints() {
        val groups = mapOf(1 to byteArrayOf(1), 2 to byteArrayOf(2), 14 to byteArrayOf(14))
        val digest = MessageDigest.getInstance("SHA-256")
        val hashes = groups.mapValues { digest.digest(it.value) }
        val sod = SODFile("SHA-256", "SHA256withRSA", hashes, keys.private, signer)
        val verified = trust.verify(sod, groups)
        assertEquals(signer, verified.signer)
        assertEquals(issuer.certificate, verified.anchor)
        assertEquals(true, verified.authenticated)
        val altered = trust.verify(sod, groups + (14 to byteArrayOf(0)))
        assertEquals(false, altered.authenticated)
        assertEquals(mapOf(1 to true, 2 to true, 14 to false), altered.groupMatches)
        assertEquals(false, trust.verify(sod, groups - 2).authenticated)
        val other = TestIssuer().certificate
        val untrusted = PassportTrust(CscaMasterList(arrayOf(Certificate.getInstance(other.encoded))).encoded.inputStream())
        val rejected = untrusted.verify(sod, groups)
        assertEquals(null, rejected.anchor)
        assertEquals(false, rejected.authenticated)
    }

    @Test fun rejectsCaExpiredAndUntrustedSigners() {
        trust.verifySigner(issuer.issue(keys.public, false))
        assertThrows(IllegalArgumentException::class.java) { trust.verifySigner(issuer.certificate) }
        assertThrows(CertPathValidatorException::class.java) { trust.verifySigner(signer, Date(4102444801000L)) }
        assertThrows(CertPathValidatorException::class.java) { trust.verifySigner(TestIssuer().issue(keys.public)) }
    }
}
