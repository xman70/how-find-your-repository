// Plugins for the EyeAccess build (ADR-020):
// - eyeaccess.mediapipe-no-telemetry: makes MediaPipe Tasks use its own no-op usage logger;
// - eyeaccess.model-asset: downloads the face model at build time and checks its SHA-256.
plugins {
    `kotlin-dsl`
}

dependencies {
    // The Android Gradle plugin's public API (instrumentation and variant APIs). It brings
    // ASM, whose ClassVisitor appears in that API. At run time the plugin itself provides both.
    compileOnly(libs.android.gradle.api)
}

gradlePlugin {
    plugins {
        register("mediapipeNoTelemetry") {
            id = "eyeaccess.mediapipe-no-telemetry"
            implementationClass = "eyeaccess.buildlogic.MediaPipeNoTelemetryPlugin"
        }
        register("modelAsset") {
            id = "eyeaccess.model-asset"
            implementationClass = "eyeaccess.buildlogic.ModelAssetPlugin"
        }
    }
}
