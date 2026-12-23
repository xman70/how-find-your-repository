// Plugins for the EyeAccess build (ADR-020):
// - eyeaccess.mediapipe-no-telemetry: makes MediaPipe Tasks use its own no-op usage logger;
// - eyeaccess.model-asset: downloads the face model at build time and checks its SHA-256;
// - eyeaccess.verified-assets: the same for several files (the keyboard's word lists, ADR-016);
// - eyeaccess.library-notice: copies a library's own notice file into the app's assets (ADR-050).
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
        register("verifiedAssets") {
            id = "eyeaccess.verified-assets"
            implementationClass = "eyeaccess.buildlogic.VerifiedAssetsPlugin"
        }
        register("libraryNotice") {
            id = "eyeaccess.library-notice"
            implementationClass = "eyeaccess.buildlogic.LibraryNoticePlugin"
        }
    }
}
