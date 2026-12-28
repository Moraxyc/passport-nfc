/*
 * Copyright 2016 - 2022 Anton Tananaev (anton.tananaev@gmail.com)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.tananaev.passportreader

import android.app.Application
import android.graphics.Bitmap
import android.nfc.tech.IsoDep
import android.util.Base64
import android.util.Log
import androidx.annotation.StringRes
import androidx.core.graphics.scale
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.sf.scuba.smartcards.CardService
import org.jmrtd.BACKeySpec
import org.jmrtd.PassportService
import org.jmrtd.lds.CardAccessFile
import org.jmrtd.lds.PACEInfo
import org.jmrtd.lds.SODFile
import org.jmrtd.lds.icao.DG14File
import org.jmrtd.lds.icao.DG1File
import org.jmrtd.lds.icao.DG2File
import org.jmrtd.lds.icao.MRZInfo
import org.jmrtd.protocol.ReadBinaryAPDUSender
import java.io.DataInputStream

internal enum class Authentication(val wireValue: String, @get:StringRes val label: Int) {
    PASS("Pass", R.string.pass),
    FAILED("Failed", R.string.failed),
    UNKNOWN("Unknown", R.string.unknown),
    UNSUPPORTED("Not supported", R.string.unsupported),
}

internal sealed interface ScanState {
    data object Idle : ScanState
    data object Reading : ScanState
    data object Verifying : ScanState
    data object Failed : ScanState
    class Complete(
        val mrz: MRZInfo,
        val chipAuth: Authentication,
        val revocation: Revocation,
        val photo: Bitmap?,
        val photoBase64: String?,
    ) : ScanState {
        val passiveAuth get() = when (revocation) {
            Revocation.NOT_REVOKED -> Authentication.PASS
            Revocation.UNKNOWN -> Authentication.UNKNOWN
            Revocation.NOT_CHECKED, Revocation.REVOKED -> Authentication.FAILED
        }
    }
}

internal class ScanViewModel(application: Application) : AndroidViewModel(application) {
    private val mutableState = MutableLiveData<ScanState>(ScanState.Idle)
    val state: LiveData<ScanState> = mutableState

    fun reset() {
        mutableState.value = ScanState.Idle
    }

    fun scan(isoDep: IsoDep, key: BACKeySpec, encodePhoto: Boolean) {
        if (state.value != ScanState.Idle) return
        mutableState.value = ScanState.Reading
        viewModelScope.launch {
            try {
                val passport = withContext(Dispatchers.IO) { readChip(isoDep, key) }
                mutableState.value = ScanState.Verifying
                mutableState.value = withContext(Dispatchers.IO) { verify(passport, encodePhoto) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Passport read failed", e)
                mutableState.value = ScanState.Failed
            }
        }
    }

    private class Passport(
        val groups: Map<Int, ByteArray>,
        val sod: SODFile,
        val chipAuth: Authentication,
    )

    private fun readChip(isoDep: IsoDep, key: BACKeySpec): Passport {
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
            openSession(service, key)
            val groups = mutableMapOf(
                1 to service.getInputStream(PassportService.EF_DG1).readBytes(),
                2 to service.getInputStream(PassportService.EF_DG2).readBytes(),
            )
            val sod = SODFile(service.getInputStream(PassportService.EF_SOD))
            val chipAuth = if (14 in sod.dataGroupHashes) {
                authenticateChip(service, groups)
            } else {
                Authentication.UNSUPPORTED
            }
            return Passport(groups, sod, chipAuth)
        } finally {
            service.close()
        }
    }

    private fun openSession(service: PassportService, key: BACKeySpec) {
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
        if (!paceSucceeded) {
            try {
                service.getInputStream(PassportService.EF_COM).read()
            } catch (_: Exception) {
                service.doBAC(key)
            }
        }
    }

    private fun authenticateChip(service: PassportService, groups: MutableMap<Int, ByteArray>): Authentication {
        return try {
            val encoded = service.getInputStream(PassportService.EF_DG14).readBytes()
            groups[14] = encoded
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

    private fun verify(passport: Passport, encodePhoto: Boolean): ScanState.Complete {
        val mrz = DG1File(passport.groups.getValue(1).inputStream()).mrzInfo
        val portraits = DG2File(passport.groups.getValue(2).inputStream()).faceInfos
        val face = portraits.firstNotNullOfOrNull { it.faceImageInfos.firstOrNull() }
        val bytes = face?.let { image ->
            ByteArray(image.imageLength).also { DataInputStream(image.imageInputStream).readFully(it) }
        }
        val app = getApplication<MainApplication>()
        val revocation = try {
            val verification = app.trust.verify(passport.sod, passport.groups)
            val signer = verification.signer
            if (verification.authenticated && signer != null) {
                app.revocationChecker.check(signer, app.trust.issuers(signer)).status
            } else Revocation.NOT_CHECKED
        } catch (e: Exception) {
            Log.w(TAG, "Passive authentication failed", e)
            Revocation.NOT_CHECKED
        }
        val photo = if (!encodePhoto && bytes != null) {
            ImageUtil.decodeImage(face.mimeType, bytes.inputStream())?.let { bitmap ->
                bitmap.scale((bitmap.width * (PHOTO_HEIGHT.toDouble() / bitmap.height)).toInt(), PHOTO_HEIGHT)
            }
        } else null
        val base64 = if (encodePhoto && bytes != null) Base64.encodeToString(bytes, Base64.DEFAULT) else null
        return ScanState.Complete(mrz, passport.chipAuth, revocation, photo, base64)
    }

    companion object {
        private const val TAG = "ScanViewModel"
        private const val PHOTO_HEIGHT = 320
    }
}
