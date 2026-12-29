package com.moraxyc.passportreader.result

import androidx.annotation.StringRes
import com.moraxyc.passportreader.R

private class Protocol(@get:StringRes val family: Int, val suite: String? = null)

// JMRTD can return either a numeric OID or its symbolic name for the same protocol.
private val protocols = buildMap<String, Protocol> {
    fun protocol(oid: String, symbol: String?, @StringRes family: Int, suite: String? = null) {
        val entry = Protocol(family, suite)
        put(oid, entry)
        if (symbol != null) put(symbol, entry)
    }

    protocol("2.23.136.1.1.5", "id-AA", R.string.protocol_active_auth)
    protocol("0.4.0.127.0.7.2.2.1.1", "id-PK-DH", R.string.protocol_chip_key, "DH")
    protocol("0.4.0.127.0.7.2.2.1.2", "id-PK-ECDH", R.string.protocol_chip_key, "ECDH")
    protocol("0.4.0.127.0.7.2.2.2", "id-TA", R.string.protocol_terminal_auth)
    protocol("0.4.0.127.0.7.2.2.2.1", null, R.string.protocol_terminal_auth, "RSA")
    protocol("0.4.0.127.0.7.2.2.2.1.1", "id-TA-RSA-v1-5-SHA-1", R.string.protocol_terminal_auth, "RSA SHA-1")
    protocol("0.4.0.127.0.7.2.2.2.1.2", "id-TA-RSA-v1-5-SHA-256", R.string.protocol_terminal_auth, "RSA SHA-256")
    protocol("0.4.0.127.0.7.2.2.2.1.3", "id-TA-RSA-PSS-SHA-1", R.string.protocol_terminal_auth, "RSA-PSS SHA-1")
    protocol("0.4.0.127.0.7.2.2.2.1.4", "id-TA-RSA-PSS-SHA-256", R.string.protocol_terminal_auth, "RSA-PSS SHA-256")
    protocol("0.4.0.127.0.7.2.2.2.1.5", "id-TA-RSA-v1-5-SHA-512", R.string.protocol_terminal_auth, "RSA SHA-512")
    protocol("0.4.0.127.0.7.2.2.2.1.6", "id-TA-RSA-PSS-SHA-512", R.string.protocol_terminal_auth, "RSA-PSS SHA-512")
    protocol("0.4.0.127.0.7.2.2.2.2", null, R.string.protocol_terminal_auth, "ECDSA")
    protocol("0.4.0.127.0.7.2.2.2.2.1", "id-TA-ECDSA-SHA-1", R.string.protocol_terminal_auth, "ECDSA SHA-1")
    protocol("0.4.0.127.0.7.2.2.2.2.2", "id-TA-ECDSA-SHA-224", R.string.protocol_terminal_auth, "ECDSA SHA-224")
    protocol("0.4.0.127.0.7.2.2.2.2.3", "id-TA-ECDSA-SHA-256", R.string.protocol_terminal_auth, "ECDSA SHA-256")
    protocol("0.4.0.127.0.7.2.2.2.2.4", "id-TA-ECDSA-SHA-384", R.string.protocol_terminal_auth, "ECDSA SHA-384")
    protocol("0.4.0.127.0.7.2.2.2.2.5", "id-TA-ECDSA-SHA-512", R.string.protocol_terminal_auth, "ECDSA SHA-512")
    protocol("0.4.0.127.0.7.2.2.3.1.1", "id-CA-DH-3DES-CBC-CBC", R.string.protocol_chip_auth, "DH 3DES-CBC-CBC")
    protocol("0.4.0.127.0.7.2.2.3.1.2", "id-CA-DH-AES-CBC-CMAC-128", R.string.protocol_chip_auth, "DH AES-128")
    protocol("0.4.0.127.0.7.2.2.3.1.3", "id-CA-DH-AES-CBC-CMAC-192", R.string.protocol_chip_auth, "DH AES-192")
    protocol("0.4.0.127.0.7.2.2.3.1.4", "id-CA-DH-AES-CBC-CMAC-256", R.string.protocol_chip_auth, "DH AES-256")
    protocol("0.4.0.127.0.7.2.2.3.2.1", "id-CA-ECDH-3DES-CBC-CBC", R.string.protocol_chip_auth, "ECDH 3DES-CBC-CBC")
    protocol("0.4.0.127.0.7.2.2.3.2.2", "id-CA-ECDH-AES-CBC-CMAC-128", R.string.protocol_chip_auth, "ECDH AES-128")
    protocol("0.4.0.127.0.7.2.2.3.2.3", "id-CA-ECDH-AES-CBC-CMAC-192", R.string.protocol_chip_auth, "ECDH AES-192")
    protocol("0.4.0.127.0.7.2.2.3.2.4", "id-CA-ECDH-AES-CBC-CMAC-256", R.string.protocol_chip_auth, "ECDH AES-256")
    protocol("0.4.0.127.0.7.2.2.4.1", "id-PACE-DH-GM", R.string.protocol_pace, "DH-GM")
    protocol("0.4.0.127.0.7.2.2.4.1.1", "id-PACE-DH-GM-3DES-CBC-CBC", R.string.protocol_pace, "DH-GM 3DES-CBC-CBC")
    protocol("0.4.0.127.0.7.2.2.4.1.2", "id-PACE-DH-GM-AES-CBC-CMAC-128", R.string.protocol_pace, "DH-GM AES-128")
    protocol("0.4.0.127.0.7.2.2.4.1.3", "id-PACE-DH-GM-AES-CBC-CMAC-192", R.string.protocol_pace, "DH-GM AES-192")
    protocol("0.4.0.127.0.7.2.2.4.1.4", "id-PACE-DH-GM-AES-CBC-CMAC-256", R.string.protocol_pace, "DH-GM AES-256")
    protocol("0.4.0.127.0.7.2.2.4.2", "id-PACE-ECDH-GM", R.string.protocol_pace, "ECDH-GM")
    protocol("0.4.0.127.0.7.2.2.4.2.1", "id-PACE-ECDH-GM-3DES-CBC-CBC", R.string.protocol_pace, "ECDH-GM 3DES-CBC-CBC")
    protocol("0.4.0.127.0.7.2.2.4.2.2", "id-PACE-ECDH-GM-AES-CBC-CMAC-128", R.string.protocol_pace, "ECDH-GM AES-128")
    protocol("0.4.0.127.0.7.2.2.4.2.3", "id-PACE-ECDH-GM-AES-CBC-CMAC-192", R.string.protocol_pace, "ECDH-GM AES-192")
    protocol("0.4.0.127.0.7.2.2.4.2.4", "id-PACE-ECDH-GM-AES-CBC-CMAC-256", R.string.protocol_pace, "ECDH-GM AES-256")
    protocol("0.4.0.127.0.7.2.2.4.3", "id-PACE-DH-IM", R.string.protocol_pace, "DH-IM")
    protocol("0.4.0.127.0.7.2.2.4.3.1", "id-PACE-DH-IM-3DES-CBC-CBC", R.string.protocol_pace, "DH-IM 3DES-CBC-CBC")
    protocol("0.4.0.127.0.7.2.2.4.3.2", "id-PACE-DH-IM-AES-CBC-CMAC-128", R.string.protocol_pace, "DH-IM AES-128")
    protocol("0.4.0.127.0.7.2.2.4.3.3", "id-PACE-DH-IM-AES-CBC-CMAC-192", R.string.protocol_pace, "DH-IM AES-192")
    protocol("0.4.0.127.0.7.2.2.4.3.4", "id-PACE-DH-IM-AES-CBC-CMAC-256", R.string.protocol_pace, "DH-IM AES-256")
    protocol("0.4.0.127.0.7.2.2.4.4", "id-PACE-ECDH-IM", R.string.protocol_pace, "ECDH-IM")
    protocol("0.4.0.127.0.7.2.2.4.4.1", "id-PACE-ECDH-IM-3DES-CBC-CBC", R.string.protocol_pace, "ECDH-IM 3DES-CBC-CBC")
    protocol("0.4.0.127.0.7.2.2.4.4.2", "id-PACE-ECDH-IM-AES-CBC-CMAC-128", R.string.protocol_pace, "ECDH-IM AES-128")
    protocol("0.4.0.127.0.7.2.2.4.4.3", "id-PACE-ECDH-IM-AES-CBC-CMAC-192", R.string.protocol_pace, "ECDH-IM AES-192")
    protocol("0.4.0.127.0.7.2.2.4.4.4", "id-PACE-ECDH-IM-AES-CBC-CMAC-256", R.string.protocol_pace, "ECDH-IM AES-256")
    protocol("0.4.0.127.0.7.2.2.4.6", "id-PACE-ECDH-CAM", R.string.protocol_pace, "ECDH-CAM")
    protocol("0.4.0.127.0.7.2.2.4.6.2", "id-PACE-ECDH-CAM-AES-CBC-CMAC-128", R.string.protocol_pace, "ECDH-CAM AES-128")
    protocol("0.4.0.127.0.7.2.2.4.6.3", "id-PACE-ECDH-CAM-AES-CBC-CMAC-192", R.string.protocol_pace, "ECDH-CAM AES-192")
    protocol("0.4.0.127.0.7.2.2.4.6.4", "id-PACE-ECDH-CAM-AES-CBC-CMAC-256", R.string.protocol_pace, "ECDH-CAM AES-256")
    protocol("0.4.0.127.0.7.2.2.5.1.1", null, R.string.protocol_restricted_id, "DH SHA-1")
    protocol("0.4.0.127.0.7.2.2.5.1.2", null, R.string.protocol_restricted_id, "DH SHA-256")
    protocol("0.4.0.127.0.7.2.2.5.2.1", null, R.string.protocol_restricted_id, "ECDH SHA-1")
    protocol("0.4.0.127.0.7.2.2.5.2.2", null, R.string.protocol_restricted_id, "ECDH SHA-256")
}

private const val BSI_PROTOCOLS = "0.4.0.127.0.7.2.2."

private fun protocolFamily(oid: String): Protocol? {
    if (!oid.startsWith(BSI_PROTOCOLS)) return null
    return when (oid.removePrefix(BSI_PROTOCOLS).substringBefore('.')) {
        "1" -> Protocol(R.string.protocol_chip_key)
        "2" -> Protocol(R.string.protocol_terminal_auth)
        "3" -> Protocol(R.string.protocol_chip_auth)
        "4" -> Protocol(R.string.protocol_pace)
        "5" -> Protocol(R.string.protocol_restricted_id)
        else -> null
    }
}

internal fun formatSecurityProtocol(oid: String, getString: (Int) -> String): String {
    val protocol = protocols[oid] ?: protocolFamily(oid) ?: return oid
    return buildString {
        append(getString(protocol.family))
        protocol.suite?.let { append(" $it") }
        if (!oid.startsWith("id-")) append(" ($oid)")
    }
}
