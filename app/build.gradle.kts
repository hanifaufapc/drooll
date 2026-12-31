// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

import java.util.Properties

// Kotlin dikompilasi oleh dukungan bawaan AGP 9, jadi plugin kotlin-android tidak diperlukan.
plugins {
    alias(libs.plugins.android.application)
}

/**
 * Kredensial keystore rilis: keystore.properties di root (tidak masuk Git), atau environment variable
 * untuk mesin CI. Null bila keduanya tidak ada; build rilis lalu menghasilkan APK tanpa tanda tangan.
 */
val keystoreProperties = Properties().apply {
    rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use(::load)
}
fun signingValue(property: String, variable: String): String? =
    keystoreProperties.getProperty(property) ?: providers.environmentVariable(variable).orNull

val releaseKeystore = signingValue("storeFile", "DROOLL_KEYSTORE_FILE")

android {
    namespace = "app.drooll"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        applicationId = "app.drooll"
        minSdk = 26
        targetSdk = 36
        versionCode = 8 // Selalu naik, juga saat namanya diubah: Android menolak pembaruan yang nomornya turun.
        versionName = "1.0"
    }

    signingConfigs {
        if (releaseKeystore != null) create("release") {
            storeFile = rootProject.file(releaseKeystore)
            storePassword = signingValue("storePassword", "DROOLL_KEYSTORE_PASSWORD")
            keyAlias = signingValue("keyAlias", "DROOLL_KEY_ALIAS")
            keyPassword = signingValue("keyPassword", "DROOLL_KEY_PASSWORD")
        }
    }

    buildTypes {
        // -PidSuffix=.uji memasang build berdampingan dengan aplikasi asli, untuk pengujian.
        configureEach { applicationIdSuffix = providers.gradleProperty("idSuffix").orNull }
        release {
            isMinifyEnabled = true
            vcsInfo.include = false
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    androidResources {
        localeFilters += listOf("en", "in")
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(libs.androidx.activity)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core)
    implementation(libs.androidx.webkit)
    testImplementation(libs.junit)
}
