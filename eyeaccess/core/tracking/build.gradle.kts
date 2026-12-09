// :core:tracking: the camera face tracker (Phase 2, ADR-006). The front camera (CameraX) feeds
// MediaPipe Face Landmarker; results leave this module as numbers only (FaceObservation).
// It is the only module allowed to use the camera (TEST_PLAN TP-PRIV-05).
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    // build-logic: downloads the face model and checks its SHA-256 (ADR-006).
    id("eyeaccess.model-asset")
}

android {
    namespace = "eyeaccess.core.tracking"
    // API 37.1: Compose 1.13 declares minCompileSdk 37.1 in its AAR metadata (ADR-004).
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        minSdk = 28
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // MediaPipe Tasks 1.3.0 ships no R8 rules of its own (ARCHITECTURE §18).
        consumerProguardFiles("consumer-rules.pro")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

// The MediaPipe Face Landmarker model (Apache License 2.0), float16 version 1 from Google's
// public MediaPipe model storage, where it has the same content as the "latest" alias. It is
// not kept in the repository: the build downloads it and fails unless the SHA-256 matches
// (ARCHITECTURE §17).
modelAsset {
    url.set("https://storage.googleapis.com/mediapipe-models/face_landmarker/face_landmarker/float16/1/face_landmarker.task")
    sha256.set("64184e229b263107bc2b804c6625db1341ff2bb731874b0bcc2fe6544e0bc9ff")
    fileName.set("face_landmarker.task")
}

dependencies {
    api(project(":core:model"))
    implementation(project(":core:engine"))

    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.compose)
    implementation(libs.mediapipe.tasks.vision) {
        // ADR-020. MediaPipe's usage logger reports to Google through the data-transport
        // library; :app disables the logger and this exclusion keeps the library out of the
        // app. LiteRT-LM serves only MediaPipe's image embedder, which EyeAccess does not use.
        exclude(group = "com.google.android.datatransport")
        exclude(group = "com.google.ai.edge.litertlm")
    }
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)

    testImplementation(libs.junit4)
}
