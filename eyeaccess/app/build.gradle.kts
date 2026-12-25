import groovy.json.JsonSlurper

// :app: single activity, navigation, manual DI container, onboarding and home.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    // MediaPipe Tasks uses its own no-op usage logger in this app (ADR-020). Applied here
    // because only the application's build rewrites library classes.
    id("eyeaccess.mediapipe-no-telemetry")
    // MediaPipe's own notice file, for the Notices screen (ADR-050).
    id("eyeaccess.library-notice")
}

// The owner's decisions about publishing (docs/RELEASE_GUIDE.md). An empty text is a decision not
// made yet; the Privacy policy screen then says that this is an unpublished test version.
val publisher = JsonSlurper().parse(rootProject.file("config/publisher.json"), "UTF-8") as Map<*, *>
fun publisherText(name: String): String = publisher[name] as String

android {
    namespace = "eyeaccess.app"
    // API 37.1: Compose 1.13 declares minCompileSdk 37.1 in its AAR metadata (ADR-004).
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        // A placeholder, not meant for publication, until the owner chooses the ID (ADR-018).
        applicationId = publisherText("applicationId")
        minSdk = 28
        targetSdk = 36
        versionCode = 8
        versionName = "0.8.1-phase8"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        for ((field, name) in listOf("DEVELOPER_NAME" to "developerName", "PRIVACY_CONTACT" to "privacyContact", "PRIVACY_POLICY_ADDRESS" to "privacyPolicyAddress")) {
            val text = publisherText(name).replace("\\", "\\\\").replace("\"", "\\\"")
            buildConfigField("String", field, "\"$text\"")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
        // Phase 7 decision spike (ADR-046): the debug app plus the experimental system pointer
        // (:spike:pointer), installed beside the normal app under its own application ID. Only
        // this build type includes the pointer; the debug and release apps never do, which their
        // manifest audit checks (TEST_PLAN TP-PRIV-01). Not for release or for users.
        create("spike") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".spike"
            versionNameSuffix = "-spike"
            // Libraries have only debug and release build types.
            matchingFallbacks += listOf("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    androidResources {
        // The face model (a .task bundle, itself a zip archive) is stored uncompressed, so
        // that MediaPipe can read it from the APK without first inflating a copy in memory.
        noCompress += "task"
        // ADR-042: Android 13 and later list the app's languages (English, the default in
        // res/resources.properties, and Greek) on the system's per-app language page and accept
        // them from the in-app choice. Resources for other locales, which some libraries carry,
        // are left out, so that no screen mixes a third language with English.
        generateLocaleConfig = true
        localeFilters += listOf("en", "el")
    }

    // The release is an Android App Bundle (Phase 8, ADR-049): Google Play builds the APKs for each
    // device from it. Play would leave out every language that is not in the device's settings,
    // Greek among them, and EyeAccess offers its languages inside the app (ADR-042). So the
    // language resources are not split off: every device gets English and Greek.
    bundle {
        language {
            enableSplit = false
        }
    }

    lint {
        abortOnError = true
        checkDependencies = true
    }

    testOptions {
        // Emulators managed by Gradle for the instrumented launch and
        // navigation tests (Gate G1: API 28 and API 36).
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
                // The 16 KB page-size image needs more memory than a managed device has, so its
                // tests run on the emulator of scripts/with_emulator.py (TEST_PLAN TP-REL-02).
            }
        }
    }
}

// The file that app/src/main/assets/notices/notices.json names as MediaPipe's notice.
libraryNotice {
    fileName.set("notices/mediapipe.txt")
}

dependencies {
    "noticeLibrary"(libs.mediapipe.tasks.vision)

    implementation(project(":core:model"))
    implementation(project(":core:engine"))
    implementation(project(":core:data"))
    implementation(project(":core:ui"))
    implementation(project(":core:tracking"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:calibration"))
    implementation(project(":feature:keyboard"))
    implementation(project(":feature:browser"))
    // The Phase 7 system pointer spike, in the `spike` build only (ADR-046).
    "spikeImplementation"(project(":spike:pointer"))

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.kotlinx.serialization.core)
    // Reads the register of third-party notices (ADR-050).
    implementation(libs.kotlinx.serialization.json)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)

    testImplementation(libs.junit4)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    // Accessibility Test Framework checks (TEST_PLAN TP-A11Y-01): the checks behind Accessibility
    // Scanner, run on the emulators with API 34 or later.
    androidTestImplementation(libs.androidx.compose.ui.test.junit4.accessibility)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.espresso.core)
    // The face-model smoke test and the usage-logger test call MediaPipe directly. The app's
    // instrumented build supplies the classes at run time; this only compiles the tests.
    // The exclusions match :core:tracking, so the test APK cannot bring the removed
    // libraries back (ADR-020).
    androidTestImplementation(libs.mediapipe.tasks.vision) {
        exclude(group = "com.google.android.datatransport")
        exclude(group = "com.google.ai.edge.litertlm")
    }
}
