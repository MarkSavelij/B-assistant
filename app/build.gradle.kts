/*
 * SPDX-FileCopyrightText: 2022-2026 Andrew Gunnerson
 * SPDX-FileCopyrightText: 2026 B-assistant contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

val pinnedVersionCode = 1
val pinnedVersionName = "1.0.0"

val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.isFile) {
        keystorePropsFile.inputStream().use { load(it) }
    }
}

fun signingProp(envKey: String, propKey: String): String? =
    System.getenv(envKey)?.takeIf { it.isNotBlank() }
        ?: keystoreProps.getProperty(propKey)?.takeIf { it.isNotBlank() }

val releaseStoreFilePath = signingProp("SIGNING_STORE_FILE", "storeFile")
val releaseStorePassword = signingProp("SIGNING_STORE_PASSWORD", "storePassword")
val releaseKeyAlias = signingProp("SIGNING_KEY_ALIAS", "keyAlias")
val releaseKeyPassword = signingProp("SIGNING_KEY_PASSWORD", "keyPassword")

val releaseStoreFile = releaseStoreFilePath?.let { rootProject.file(it) }
val hasReleaseSigning = releaseStoreFile != null
    && releaseStoreFile.isFile
    && releaseStorePassword != null
    && releaseKeyAlias != null
    && releaseKeyPassword != null

android {
    namespace = "com.bassistant.app"

    compileSdk = 37
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "com.bassistant.app"
        minSdk = 30
        targetSdk = 37
        versionCode = pinnedVersionCode
        versionName = pinnedVersionName

        base.archivesName.set("B-assistant-$pinnedVersionName")
    }
    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }
    buildTypes {
        getByName("debug") {
            applicationIdSuffix = ".debug"
        }

        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")

            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
    compileOptions {
        sourceCompatibility(JavaVersion.VERSION_21)
        targetCompatibility(JavaVersion.VERSION_21)
    }
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}
