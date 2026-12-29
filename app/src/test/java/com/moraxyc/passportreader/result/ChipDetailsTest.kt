package com.moraxyc.passportreader.result

import com.moraxyc.passportreader.R
import org.junit.Assert.assertEquals
import org.junit.Test

class ChipDetailsTest {
    @Test fun formatsFullHexRowWithOffsetAndAscii() {
        val bytes = byteArrayOf(0x61, 0x5B, 0x5F, 0x1F, 0x58, 0x50, 0x3C, 0x43)
        assertEquals("0000  61 5B 5F 1F 58 50 3C 43  a[_.XP<C", formatHexRow(bytes, 0))
    }

    @Test fun alignsAsciiColumnOnPartialLastRow() {
        val bytes = byteArrayOf(
            0x61, 0x5B, 0x5F, 0x1F, 0x58, 0x50, 0x3C, 0x43,
            0x41, 0x42, 0x43,
        )
        val fullRow = formatHexRow(bytes, 0)
        val lastRow = formatHexRow(bytes, 8)
        assertEquals("0008  41 42 43                 ABC", lastRow)
        assertEquals(fullRow.indexOf("a[_.XP<C"), lastRow.indexOf("ABC"))
    }

    @Test fun rendersPrintableAndNonPrintableAsciiBoundaries() {
        val bytes = byteArrayOf(
            0x00, 0x1F, 0x20, 0x7E, 0x7F, 0x80.toByte(), 0xFF.toByte(), 0x41,
        )
        assertEquals("0000  00 1F 20 7E 7F 80 FF 41  .. ~...A", formatHexRow(bytes, 0))
    }

    private fun formatSecurityProtocol(oid: String) = formatSecurityProtocol(oid) { family ->
        when (family) {
            R.string.protocol_active_auth -> "Active Authentication"
            R.string.protocol_chip_key -> "Chip Authentication Public Key"
            R.string.protocol_terminal_auth -> "Terminal Authentication"
            R.string.protocol_chip_auth -> "Chip Authentication"
            R.string.protocol_pace -> "PACE"
            else -> error("Unexpected protocol: $family")
        }
    }

    @Test fun localizesProtocolFamiliesWithoutTranslatingIdentifiers() {
        val label = { id: Int ->
            assertEquals(R.string.protocol_chip_auth, id)
            "芯片认证"
        }
        assertEquals("芯片认证 ECDH AES-128", formatSecurityProtocol("id-CA-ECDH-AES-CBC-CMAC-128", label))
        val unknown = "0.4.0.127.0.7.2.2.3.99"
        assertEquals("芯片认证 ($unknown)", formatSecurityProtocol(unknown, label))
    }

    @Test fun formatsKnownSecurityProtocolOids() {
        assertEquals(
            "PACE ECDH-GM AES-128 (0.4.0.127.0.7.2.2.4.2.2)",
            formatSecurityProtocol("0.4.0.127.0.7.2.2.4.2.2"),
        )
        assertEquals(
            "PACE ECDH-CAM AES-256 (0.4.0.127.0.7.2.2.4.6.4)",
            formatSecurityProtocol("0.4.0.127.0.7.2.2.4.6.4"),
        )
        assertEquals(
            "Chip Authentication ECDH AES-128 (0.4.0.127.0.7.2.2.3.2.2)",
            formatSecurityProtocol("0.4.0.127.0.7.2.2.3.2.2"),
        )
        assertEquals(
            "Chip Authentication Public Key ECDH (0.4.0.127.0.7.2.2.1.2)",
            formatSecurityProtocol("0.4.0.127.0.7.2.2.1.2"),
        )
        assertEquals(
            "Terminal Authentication ECDSA SHA-256 (0.4.0.127.0.7.2.2.2.2.3)",
            formatSecurityProtocol("0.4.0.127.0.7.2.2.2.2.3"),
        )
        assertEquals(
            "Active Authentication (2.23.136.1.1.5)",
            formatSecurityProtocol("2.23.136.1.1.5"),
        )
    }

    @Test fun formatsSymbolicAndUnknownSecurityProtocols() {
        assertEquals(
            "PACE ECDH-GM AES-128",
            formatSecurityProtocol("id-PACE-ECDH-GM-AES-CBC-CMAC-128"),
        )
        assertEquals(
            "Active Authentication",
            formatSecurityProtocol("id-AA"),
        )
        assertEquals(
            "PACE (0.4.0.127.0.7.2.2.4.9.9)",
            formatSecurityProtocol("0.4.0.127.0.7.2.2.4.9.9"),
        )
        assertEquals(
            "1.2.3.4.5",
            formatSecurityProtocol("1.2.3.4.5"),
        )
    }
}
