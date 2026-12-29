package com.moraxyc.passportreader.result

import org.bouncycastle.asn1.x500.X500Name
import org.junit.Assert.assertEquals
import org.junit.Test

class TrustDetailsTest {
    @Test fun formatsCnOrganizationAndCountry() {
        assertEquals(
            "CSCA China\nMinistry of Foreign Affairs · CN",
            formatCertificateSummary("CN=CSCA China, O=Ministry of Foreign Affairs, C=CN"),
        )
        assertEquals(
            "csca-germany\nbund · DE",
            formatCertificateSummary("C=DE, O=bund, OU=bsi, CN=csca-germany"),
        )
    }

    @Test fun formatsPartialAttributesAndEscapedCommas() {
        assertEquals(
            "DSC 001\nUS",
            formatCertificateSummary("CN=DSC 001, C=US"),
        )
        assertEquals(
            "Department of State · US",
            formatCertificateSummary("O=Department of State, C=US"),
        )
        assertEquals(
            "Solo Signer",
            formatCertificateSummary("CN=Solo Signer"),
        )
        assertEquals(
            "CSCA\nMinistry, Interior · FR",
            formatCertificateSummary("CN=CSCA, O=Ministry\\, Interior, C=FR"),
        )
    }

    @Test fun formatsX500NameDirectly() {
        assertEquals(
            "Test CSCA\nCN",
            formatCertificateSummary(X500Name("C=CN,CN=Test CSCA")),
        )
    }

    @Test fun fallsBackToRawDnWhenMissingOrMalformed() {
        assertEquals(
            "OU=Passport Division, L=Beijing",
            formatCertificateSummary("OU=Passport Division, L=Beijing"),
        )
        assertEquals(
            "not-a-valid-dn",
            formatCertificateSummary("not-a-valid-dn"),
        )
        assertEquals("", formatCertificateSummary("   "))
    }
}
