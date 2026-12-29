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
package com.moraxyc.passportreader.result

import android.content.Intent
import com.moraxyc.passportreader.scan.Portrait
import com.moraxyc.passportreader.scan.ScanState
import com.moraxyc.passportreader.trust.Authentication

internal fun formatMrzName(identifier: String): String =
    identifier.split('<', ' ').filter { it.isNotBlank() }.joinToString(" ")

internal fun ScanState.Complete.toResultIntent(): Intent {
    val mrz = passport.mrz
    return Intent().apply {
        putExtra("firstName", formatMrzName(mrz.secondaryIdentifier))
        putExtra("lastName", formatMrzName(mrz.primaryIdentifier))
        putExtra("gender", mrz.gender.toString())
        putExtra("state", mrz.issuingState)
        putExtra("nationality", mrz.nationality)
        putExtra("passiveAuth", authentication.status.wireValue)
        putExtra("revocation", authentication.crl.status.name)
        putExtra("chipAuth", passport.files.chipAuth.wireValue)
        when (val photo = portrait) {
            is Portrait.Preview -> putExtra("photo", photo.bitmap)
            is Portrait.Encoded -> putExtra("photoBase64", photo.base64)
            null -> Unit
        }
    }
}

private val Authentication.wireValue: String get() = when (this) {
    Authentication.PASS -> "Pass"
    Authentication.FAILED -> "Failed"
    Authentication.UNKNOWN -> "Unknown"
    Authentication.UNSUPPORTED -> "Not supported"
}
