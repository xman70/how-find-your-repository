// :spike:pointer (Phase 7, Spike A, ADR-046): the experimental system pointer, an accessibility
// service that taps where the user dwells, in any app. A decision spike for Gate G7, not a
// feature: only :app's `spike` build type includes it, never the debug or release app, and the
// manifest audit fails if its service appears there (TEST_PLAN TP-PRIV-01).
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "eyeaccess.spike.pointer"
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
        // A library's test APK targets minSdk unless this is set; the service is tested as the
        // app targets (app/build.gradle.kts).
        targetSdk = 36
        // The service tests (TEST_PLAN TP-SPIKE-02) run on API 36 only: the API 28 and 16 KB
        // emulators would add CI time without testing anything this spike decides.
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

dependencies {
    implementation(project(":core:model"))
    // The dwell state machine and the pause rules (pure Kotlin).
    implementation(project(":core:engine"))
    // The theme and the shared screen layout of the explanation screen.
    implementation(project(":core:ui"))

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.android)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)

    testImplementation(libs.junit4)

    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
}
