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
package com.moraxyc.passportreader.scan

import android.app.Application
import android.nfc.tech.IsoDep
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.moraxyc.passportreader.MainApplication
import com.moraxyc.passportreader.chip.ChipReader
import com.moraxyc.passportreader.chip.PassportData
import com.moraxyc.passportreader.mrz.MrzAccessKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jmrtd.BACKey
import java.time.format.DateTimeFormatter

internal enum class ScanMode { LOCAL, CALLER_BITMAP, CALLER_BASE64 }

internal fun MrzAccessKey.toBacKey(): BACKey {
    val format = DateTimeFormatter.BASIC_ISO_DATE
    return BACKey(documentNumber, dateOfBirth.format(format).drop(2), dateOfExpiry.format(format).drop(2))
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

    fun scan(isoDep: IsoDep, key: MrzAccessKey, mode: ScanMode) {
        if (state.value != ScanState.Idle) return
        mutableState.value = ScanState.Reading
        scanJob = viewModelScope.launch {
            try {
                val files = withContext(Dispatchers.IO) {
                    ChipReader.read(isoDep, key.toBacKey(), detailed = mode == ScanMode.LOCAL)
                }
                ensureActive()
                mutableState.value = ScanState.Verifying
                val complete = withContext(Dispatchers.IO) {
                    val passport = PassportData(files, key.dateOfBirth, key.dateOfExpiry)
                    val authentication = getApplication<MainApplication>().verifier.verify(files.sod, files.groups)
                    ScanState.Complete(passport, authentication, preparePortrait(passport.images, mode == ScanMode.CALLER_BASE64))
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

    companion object {
        private const val TAG = "ScanViewModel"
    }
}
