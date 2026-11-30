// Zifferblatt der Calendar Ring Clock im Watch Face Format (Phase 5, giang17/drupal-workspace#93):
// eine APK ohne Code, nur Ressourcen. Das XML erzeugt watchface/tools/watchface.py aus den Maßen
// des Kerns (clockface). Daten (die Bahnen) kommen als Komplikationen aus der App (Modul app).
plugins {
    alias(libs.plugins.android.application)
}

// Release signing (.github/workflows/release.yml): only when the key comes in through the
// environment, otherwise release builds stay unsigned. Phone app and watch app must share the key,
// or they cannot find each other in the Data Layer and updates fail.
val releaseKeystore: String? = System.getenv("CRC_KEYSTORE")?.takeIf { it.isNotEmpty() }

android {
    namespace = "org.lcarsng.clock.watchface"
    // Ohne Unter-SDK (37.2 legt Stub-Klassen in die APK); das Zifferblatt braucht keine API.
    compileSdk {
        version = release(36)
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
        applicationId = "org.lcarsng.clock.watchface"
        // WFF 4 verlangt Wear OS 6 (API 36), wie die App.
        minSdk = 36
        targetSdk = 37
        // The release workflow sets both (-PversionCode, -PversionName) for all three apps.
        versionCode = (findProperty("versionCode") as String?)?.toInt() ?: 1
        versionName = (findProperty("versionName") as String?) ?: "0.1"
    }

    buildTypes {
        release {
            if (releaseKeystore != null) signingConfig = signingConfigs.getByName("release")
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
// Not for lint's own configurations: lint runs on Kotlin and fails without it
// (NoClassDefFoundError kotlin/enums/EnumEntriesKt in lintVitalAnalyzeRelease).
configurations.matching { !it.name.contains("lint", ignoreCase = true) }.configureEach {
    exclude(group = "org.jetbrains.kotlin")
    exclude(group = "org.jetbrains", module = "annotations")
}
