// EyeAccess Gradle settings (Phase 2).
// Modules are added in the phase that first needs them (ADR-014).

pluginManagement {
    // Build plugins of this project (ADR-020): MediaPipe without its usage logger, and the
    // checked download of the face model.
    includeBuild("build-logic")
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
include(":core:tracking")
include(":feature:settings")
include(":feature:calibration")
include(":feature:keyboard")
include(":feature:browser")
// Phase 7 decision spikes (ADR-046, ADR-047): never part of the default or release app.
include(":spike:pointer")
include(":spike:keyboard")
// A test fixture for the camera question of both spikes (ADR-045): never published.
include(":spike:cameraprobe")
// Phase 8: tests of the release build from outside the app (ADR-049). Test code only: nothing of
// it is part of the app.
include(":releasecheck")
