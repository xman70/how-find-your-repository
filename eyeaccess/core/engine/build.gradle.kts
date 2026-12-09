// :core:engine: pure interaction algorithms. Kotlin/JVM only (rule R-3):
// no Android SDK, no I/O, no clocks or threads. Time is always a parameter.
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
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

    testImplementation(libs.junit4)
}

tasks.test {
    useJUnit()
}
