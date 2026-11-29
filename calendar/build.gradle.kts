// Nutzer der Uhr: Termine und Fahrten der Site als Einträge für clockface (Plan #80,
// Abschnitt 4). Reines Kotlin; Abruf und Zwischenspeicher folgen in Phase 3.
plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "org.lcarsng.clock.calendar"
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
}

dependencies {
    implementation(project(":clockface"))
    testImplementation(libs.junit)
    testImplementation(libs.json)
}
