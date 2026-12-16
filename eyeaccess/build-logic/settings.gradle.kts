// Build logic for EyeAccess: Gradle plugins used by the main build (Phase 2, ADR-020).
// It runs on the build machine only; nothing here is packaged into the app.

// The kotlin-dsl plugin and its Kotlin libraries. Without this block only the Gradle Plugin
// Portal is searched, and run 49800069978 failed when the Portal did not find kotlin-stdlib.
pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
    }
    versionCatalogs {
        create("libs") {
            from(files("../gradle/libs.versions.toml"))
        }
    }
}

rootProject.name = "build-logic"
