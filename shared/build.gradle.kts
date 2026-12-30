// Gemeinsam für Uhr (app) und Handy (phone), giang17/drupal-workspace#94: Termine der Site
// holen und zwischenspeichern (ClockRepository, RefreshWorker), Wanduhrzeit (Wall), Live
// Update einer Fahrt (TripLive). Was je App verschieden ist — Adresse, Schlüssel, Kennung,
// Activity, was nach einem Abruf noch geschieht —, liefert ihre Application (ClockHost).
plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "org.lcarsng.clock.shared"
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
    // ClockState trägt DeviceData, TripLive arbeitet mit Entry: beide Apps sehen die Typen.
    api(project(":clockface"))
    api(project(":calendar"))
    api(libs.work.runtime.ktx)
    implementation(libs.core.ktx)
    // Handy → Uhr über den Data Layer (WatchLink; Plan Datenquelle, Phase 3).
    api(libs.play.services.wearable)
    testImplementation(libs.junit)
    testImplementation(libs.json)
}

// ManifestTest liest die Manifeste der beiden Apps, LogTest den Code aller Module.
tasks.withType<Test>().configureEach {
    inputs.files("../app/src/main/AndroidManifest.xml", "../phone/src/main/AndroidManifest.xml")
    inputs.files(listOf("app", "phone", "shared", "calendar", "clockface").map { fileTree("../$it/src") { include("**/*.kt", "**/*.java") } })
}
