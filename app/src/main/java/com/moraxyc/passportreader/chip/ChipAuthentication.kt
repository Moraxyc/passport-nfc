package com.moraxyc.passportreader.chip

import org.jmrtd.lds.ChipAuthenticationInfo
import org.jmrtd.lds.ChipAuthenticationPublicKeyInfo
import org.jmrtd.lds.SecurityInfo

internal data class ChipAuthentication(val key: ChipAuthenticationPublicKeyInfo, val protocol: String)

internal fun selectChipAuthentication(infos: Collection<SecurityInfo>): ChipAuthentication? {
    val keys = infos.filterIsInstance<ChipAuthenticationPublicKeyInfo>()
    val protocols = infos.filterIsInstance<ChipAuthenticationInfo>()
    if (protocols.isEmpty()) {
        // JMRTD 0.7.18 rejects a null OID before reaching its legacy CA v1 inference.
        val key = keys.singleOrNull() ?: return null
        val protocol = when (key.objectIdentifier) {
            SecurityInfo.ID_PK_ECDH -> SecurityInfo.ID_CA_ECDH_3DES_CBC_CBC
            SecurityInfo.ID_PK_DH -> SecurityInfo.ID_CA_DH_3DES_CBC_CBC
            else -> return null
        }
        return ChipAuthentication(key, protocol)
    }
    return protocols.filter { it.version == ChipAuthenticationInfo.VERSION_1 }.mapNotNull { info ->
        val protocol = info.objectIdentifier
        val keyType = when (ChipAuthenticationInfo.toKeyAgreementAlgorithm(protocol)) {
            "ECDH" -> SecurityInfo.ID_PK_ECDH
            "DH" -> SecurityInfo.ID_PK_DH
            else -> return@mapNotNull null
        }
        val key = keys.singleOrNull { it.keyId == info.keyId && it.objectIdentifier == keyType }
        key?.let { ChipAuthentication(it, protocol) }
    }.maxWithOrNull(compareBy({ ChipAuthenticationInfo.toKeyLength(it.protocol) },
        { ChipAuthenticationInfo.toCipherAlgorithm(it.protocol) == "AES" }))
}
