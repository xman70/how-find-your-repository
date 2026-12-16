import com.android.build.api.dsl.ManagedVirtualDevice

// :feature:browser (Phase 5): the gaze browser (ARCHITECTURE §11). The only module that may use
// WebView (rule R-2), which the source audit (TEST_PLAN TP-PRIV-05) checks. It never adds a
// JavaScript bridge, and it keeps no history: tabs live in memory and end with the process.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "eyeaccess.feature.browser"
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
        // A library's test APK targets minSdk unless this is set (AGP DSL reference, TestOptions
        // .targetSdk: "Default value is set to minSdk"). WebView defaults depend on the target
        // SDK, so the WebView tests target the same SDK as the app (app/build.gradle.kts).
        targetSdk = 36

        // The WebView tests run in this module's own test APK, whose network security config
        // (src/androidTest/res/xml) also trusts a test-only certificate authority, so a local
        // HTTPS server can show valid, expired and mismatched certificates (TEST_PLAN TP-SEC-01).
        // The app's own configuration never trusts it.
        managedDevices {
            localDevices {
                create("api28") {
                    device = "Pixel 2"
                    sdkVersion = 28
                    systemImageSource = "google"
                    // As in :app and :core:ui: the 32-bit image on an x86_64 host.
                    testedAbi = "x86"
                }
                create("api36") {
                    device = "Pixel 2"
                    sdkVersion = 36
                    systemImageSource = "google"
                    testedAbi = "x86_64"
                }
                // As in :app: the WebView tests on the 16 KB page-size image too (TEST_PLAN
                // TP-REL-02), since the WebView's native code runs in the app's process.
                create("api36ps16k") {
                    device = "Pixel 2"
                    sdkVersion = 36
                    systemImageSource = "google"
                    testedAbi = "x86_64"
                    pageAlignment = ManagedVirtualDevice.PageAlignment.FORCE_16KB_PAGES
                }
            }
        }
    }
}

dependencies {
    implementation(project(":core:model"))
    // The navigation policy, the address parser and the page-element parser (pure Kotlin).
    implementation(project(":core:engine"))
    implementation(project(":core:ui"))

    // Safe Browsing responses, error codes and deleting browsing data on every WebView version
    // that supports them (ARCHITECTURE §11).
    implementation(libs.androidx.webkit)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    testImplementation(libs.junit4)

    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    // The browser screen test (BrowserScreenTest): Compose's test rule and the empty activity it
    // starts. As androidTest dependencies of a library they go into this module's test APK only.
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.compose.ui.test.manifest)
    // Test only, never in the app: local HTTPS servers and test certificates.
    androidTestImplementation(libs.okhttp.mockwebserver3)
    androidTestImplementation(libs.okhttp.tls)
}
