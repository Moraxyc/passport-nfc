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
package com.moraxyc.passportreader

import android.app.Application
import android.graphics.Bitmap
import android.nfc.TagLostException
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.sf.scuba.smartcards.CardServiceException
import org.jmrtd.AccessDeniedException
import org.jmrtd.BACKeySpec
import java.time.LocalDate

internal enum class Authentication(val wireValue: String, @get:StringRes val label: Int) {
    PASS("Pass", R.string.pass),
    FAILED("Failed", R.string.failed),
    UNKNOWN("Unknown", R.string.unknown),
    UNSUPPORTED("Not supported", R.string.unsupported),
}

internal enum class ScanError(@get:StringRes val message: Int) {
    AUTH_FAILED(R.string.error_auth),
    TAG_LOST(R.string.error_tag_lost),
    READ_FAILED(R.string.error_read),
}

internal fun classifyScanError(error: Throwable): ScanError {
    for (cause in generateSequence(error) { it.cause }) {
        when (cause) {
            is AccessDeniedException -> return ScanError.AUTH_FAILED
            is TagLostException -> return ScanError.TAG_LOST
            is CardServiceException -> {
                if (cause.sw == 0x6984 || cause.sw == 0x6300) {
                    return ScanError.AUTH_FAILED
                }
            }
        }
    }
    return ScanError.READ_FAILED
}

internal sealed interface ScanState {
    data object Idle : ScanState
    data object Reading : ScanState
    data object Verifying : ScanState
    data class Failed(val error: ScanError) : ScanState
    class Complete(
        val passport: PassportData,
        val verification: Verification?,
        val crl: CrlResult,
        val photo: Bitmap?,
        val photoBase64: String?,
    ) : ScanState {
        val passiveAuth get() = when (crl.status) {
            Revocation.NOT_REVOKED -> Authentication.PASS
            Revocation.UNKNOWN -> Authentication.UNKNOWN
            Revocation.NOT_CHECKED, Revocation.REVOKED -> Authentication.FAILED
        }
    }
}

internal class ScanViewModel(application: Application) : AndroidViewModel(application) {
    private val mutableState = MutableLiveData<ScanState>(ScanState.Idle)
    val state: LiveData<ScanState> = mutableState
    private var scanJob: Job? = null

    fun reset() {
        scanJob?.cancel()
        scanJob = null
        mutableState.value = ScanState.Idle
    }

    fun scan(
        isoDep: IsoDep,
        key: BACKeySpec,
        birth: LocalDate,
        expiry: LocalDate,
        detailed: Boolean,
        encodePhoto: Boolean,
    ) {
        if (state.value != ScanState.Idle) return
        mutableState.value = ScanState.Reading
        scanJob = viewModelScope.launch {
            try {
                val files = withContext(Dispatchers.IO) { ChipReader.read(isoDep, key, detailed) }
                ensureActive()
                mutableState.value = ScanState.Verifying
                val complete = withContext(Dispatchers.IO) {
                    verify(PassportData(files, birth, expiry), encodePhoto)
                }
                ensureActive()
                mutableState.value = complete
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isActive) return@launch
                Log.w(TAG, "Passport read failed", e)
                mutableState.value = ScanState.Failed(classifyScanError(e))
            } finally {
                if (scanJob === coroutineContext[Job]) {
                    scanJob = null
                }
            }
        }
    }

    private fun verify(passport: PassportData, encodePhoto: Boolean): ScanState.Complete {
        val app = getApplication<MainApplication>()
        val files = passport.files
        val verification = try {
            files.sod?.let { app.trust.verify(it, files.groups) }
        } catch (e: Exception) {
            Log.w(TAG, "Passive authentication failed", e)
            null
        }
        val crl = if (verification?.authenticated == true && verification.signer != null) {
            val signer = verification.signer
            app.revocationChecker.check(signer, app.trust.issuers(signer))
        } else CrlResult(Revocation.NOT_CHECKED)
        val portrait = passport.images.firstOrNull { it.group == 2 || it.group == 5 }
        val photo = if (encodePhoto) null else portrait?.decode(PHOTO_HEIGHT)?.let { bitmap ->
            val scale = PHOTO_HEIGHT.toDouble() / maxOf(bitmap.width, bitmap.height)
            bitmap.scale((bitmap.width * scale).toInt().coerceAtLeast(1), (bitmap.height * scale).toInt().coerceAtLeast(1))
        }
        val base64 = if (encodePhoto && portrait != null) Base64.encodeToString(portrait.data, Base64.DEFAULT) else null
        return ScanState.Complete(passport, verification, crl, photo, base64)
    }

    companion object {
        private const val TAG = "ScanViewModel"
        private const val PHOTO_HEIGHT = 320
    }
}
