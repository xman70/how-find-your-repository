// :core:ui: design system and gaze-aware components (DwellButton, gazeTarget,
// InteractionHost). Binds the pure engine to Compose layout.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "eyeaccess.core.ui"
    // API 37.1: Compose 1.13 declares minCompileSdk 37.1 in its AAR metadata (ADR-004).
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        minSdk = 28
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        // Same emulators as :app, for the on-device test of Modifier.gazeTarget.
        managedDevices {
            localDevices {
                create("api28") {
                    device = "Pixel 2"
                    sdkVersion = 28
                    systemImageSource = "google"
                    // The 32-bit image is the one this device uses on an x86_64 host
                    // (require64Bit defaults to false). Set explicitly because AGP 10
                    // changes the default tested ABI to arm64-v8a.
                    testedAbi = "x86"
                }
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

dependencies {
    api(project(":core:model"))
    api(project(":core:engine"))

    // Compose types appear in this module's public API, so the BOM and the
    // libraries are exported to the modules that use :core:ui.
    api(platform(libs.androidx.compose.bom))
    api(libs.androidx.compose.ui)
    api(libs.androidx.compose.foundation)
    api(libs.androidx.compose.material3)

    testImplementation(libs.junit4)

    // ui-test-manifest declares the empty activity that createComposeRule() starts. As an
    // androidTest dependency of a library it goes into this module's test APK only, never
    // into the app's manifest.
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.compose.ui.test.manifest)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
}
