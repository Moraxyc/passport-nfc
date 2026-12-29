package com.moraxyc.passportreader.trust

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class PassiveAuthenticationTest {
    private val issuer = TestIssuer()
    private val signer = issuer.issue(issuer.keys.public)
    private val groups = mapOf(1 to true, 2 to true)

    @Test fun skipsRevocationUnlessLocalVerificationSucceeds() {
        for (verification in listOf(
            null,
            Verification(signer, null, true, groups),
            Verification(signer, issuer.certificate, false, groups),
            Verification(signer, issuer.certificate, true, groups + (2 to false)),
            Verification(signer, issuer.certificate, true, mapOf(1 to true)),
        )) {
            val result = PassiveAuthentication.evaluate(verification) { error("Unexpected CRL lookup") }
            assertEquals(Revocation.NOT_CHECKED, result.crl.status)
            assertEquals(Authentication.FAILED, result.status)
            assertSame(verification, result.verification)
        }
    }

    @Test fun distinguishesUnavailableRevocationFromSuccess() {
        val verified = Verification(signer, issuer.certificate, true, groups)
        for ((revocation, expected) in mapOf(
            Revocation.UNKNOWN to Authentication.UNKNOWN,
            Revocation.REVOKED to Authentication.FAILED,
            Revocation.NOT_REVOKED to Authentication.PASS,
        )) {
            val result = PassiveAuthentication.evaluate(verified) {
                assertSame(signer, it)
                CrlResult(revocation)
            }
            assertEquals(expected, result.status)
            assertEquals(revocation, result.crl.status)
        }
    }
}
