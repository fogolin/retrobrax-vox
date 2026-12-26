// SPDX-License-Identifier: GPL-3.0-or-later

import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Vox Bench: times speech recognizers on the head unit and shows what each one understands
// (docs/operations/TESTING.md "On the head unit"). A tool for the owner's visits to the car: never
// released, and only part of the build once scripts/bench.sh has fetched libs/sherpa-onnx.aar
// (settings.gradle.kts), so CI doesn't build it.
plugins {
    id("com.android.application")
}

android {
    namespace = "com.retrobrax.vox.bench"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.retrobrax.vox.bench"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "1"
        // The unit, and the emulator.
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }

    // The app's own rules, language packs and gain, so the bench judges as Vox does.
    sourceSets["main"].kotlin.directories += listOf("nlu", "lang", "stt").map { "../app/src/main/java/com/retrobrax/vox/$it" }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        abortOnError = true
        warningsAsErrors = true
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion", "OldTargetApi")
        disable += "ChromeOsAbiSupport"
        // A tool on the owner's own unit: no launcher icon, no backup rules.
        disable += setOf("MissingApplicationIcon", "DataExtractionRules")
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        allWarningsAsErrors.set(true)
    }
}

dependencies {
    implementation(files("libs/sherpa-onnx.aar"))
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("com.alphacephei:vosk-android:0.3.75")
}
