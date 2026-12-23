package eyeaccess.buildlogic

import com.android.build.api.variant.ApplicationAndroidComponentsExtension
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import java.util.zip.ZipFile

/** Where the library's notice goes in the app's assets. */
abstract class LibraryNoticeExtension {
    /** The path in the assets, for example "notices/mediapipe.txt". */
    abstract val fileName: Property<String>
}

/**
 * Copies the notice file of one library, `META-INF/NOTICE` in its archive, into the app's assets at
 * build time (ADR-050). The library is the only dependency of the `noticeLibrary` configuration.
 *
 * The Apache License 2.0, section 4(d), asks an app to pass on the notice files of the works in it.
 * MediaPipe's is 3.2 MB long and changes with every version. Taken from the archive that the build
 * uses, it always belongs to the version in the app, and the repository needs no copy.
 */
class LibraryNoticePlugin : Plugin<Project> {
    override fun apply(project: Project) {
        val extension = project.extensions.create("libraryNotice", LibraryNoticeExtension::class.java)
        val library = project.configurations.create(CONFIGURATION) {
            description = "The library whose notice file goes into the app's assets."
            isCanBeConsumed = false
            isCanBeResolved = true
            isTransitive = false
        }
        project.plugins.withId("com.android.application") {
            val components = project.extensions.getByType(ApplicationAndroidComponentsExtension::class.java)
            components.onVariants(components.selector().all()) { variant ->
                val copy = project.tasks.register("${variant.name}CopyLibraryNotice", CopyLibraryNotice::class.java) {
                    description = "Copies a library's notice file into the assets of ${variant.name}."
                    archives.from(library)
                    fileName.set(extension.fileName)
                }
                variant.sources.assets?.addGeneratedSourceDirectory(copy, CopyLibraryNotice::outputDirectory)
            }
        }
    }

    private companion object {
        const val CONFIGURATION = "noticeLibrary"
    }
}

/** Copies `META-INF/NOTICE` of the one archive in [archives] to [outputDirectory]/[fileName]. */
@DisableCachingByDefault(because = "Copies one file")
abstract class CopyLibraryNotice : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val archives: ConfigurableFileCollection

    @get:Input
    abstract val fileName: Property<String>

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun copy() {
        val archive = archives.singleFile
        val target = outputDirectory.file(fileName).get().asFile
        target.parentFile.mkdirs()
        ZipFile(archive).use { zip ->
            val notice = zip.getEntry(NOTICE)
                ?: throw GradleException("${archive.name} has no $NOTICE file. Review its licence terms before building (docs/THIRD_PARTY.md).")
            zip.getInputStream(notice).use { input -> target.outputStream().use { output -> input.copyTo(output) } }
        }
    }

    private companion object {
        const val NOTICE = "META-INF/NOTICE"
    }
}
