// SPDX-License-Identifier: GPL-3.0-or-later

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "retrobrax-vox"
include(":app")

// The speech bench, only on a machine that has fetched its library (scripts/bench.sh fetch).
if (file("bench/libs/sherpa-onnx.aar").exists()) include(":bench")
