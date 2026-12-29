package com.moraxyc.passportreader.chip

import org.jmrtd.lds.ChipAuthenticationInfo
import org.jmrtd.lds.ChipAuthenticationPublicKeyInfo
import org.jmrtd.lds.SecurityInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigInteger
import java.security.KeyPairGenerator

class ChipAuthenticationTest {
    private val key = ChipAuthenticationPublicKeyInfo(
        SecurityInfo.ID_PK_ECDH, KeyPairGenerator.getInstance("EC").generateKeyPair().public, BigInteger.ONE,
    )

    @Test fun missingInfoUsesLegacyProtocolOnlyForASingleKey() {
        assertNull(selectChipAuthentication(emptyList()))
        assertEquals(SecurityInfo.ID_CA_ECDH_3DES_CBC_CBC, selectChipAuthentication(listOf(key))?.protocol)
    }

    @Test fun usesAdvertisedProtocolAndMatchingKeyId() {
        val oid = SecurityInfo.ID_CA_ECDH_AES_CBC_CMAC_128
        val info = ChipAuthenticationInfo(oid, 1, key.keyId)
        val other = ChipAuthenticationInfo(SecurityInfo.ID_CA_ECDH_AES_CBC_CMAC_256, 1, BigInteger.TEN)
        assertEquals(oid, selectChipAuthentication(listOf(key, other, info))?.protocol)
        assertNull(selectChipAuthentication(listOf(key, other)))
        assertNull(selectChipAuthentication(listOf(key, ChipAuthenticationInfo(oid, 2, key.keyId))))
    }
}
