// :core:model: value types and ports (interfaces). Kotlin/JVM only (rule R-3).
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    // Lets :app's lint (checkDependencies = true) analyse this module's sources too.
    alias(libs.plugins.android.lint)
}

// JVM modules are not covered by built-in Kotlin's jvmTarget default, so Java and
// Kotlin targets are set explicitly. No toolchain download is required.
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
    // Flow appears in the public signatures of the ports.
    api(libs.kotlinx.coroutines.core)

    testImplementation(libs.junit4)
}

tasks.test {
    useJUnit()
}
