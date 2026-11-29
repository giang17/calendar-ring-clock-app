plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "org.lcarsng.clock"
    compileSdk {
        // 37.2: die Compose-Bibliotheken ab BOM 2026.11 verlangen mindestens 37.1.
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "org.lcarsng.clock"
        minSdk = 36
        targetSdk = 37
        versionCode = 1
        versionName = "0.3"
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