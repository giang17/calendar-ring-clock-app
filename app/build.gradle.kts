plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Release signing (.github/workflows/release.yml): only when the key comes in through the
// environment, otherwise release builds stay unsigned. Phone app and watch app must share the key,
// or they cannot find each other in the Data Layer and updates fail.
val releaseKeystore: String? = System.getenv("CRC_KEYSTORE")?.takeIf { it.isNotEmpty() }

android {
    namespace = "org.lcarsng.clock"
    compileSdk {
        // 37.2: die Compose-Bibliotheken ab BOM 2026.11 verlangen mindestens 37.1.
        version = release(37) {
            minorApiLevel = 2
        }
    }

    signingConfigs {
        if (releaseKeystore != null) create("release") {
            storeFile = file(releaseKeystore)
            storePassword = System.getenv("CRC_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("CRC_KEY_ALIAS")
            keyPassword = System.getenv("CRC_KEY_PASSWORD")
        }
    }

    defaultConfig {
        applicationId = "org.lcarsng.clock"
        minSdk = 36
        targetSdk = 37
        // The release workflow sets both (-PversionCode, -PversionName) for all three apps.
        versionCode = (findProperty("versionCode") as String?)?.toInt() ?: 1
        versionName = (findProperty("versionName") as String?) ?: "0.3"
    }

    buildTypes {
        release {
            if (releaseKeystore != null) signingConfig = signingConfigs.getByName("release")
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    lint {
        // False positive: Wear libraries declare androidx.fragment 1.0.0–1.2.4, Gradle resolves
        // 1.5.4 (>= 1.3.0, as registerForActivityResult in MainActivity needs). Blocked assembleRelease.
        disable += "InvalidFragmentVersionForActivityResult"
    }
    useLibrary("wear-sdk")
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    compilerOptions {
        optIn.add("androidx.compose.remote.creation.compose.ExperimentalRemoteCreationComposeApi")
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.wear)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.complications.data.source.ktx)
    implementation(libs.core.ktx)
    implementation(platform(libs.compose.bom))
    implementation(libs.activity.compose)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling)
    implementation(libs.core.splashscreen)
    implementation(libs.ui)
    implementation(libs.ui.graphics)
    implementation(libs.ui.tooling.preview)
    implementation(libs.wear.tooling.preview)
    // Wear Widget „Coming up“ (#93): Glance Wear mit Remote Compose, Alpha.
    implementation(libs.glance.wear)
    implementation(libs.glance.wear.core)
    implementation(libs.remote.core)
    implementation(libs.remote.creation.compose)
    implementation(libs.remote.material3)
    debugImplementation(libs.glance.wear.tooling.preview)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.ui.test.junit4)
    debugImplementation(libs.ui.test.manifest)
    debugImplementation(libs.ui.tooling)
}