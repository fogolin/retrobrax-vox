// SPDX-License-Identifier: GPL-3.0-or-later

// Toolchain versions are pinned and upgraded together, on purpose
// (CLAUDE.md "Rules"; Dependabot groups them as `android-toolchain`).
plugins {
    id("com.android.application") version "8.13.0" apply false
    id("org.jetbrains.kotlin.android") version "2.4.21" apply false
    id("org.jetbrains.kotlinx.kover") version "0.9.11" apply false
}
