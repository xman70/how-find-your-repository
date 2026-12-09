// EyeAccess Gradle settings (Phase 1).
// Modules are added in the phase that first needs them (ADR-014).

pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "EyeAccess"

include(":app")
include(":core:model")
include(":core:engine")
include(":core:data")
include(":core:ui")
include(":feature:settings")
