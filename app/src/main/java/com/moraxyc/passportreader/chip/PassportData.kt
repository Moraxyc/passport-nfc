package com.moraxyc.passportreader.chip

import android.util.Log
import org.jmrtd.lds.icao.DG11File
import org.jmrtd.lds.icao.DG12File
import org.jmrtd.lds.icao.DG14File
import org.jmrtd.lds.icao.DG15File
import org.jmrtd.lds.icao.DG1File
import org.jmrtd.lds.icao.DG2File
import org.jmrtd.lds.icao.DG5File
import org.jmrtd.lds.icao.DG6File
import org.jmrtd.lds.icao.DG7File
import java.io.InputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

internal fun parseChipDate(value: String?): LocalDate? = try {
    value?.let { LocalDate.parse(it, DateTimeFormatter.BASIC_ISO_DATE) }
} catch (_: DateTimeParseException) {
    null
}

// The MRZ has only two year digits. Use a full date only if it agrees with the chip.
internal fun resolveDate(mrz: String, full: LocalDate?): LocalDate? =
    full?.takeIf { it.format(DateTimeFormatter.BASIC_ISO_DATE).drop(2) == mrz }

internal class PassportData(val files: ChipFiles, birth: LocalDate, expiry: LocalDate) {
    private fun <T> read(number: Int, parse: (InputStream) -> T): T? {
        val data = files.groups[number] ?: return null
        return try {
            parse(data.inputStream())
        } catch (e: Exception) {
            Log.w("PassportData", "Cannot display DG$number", e)
            null
        }
    }

    val mrz = DG1File(files.groups.getValue(1).inputStream()).mrzInfo
    val personal = read(11, ::DG11File)
    val document = read(12, ::DG12File)
    val protocols = read(14) { DG14File(it).securityInfos.map { info -> info.protocolOIDString } }
    val activeKey = read(15) { DG15File(it).publicKey }
    val birthDate = resolveDate(mrz.dateOfBirth, parseChipDate(personal?.fullDateOfBirth) ?: birth)
    val expiryDate = resolveDate(mrz.dateOfExpiry, expiry)
    val issueDate = parseChipDate(document?.dateOfIssue)
    val images = buildList {
        read(2) { input ->
            DG2File(input).faceInfos.flatMap { face -> face.faceImageInfos.map { ChipImage(2, it) } }
        }?.let { addAll(it) }
        read(5) { input -> DG5File(input).images.map { ChipImage(5, it) } }?.let { addAll(it) }
        read(6) { input -> DG6File(input).images.map { ChipImage(6, it) } }?.let { addAll(it) }
        read(7) { input -> DG7File(input).images.map { ChipImage(7, it) } }?.let { addAll(it) }
        personal?.proofOfCitizenship?.let { add(ChipImage(11, it)) }
        document?.imageOfFront?.let { add(ChipImage(12, it)) }
        document?.imageOfRear?.let { add(ChipImage(12, it)) }
    }
}
