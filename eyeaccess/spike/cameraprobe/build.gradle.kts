// :spike:cameraprobe (Phase 7, ADR-045): a test fixture, not part of EyeAccess. It answers one
// question for Gate G7: may an accessibility service, or an input method while its keyboard is
// shown, use the camera while its app has no visible activity? It has no activity at all, and
// a CI job drives it on emulators with an emulated front camera through `adb` only, without
// instrumentation (TEST_PLAN TP-SPIKE-04). It counts frames and closes each one unread, and
// stores, logs and sends nothing. It is never published, and only its debug build is made.
plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "eyeaccess.spike.cameraprobe"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        // Placeholder, like the app's (ADR-018). Never installed outside the CI emulators.
        applicationId = "com.example.eyeaccess.spike.cameraprobe"
        minSdk = 28
        // The app's target: the while-in-use rules being tested depend on it (ADR-045).
        targetSdk = 36
        versionCode = 1
        versionName = "0.7.0-phase7-probe"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        abortOnError = true
    }
}

// No release build: the probe is never published. The AGP reference: a variant builder's
// `enable` is "Set to true if the variant is active and should be configured, false otherwise."
androidComponents {
    beforeVariants(selector().withBuildType("release")) { it.enable = false }
}

// No dependencies: the Android platform's own camera, accessibility and input-method APIs only.
