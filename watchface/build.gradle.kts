// Zifferblatt der Calendar Ring Clock im Watch Face Format (Phase 5, giang17/drupal-workspace#93):
// eine APK ohne Code, nur Ressourcen. Das XML erzeugt watchface/tools/watchface.py aus den Maßen
// des Kerns (clockface). Daten (die Bahnen) kommen als Komplikationen aus der App (Modul app).
plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "org.lcarsng.clock.watchface"
    // Ohne Unter-SDK (37.2 legt Stub-Klassen in die APK); das Zifferblatt braucht keine API.
    compileSdk {
        version = release(36)
    }

    defaultConfig {
        applicationId = "org.lcarsng.clock.watchface"
        // WFF 4 verlangt Wear OS 6 (API 36), wie die App.
        minSdk = 36
        targetSdk = 37
        versionCode = 1
        versionName = "0.1"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    buildFeatures {
        buildConfig = false
        resValues = false
    }
}

// AGP 9 hängt jedem Modul die Kotlin-Standardbibliothek an (eingebautes Kotlin); ein
// Zifferblatt im Watch Face Format darf keinen Code enthalten (hasCode = false).
configurations.configureEach {
    exclude(group = "org.jetbrains.kotlin")
    exclude(group = "org.jetbrains", module = "annotations")
}
