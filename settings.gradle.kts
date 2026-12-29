/*
 * SPDX-FileCopyrightText: 2025 Andrew Gunnerson
 * SPDX-FileCopyrightText: 2026 B-assistant contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

pluginManagement {
    repositories {
        gradlePluginPortal()
        google()
        mavenCentral()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "B-assistant"
include(":app")
