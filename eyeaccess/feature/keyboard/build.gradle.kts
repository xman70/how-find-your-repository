// :feature:keyboard (Phase 4): the gaze keyboard for English and Greek (ARCHITECTURE §10), its
// word lists and the TP-UX-02 typing test. Typed text stays in memory: it is never logged, stored
// or sent (ADR-015), which the source audit (TEST_PLAN TP-PRIV-05) checks for this module.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    // build-logic: downloads the word lists and checks their SHA-256 (ADR-016).
    id("eyeaccess.verified-assets")
}

android {
    namespace = "eyeaccess.feature.keyboard"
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

// The word lists (docs/LEXICON_LICENCES.md): FrequencyWords by Hermit Dave, 2018 lists from
// OpenSubtitles, CC BY-SA 4.0. They are shipped unmodified and filtered on the device. They are
// not kept in the repository: the build downloads them from a pinned commit and fails unless
// the SHA-256 matches. The attribution is in assets/lexicon/NOTICE.txt and on the About screen.
verifiedAssets {
    file(
        path = "lexicon/en_50k.txt",
        url = "https://raw.githubusercontent.com/hermitdave/FrequencyWords/525f9b560de45753a5ea01069454e72e9aa541c6/content/2018/en/en_50k.txt",
        sha256 = "5351ff405b1126ef555791dd4d9798a48e3e9a501a9fc481a9da957752cfb458",
    )
    file(
        path = "lexicon/el_50k.txt",
        url = "https://raw.githubusercontent.com/hermitdave/FrequencyWords/525f9b560de45753a5ea01069454e72e9aa541c6/content/2018/el/el_50k.txt",
        sha256 = "7ec8f6de52c38f36a04add5d1613b116aed576e10c5e3b40d0001e8572de978c",
    )
}

dependencies {
    implementation(project(":core:model"))
    // The keyboard state machine, Greek rules, prediction, typing measures and AdaptiveGrid.
    implementation(project(":core:engine"))
    implementation(project(":core:ui"))

    // BackHandler (the system Back asks before discarding text) and LocalActivity (FLAG_SECURE
    // for passwords); lifecycle-aware state collection.
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    testImplementation(libs.junit4)
}
