// :spike:keyboard (Phase 7, Spike B, ADR-047): the gaze keyboard as an Android input method, in
// an app of its own. A decision spike for Gate G7, not a feature and not for users. Its manifest
// requests no permission, so it has no network access and no camera, which the manifest audit
// checks (TEST_PLAN TP-PRIV-01 with config/manifest-audit-keyboard.json). Only its debug build
// is made.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "eyeaccess.spike.keyboard"
    // API 37.1: Compose 1.13 declares minCompileSdk 37.1 in its AAR metadata (ADR-004).
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        // Placeholder, like the app's (ADR-018). Not meant for publication.
        applicationId = "com.example.eyeaccess.spike.keyboard"
        minSdk = 28
        targetSdk = 36
        versionCode = 1
        versionName = "0.7.0-phase7-spike"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    androidResources {
        // English and Greek only, as in the app (ADR-042).
        localeFilters += listOf("en", "el")
    }

    lint {
        abortOnError = true
    }

    testOptions {
        // The input-method tests (TEST_PLAN TP-SPIKE-03) run on API 36 only, like Spike A's.
        managedDevices {
            localDevices {
                create("api36") {
                    device = "Pixel 2"
                    sdkVersion = 36
                    systemImageSource = "google"
                    testedAbi = "x86_64"
                }
            }
        }
    }
}

// No release build: the spike is never published (ADR-047). The AGP reference: a variant
// builder's `enable` is "Set to true if the variant is active and should be configured, false
// otherwise."
androidComponents {
    beforeVariants(selector().withBuildType("release")) { it.enable = false }
}

dependencies {
    // The gaze keyboard itself: KeyboardScreen, in its compact form, and its word lists.
    implementation(project(":feature:keyboard"))
    implementation(project(":core:model"))
    implementation(project(":core:ui"))

    // The keyboard window's back dispatcher and Compose host.
    implementation(libs.androidx.activity.compose)
    implementation(libs.kotlinx.coroutines.android)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)

    testImplementation(libs.junit4)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
}
