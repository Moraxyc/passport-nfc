package com.moraxyc.passportreader.chip

import android.nfc.tech.IsoDep
import android.util.Log
import com.moraxyc.passportreader.trust.Authentication
import net.sf.scuba.smartcards.CardService
import org.jmrtd.BACKeySpec
import org.jmrtd.PassportService
import org.jmrtd.lds.CardAccessFile
import org.jmrtd.lds.LDSFileUtil
import org.jmrtd.lds.PACEInfo
import org.jmrtd.lds.SODFile
import org.jmrtd.lds.icao.COMFile
import org.jmrtd.lds.icao.DG14File
import org.jmrtd.protocol.ReadBinaryAPDUSender

internal class ChipFiles(
    val accessProtocol: String?,
    val chipAuth: Authentication,
    val groups: Map<Int, ByteArray>,
    val directory: COMFile?,
    val sodBytes: ByteArray,
    val sod: SODFile?,
) {
    val advertised = dataGroups(directory, sod)
}

internal fun dataGroups(directory: COMFile?, sod: SODFile?): Set<Int> {
    val tags = directory?.tagList ?: intArrayOf()
    val listed = tags.asIterable().mapNotNull { tag ->
        try {
            LDSFileUtil.lookupDataGroupNumberByTag(tag)
        } catch (_: NumberFormatException) {
            null
        }
    }
    return (listed + sod?.dataGroupHashes.orEmpty().keys + listOf(1, 2)).filter { it in 1..16 }.toSortedSet()
}

// Fingerprints and iris records require terminal authorization.
internal fun isRestricted(number: Int) = number == 3 || number == 4

internal object ChipReader {
    private const val TAG = "ChipReader"

    fun read(isoDep: IsoDep, key: BACKeySpec, detailed: Boolean): ChipFiles {
        isoDep.timeout = 10000
        val service = PassportService(
            CardService.getInstance(isoDep),
            PassportService.NORMAL_MAX_TRANCEIVE_LENGTH,
            PassportService.DEFAULT_MAX_BLOCKSIZE,
            false,
            true,
        )
        try {
            service.open()
            val protocol = openSession(service, key)
            val groups = mutableMapOf(
                1 to service.getInputStream(PassportService.EF_DG1).readBytes(),
                2 to service.getInputStream(PassportService.EF_DG2).readBytes(),
            )
            // EF.SOD must round-trip byte for byte, including the original TLV header.
            val bytes = service.getInputStream(PassportService.EF_SOD).readBytes()
            val sod = try {
                SODFile(bytes.inputStream()).also { it.dataGroupHashes }
            } catch (e: Exception) {
                Log.w(TAG, "Cannot parse EF.SOD", e)
                null
            }
            val directory = if (detailed) try {
                COMFile(service.getInputStream(PassportService.EF_COM))
            } catch (e: Exception) {
                Log.w(TAG, "Cannot read EF.COM", e)
                null
            } else null
            val advertised = dataGroups(directory, sod)
            for (number in advertised) {
                if (number in groups || isRestricted(number) || (!detailed && number != 14)) continue
                try {
                    val fid = LDSFileUtil.lookupFIDByDataGroupNumber(number)
                    groups[number] = service.getInputStream(fid).readBytes()
                } catch (e: Exception) {
                    Log.w(TAG, "Cannot read DG$number", e)
                    if (!isoDep.isConnected) break
                }
            }
            val chipAuth = when {
                14 in groups -> authenticateChip(service, groups.getValue(14))
                14 in advertised -> Authentication.FAILED
                sod == null -> Authentication.UNKNOWN
                else -> Authentication.UNSUPPORTED
            }
            return ChipFiles(protocol, chipAuth, groups, directory, bytes, sod)
        } finally {
            service.close()
        }
    }

    private fun openSession(service: PassportService, key: BACKeySpec): String? {
        var paceSucceeded = false
        try {
            val access = CardAccessFile(service.getInputStream(PassportService.EF_CARD_ACCESS))
            val pace = access.securityInfos.filterIsInstance<PACEInfo>().firstOrNull()
            if (pace != null) {
                service.doPACE(key, pace.objectIdentifier, PACEInfo.toParameterSpec(pace.parameterId), null)
                paceSucceeded = true
            }
        } catch (e: Exception) {
            Log.w(TAG, "PACE unavailable", e)
        }
        service.sendSelectApplet(paceSucceeded)
        if (paceSucceeded) return "PACE"
        return try {
            service.getInputStream(PassportService.EF_COM).read()
            null
        } catch (_: Exception) {
            service.doBAC(key)
            "BAC"
        }
    }

    private fun authenticateChip(service: PassportService, encoded: ByteArray): Authentication {
        return try {
            val infos = DG14File(encoded.inputStream()).securityInfos
            val (key, protocol) = selectChipAuthentication(infos) ?: return Authentication.UNSUPPORTED
            service.doEACCA(key.keyId, protocol, key.objectIdentifier, key.subjectPublicKey)
            // Confirm the new secure channel with a fresh, MAC-checked response.
            ReadBinaryAPDUSender(service).sendSelectFile(service.wrapper, PassportService.EF_DG1)
            Authentication.PASS
        } catch (e: Exception) {
            Log.w(TAG, "Chip authentication failed", e)
            Authentication.FAILED
        }
    }
}
