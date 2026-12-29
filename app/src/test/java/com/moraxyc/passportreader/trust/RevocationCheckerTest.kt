package com.moraxyc.passportreader.trust

import org.bouncycastle.asn1.ASN1Integer
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.cert.X509v2CRLBuilder
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException
import java.util.Date

class RevocationCheckerTest {
    private val now = Date(1800000000000L)
    private val previous = TestIssuer()
    private val current = TestIssuer()
    private val signer = previous.issue(previous.keys.public)
    private val issuers = listOf(previous.certificate, current.certificate)

    private fun crl(
        issuer: TestIssuer = current,
        start: Long = -10000,
        end: Long = 10000,
        revoked: Boolean = false,
        delta: Boolean = false,
    ): ByteArray {
        val builder = X509v2CRLBuilder(issuer.name, Date(now.time + start))
        builder.setNextUpdate(Date(now.time + end))
        if (revoked) builder.addCRLEntry(signer.serialNumber, Date(now.time + start), 1)
        if (delta) builder.addExtension(Extension.deltaCRLIndicator, true, ASN1Integer(1L))
        return builder.build(issuer.signature).encoded
    }

    @Test fun normalizesOnlyTheMainlandIcaoPath() {
        for ((file, result) in mapOf("CHN_CHN" to "CHN", "CHN_HKG" to "CHN_HKG", "CHN_MAC" to "CHN_MAC")) {
            val url = "https://pkddownload2.icao.int/CRLs/$file.crl"
            assertEquals(result, crlFile(previous.issue(previous.keys.public, point = url), issuers))
        }
        val url = "https://other.invalid/CRLs/USA.crl"
        assertEquals("CHN", crlFile(previous.issue(previous.keys.public, point = url), issuers))
    }

    @Test fun coversOldSignersWithoutDistributionPointsAfterRollover() {
        val requests = mutableListOf<String>()
        val checker = RevocationChecker { url ->
            requests.add(url.toString())
            if (requests.size == 1) throw IOException()
            crl(revoked = true)
        }
        val result = checker.check(signer, issuers, now)
        assertEquals(Revocation.REVOKED, result.status)
        assertEquals(requests.last(), result.url.toString())
        assertEquals(Date(now.time - 10000), result.revokedAt)
        assertEquals(listOf("https://pkddownload1.icao.int/CRLs/CHN.crl",
            "https://pkddownload2.icao.int/CRLs/CHN.crl"), requests)
    }

    @Test fun reusesVerifiedListUntilNextUpdate() {
        var calls = 0
        val checker = RevocationChecker {
            calls++
            if (calls > 1) throw IOException()
            crl()
        }
        assertEquals(Revocation.NOT_REVOKED, checker.check(signer, issuers, now).status)
        assertEquals(Revocation.NOT_REVOKED, checker.check(signer, issuers, now).status)
        assertEquals(1, calls)
        assertEquals(Revocation.UNKNOWN, checker.check(signer, issuers, Date(now.time + 10000)).status)
    }

    @Test fun rejectsStaleFutureWrongKeyPartialAndMalformedLists() {
        for (invalid in listOf(crl(end = 0), crl(start = 1000), crl(TestIssuer()),
                crl(delta = true), byteArrayOf(1))) {
            assertEquals(Revocation.UNKNOWN, RevocationChecker { invalid }.check(signer, issuers, now).status)
        }
    }
}
