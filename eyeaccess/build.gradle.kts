// Top-level build file.
//
// ADR-005: AGP 9.5.3 compiles Kotlin with built-in Kotlin, so the
// org.jetbrains.kotlin.android plugin is not used. Declaring the Kotlin JVM,
// Compose compiler and serialization plugins here at the same version makes
// Gradle align the Kotlin Gradle plugin (KGP) used by AGP to that version.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.android.lint) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}
