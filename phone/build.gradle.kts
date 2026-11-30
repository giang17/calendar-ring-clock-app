// Calendar Ring Clock fürs Handy (giang17/drupal-workspace#94): dieselbe Uhr (clockface), dieselben
// Daten (shared) wie die Uhr am Handgelenk; die Termine liest sie aus dem Kalender des Handys und
// gibt sie an die Uhr (Plan …-handykalender.md).

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Release signing (.github/workflows/release.yml): only when the key comes in through the
// environment, otherwise release builds stay unsigned. Phone app and watch app must share the key,
// or they cannot find each other in the Data Layer and updates fail.
val releaseKeystore: String? = System.getenv("CRC_KEYSTORE")?.takeIf { it.isNotEmpty() }

android {
    namespace = "org.lcarsng.clock.phone"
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
        // Dieselbe Kennung wie die Uhr: so finden sich beide später über die Data Layer API
        // (Phase 6 von #94); auf verschiedenen Geräten stören sie sich nicht.
        applicationId = "org.lcarsng.clock"
        // Android 16: Live Updates (Phase 4) gibt es erst ab hier; das Handy des Users hat 16.
        minSdk = 36
        targetSdk = 37
        // The release workflow sets both (-PversionCode, -PversionName) for all three apps.
        versionCode = (findProperty("versionCode") as String?)?.toInt() ?: 1
        versionName = (findProperty("versionName") as String?) ?: "0.1"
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
    lint {
        // False positive as in app: MainActivity is a ComponentActivity, not a FragmentActivity, so the
        // old androidx.fragment (1.1.0, via Play services) is not involved in registerForActivityResult.
        // Blocked the release build (lintVitalRelease) of v0.5.
        disable += "InvalidFragmentVersionForActivityResult"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.core.ktx)
    implementation(libs.lifecycle.runtime.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.activity.compose)
    implementation(libs.foundation)
    implementation(libs.material3)
    implementation(libs.ui)
    implementation(libs.ui.graphics)
    implementation(libs.ui.tooling.preview)
    // Widget auf dem Startbildschirm (#3); WorkManager kommt über shared.
    implementation(libs.glance.appwidget)
    debugImplementation(libs.ui.tooling)
}
