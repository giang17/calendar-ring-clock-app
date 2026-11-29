// Kern der Uhr (Regel 14 des Drupal-Workspace): Geometrie und Zeichnung, weiß nichts von
// Kalendern, Fahrplänen und Netz. Port von lcars_site/js/clock.js (Web-Uhr, #79).
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "org.lcarsng.clock.face"
    compileSdk {
        // 37.2: die Compose-Bibliotheken ab BOM 2026.11 verlangen mindestens 37.1.
        version = release(37) {
            minorApiLevel = 2
        }
    }
    defaultConfig {
        minSdk = 36
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.ui)
    implementation(libs.ui.graphics)
    implementation(libs.ui.text)
    implementation(libs.foundation)
    implementation(libs.ui.tooling.preview)
    debugImplementation(libs.ui.tooling)
    testImplementation(libs.junit)
}
