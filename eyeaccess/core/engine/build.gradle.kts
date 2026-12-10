// :core:engine: pure interaction algorithms. Kotlin/JVM only (rule R-3):
// no Android SDK, no I/O, no clocks or threads. Time is always a parameter.
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    // Lets :app's lint (checkDependencies = true) analyse this module's sources too.
    alias(libs.plugins.android.lint)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    api(project(":core:model"))
    // Phase 5: reads the page-element script's JSON result (PageElementParser). Only the JSON
    // tree parser is used, so the serialization compiler plugin is not needed.
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit4)
}

tasks.test {
    useJUnit()
}
