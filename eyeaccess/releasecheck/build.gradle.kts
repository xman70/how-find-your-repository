import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.io.File

// :releasecheck (Phase 8, ADR-049): tests of the release build, from outside the app.
//
// The other instrumented tests run inside the debug app and call its code. That is not possible in
// the release build, because R8 renames and removes code, and it is not signed with the tests' key.
// This module's test APK instruments only itself. It drives the installed app as a person would,
// through what Android's accessibility services see (UI Automator), so it can test exactly what
// Google Play delivers: scripts/release_check.py installs the APKs that bundletool makes from the
// App Bundle and then runs these tests.
//
// A library with instrumented tests and nothing else: nothing here is part of the app.
plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "eyeaccess.releasecheck"
    // API 37.1, as in every other module (ADR-004).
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

    testOptions {
        // A library's test APK targets minSdk unless this is set (AGP DSL reference).
        targetSdk = 36
    }
}

/**
 * Copies the string files of every module into the test APK, as texts/en/<module>.xml and
 * texts/el/<module>.xml. The tests look for the texts written in the source, not for those that the
 * installed app returns: so they notice if a language is missing from what was delivered.
 */
abstract class CollectAppTexts : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val english: ConfigurableFileCollection

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val greek: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun collect() {
        val root = outputDirectory.get().asFile
        root.deleteRecursively()
        for ((language, files) in listOf("en" to english.files, "el" to greek.files)) {
            val folder = File(root, "texts/$language")
            folder.mkdirs()
            for (file in files) {
                val module = file.invariantSeparatorsPath.substringBefore("/src/main/res/").substringAfterLast('/')
                val target = File(folder, "$module.xml")
                check(!target.exists()) { "Two modules are named $module" }
                file.copyTo(target)
            }
        }
    }
}

val modulesWithTexts = listOf("app", "core/ui", "feature/browser", "feature/calibration", "feature/keyboard", "feature/settings")

androidComponents {
    onVariants(selector().withBuildType("debug")) { variant ->
        val collectAppTexts = tasks.register<CollectAppTexts>("collectAppTexts") {
            description = "Copies the app's English and Greek texts into the release check's test APK."
            english.from(modulesWithTexts.map { rootProject.file("$it/src/main/res/values/strings.xml") })
            greek.from(modulesWithTexts.map { rootProject.file("$it/src/main/res/values-el/strings.xml") })
        }
        variant.androidTest?.sources?.assets?.addGeneratedSourceDirectory(collectAppTexts, CollectAppTexts::outputDirectory)
    }
}

dependencies {
    androidTestImplementation(libs.junit4)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.uiautomator)
    // The same checks as Accessibility Scanner (TEST_PLAN TP-A11Y-01, TP-REL-06).
    androidTestImplementation(libs.accessibility.test.framework)
    androidTestImplementation(libs.guava.android)
    androidTestRuntimeOnly(libs.jsoup)
}
