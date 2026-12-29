plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.moraxyc.passportreader"
    compileSdk = 37

    buildFeatures {
        viewBinding = true
    }

    defaultConfig {
        applicationId = "com.moraxyc.passportreader"
        minSdk = 23
        targetSdk = 37
        versionCode = 24
        versionName = "3.5"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    flavorDimensions += "ocr"
    productFlavors {
        create("bundled") {
            dimension = "ocr"
        }
        create("gms") {
            dimension = "ocr"
            minSdk = 24
        }
    }

    signingConfigs {
        create("release") {
            val storePath = System.getenv("KEYSTORE_FILE")
            if (storePath != null) {
                storeFile = file(storePath)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    sourceSets {
        getByName("test").kotlin.directories.add("src/sharedTest/java")
    }

    if (providers.gradleProperty("readmeScreenshots").isPresent) {
        buildTypes.create("screenshots") {
            initWith(buildTypes.getByName("debug"))
            applicationIdSuffix = ".screenshots"
        }
        testBuildType = "screenshots"
        sourceSets.getByName("androidTestScreenshots").kotlin.directories.add("src/sharedTest/java")
    }

    buildTypes {
        getByName("release") {
            if (System.getenv("KEYSTORE_FILE") != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = false
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
        resources {
            excludes += listOf("META-INF/LICENSE", "META-INF/NOTICE")
        }
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.core)
    implementation(libs.jp2)
    implementation(libs.material)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.androidx.exifinterface)
    "bundledImplementation"(libs.mlkit.text.recognition)
    "gmsImplementation"(libs.play.services.mlkit.text.recognition)
    "gmsImplementation"(libs.play.services.base)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.livedata.core)
    implementation(libs.jmrtd)
    implementation(libs.scuba.sc.android)
    implementation(libs.spongycastle.prov)
    implementation(libs.jnbis)
    implementation(libs.bcpkix.jdk15on) // do not update
}
