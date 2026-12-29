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
import com.google.android.material.color.DynamicColors
import com.moraxyc.passportreader.trust.PassportVerifier
import com.moraxyc.passportreader.trust.passportProvider
import java.security.Security

class MainApplication : Application() {
    internal val verifier = PassportVerifier { assets.open("masterList") }

    override fun onCreate() {
        super.onCreate()
        DynamicColors.applyToActivitiesIfAvailable(this)
        Security.insertProviderAt(passportProvider, 1)
    }
}
