// SPDX-License-Identifier: GPL-3.0-or-later

import java.util.Properties
import kotlinx.kover.gradle.plugin.dsl.CoverageUnit
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    // AGP 9 compiles Kotlin itself (built-in Kotlin); the Kotlin version is the
    // one pinned in ../build.gradle.kts.
    id("com.android.application")
    id("org.jetbrains.kotlinx.kover")
}

// One source of truth for the version: ../version.properties (docs/operations/RELEASE.md).
val appVersionName: String = Properties()
    .apply { rootProject.file("version.properties").inputStream().use(::load) }
    .getProperty("versionName")
val appVersionCode: Int = appVersionName.split(".").map(String::toInt).let { (major, minor, patch) ->
    require(minor < 1000 && patch < 1000) { "versionName $appVersionName: minor and patch must be < 1000" }
    // 0.0.0 (unreleased) still needs a positive code to build.
    (major * 1_000_000 + minor * 1_000 + patch).coerceAtLeast(1)
}

// Release signing comes from the environment (GitHub Environment `release` in CI,
// your shell locally). Without it, assembleRelease builds an unsigned APK.
val releaseKeystore: String? = System.getenv("VOX_KEYSTORE_FILE")?.takeIf { it.isNotBlank() }

android {
    namespace = "com.retrobrax.vox"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.retrobrax.vox"
        // UIS7862 head units ship Android 10–13; 29 covers all of them.
        minSdk = 29
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName
        // Head units are ARM. Vosk's native library is ~10 MB per ABI.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("VOX_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("VOX_KEY_ALIAS")
                keyPassword = System.getenv("VOX_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            // The emulator, for development.
            ndk { abiFilters += "x86_64" }
        }
        release {
            // Vosk reaches its native library through JNA reflection; no shrinking.
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        abortOnError = true
        warningsAsErrors = true
        checkReleaseBuilds = true
        // "A newer version exists" is Dependabot's job, not a build failure.
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion", "OldTargetApi")
        // Head units are ARM; no ChromeOS (x86) build on purpose.
        disable += "ChromeOsAbiSupport"
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        allWarningsAsErrors.set(true)
    }
}

// Coverage floor for the pure-Kotlin code the JVM unit tests reach
// (docs/operations/TESTING.md "Coverage"). Floors only go up.
kover {
    reports {
        filters {
            includes {
                packages("com.retrobrax.vox.nlu", "com.retrobrax.vox.lang")
                classes("com.retrobrax.vox.stt.AutoGain*", "com.retrobrax.vox.stt.CaptureStore*")
            }
        }
        variant("debug") {
            verify {
                // Measured 2026-12-02 (AGP 8 and again on AGP 9): lines 100%, branches 82.9%.
                rule {
                    minBound(95, CoverageUnit.LINE)
                    minBound(82, CoverageUnit.BRANCH)
                }
            }
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("androidx.lifecycle:lifecycle-service:2.11.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")

    // Offline speech recognition. Brings JNA (as an AAR) with it.
    implementation("com.alphacephei:vosk-android:0.3.75")

    testImplementation("junit:junit:4.13.2")
}
