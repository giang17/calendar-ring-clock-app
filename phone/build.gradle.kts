// Calendar Ring Clock fürs Handy (giang17/drupal-workspace#94): dieselbe Uhr (clockface), dieselben
// Daten (shared) wie die Uhr am Handgelenk; die Termine liest sie aus dem Kalender des Handys und
// gibt sie an die Uhr (Plan …-handykalender.md).

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "org.lcarsng.clock.phone"
    compileSdk {
        // 37.2: die Compose-Bibliotheken ab BOM 2026.11 verlangen mindestens 37.1.
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        // Dieselbe Kennung wie die Uhr: so finden sich beide später über die Data Layer API
        // (Phase 6 von #94); auf verschiedenen Geräten stören sie sich nicht.
        applicationId = "org.lcarsng.clock"
        // Android 16: Live Updates (Phase 4) gibt es erst ab hier; das Handy des Users hat 16.
        minSdk = 36
        targetSdk = 37
        versionCode = 1
        versionName = "0.1"
    }

    buildTypes {
        release {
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
    debugImplementation(libs.ui.tooling)
}
