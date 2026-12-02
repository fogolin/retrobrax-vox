// SPDX-License-Identifier: GPL-3.0-or-later

// Toolchain versions are pinned and upgraded together, on purpose
// (CLAUDE.md "Rules"; Dependabot groups them as `android-toolchain`).
// AGP 9 compiles Kotlin itself ("built-in Kotlin") and must not get the
// kotlin-android plugin applied; declaring it here, never applied, is what
// sets the Kotlin version AGP uses (AGP 9.5.3 alone would bring 2.2.10).
plugins {
    id("com.android.application") version "9.5.3" apply false
    id("org.jetbrains.kotlin.android") version "2.4.21" apply false
    id("org.jetbrains.kotlinx.kover") version "0.9.11" apply false
}
