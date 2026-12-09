// :feature:calibration: camera setup in Phase 2 (camera permission, positioning guide and the
// tester measurements); calibration and validation arrive in Phase 3.
// It depends on the FaceTracker port, not on :core:tracking: :app passes the camera view in,
// so CameraX and MediaPipe stay inside :core:tracking (rule R-1).
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "eyeaccess.feature.calibration"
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
}

dependencies {
    implementation(project(":core:model"))
    // The positioning assessor and the face-mesh indices.
    implementation(project(":core:engine"))
    implementation(project(":core:ui"))

    // The camera permission request (rememberLauncherForActivityResult, LocalActivity) and
    // lifecycle-aware state collection. ContextCompat and ActivityCompat come with activity,
    // whose ComponentActivity extends androidx.core's, so androidx.core is part of its API.
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    testImplementation(libs.junit4)
}
