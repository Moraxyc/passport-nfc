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

import android.nfc.TagLostException
import com.moraxyc.passportreader.chip.PassportData
import com.moraxyc.passportreader.trust.PassiveAuthentication
import net.sf.scuba.smartcards.CardServiceException
import org.jmrtd.AccessDeniedException

internal enum class ScanError { AUTH_FAILED, TAG_LOST, READ_FAILED }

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
        val authentication: PassiveAuthentication,
        val portrait: Portrait?,
    ) : ScanState
}
