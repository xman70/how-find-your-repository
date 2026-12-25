package eyeaccess.buildlogic

import com.android.build.api.variant.LibraryAndroidComponentsExtension
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/** Where to fetch a model file and the SHA-256 it must have (ARCHITECTURE §17). */
abstract class ModelAssetExtension {
    abstract val url: Property<String>
    abstract val sha256: Property<String>
    abstract val fileName: Property<String>
}

/**
 * Adds a model file to a library module's assets at build time (ADR-006).
 *
 * The file is downloaded from its official location into each variant's generated assets and
 * must match the pinned SHA-256, or the build fails. A file already there with the right hash
 * is kept. The model is not kept in the repository.
 */
class ModelAssetPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        val extension = project.extensions.create("modelAsset", ModelAssetExtension::class.java)
        project.plugins.withId("com.android.library") {
            val components = project.extensions.getByType(LibraryAndroidComponentsExtension::class.java)
            components.onVariants(components.selector().all()) { variant ->
                // One task per variant: the Android Gradle plugin chooses each task's output
                // directory when it is added as a generated source directory.
                val download = project.tasks.register("${variant.name}DownloadModelAsset", DownloadVerifiedFile::class.java) {
                    description = "Downloads the model asset for ${variant.name} and checks its SHA-256."
                    url.set(extension.url)
                    sha256.set(extension.sha256)
                    fileName.set(extension.fileName)
                }
                variant.sources.assets?.addGeneratedSourceDirectory(download, DownloadVerifiedFile::outputDirectory)
            }
        }
    }
}

/** Downloads [url] into [outputDirectory]/[fileName] and fails unless its SHA-256 equals [sha256]. */
@DisableCachingByDefault(because = "A download; the output is checked against a pinned SHA-256")
abstract class DownloadVerifiedFile : DefaultTask() {
    @get:Input
    abstract val url: Property<String>

    @get:Input
    abstract val sha256: Property<String>

    @get:Input
    abstract val fileName: Property<String>

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun download() {
        val expected = sha256.get().lowercase()
        val target = outputDirectory.file(fileName).get().asFile
        if (target.isFile && sha256Of(target) == expected) return
        // A file name may include folders, as in "lexicon/en_50k.txt".
        target.parentFile.mkdirs()
        val partial = File(target.parentFile, target.name + ".part")
        fetchPatiently(partial)
        val actual = sha256Of(partial)
        if (actual != expected) {
            partial.delete()
            throw GradleException("SHA-256 of ${url.get()} is $actual; expected $expected. The file was not used.")
        }
        Files.move(partial.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    /**
     * Tries again when the server or the connection fails, because that is usually over in a moment:
     * a single "503" from GitHub ended a whole CI job (run 51689853289). A file that is not there
     * (HTTP 404) fails at once.
     */
    private fun fetchPatiently(partial: File) {
        for (seconds in WAITS_SECONDS) {
            try {
                return fetch(partial)
            } catch (missing: FileNotFoundException) {
                throw missing
            } catch (failure: IOException) {
                logger.warn("Download failed, next attempt in $seconds s: $failure")
                Thread.sleep(seconds * 1_000)
            }
        }
        fetch(partial)
    }

    private fun fetch(partial: File) {
        val connection = URI(url.get()).toURL().openConnection().apply {
            connectTimeout = 30_000
            readTimeout = 60_000
        }
        val received = connection.getInputStream().use { input -> partial.outputStream().use { output -> input.copyTo(output) } }
        // Java does not report a connection that is cut off before the announced end.
        val announced = connection.contentLengthLong
        if (announced >= 0 && received != announced) {
            throw IOException("Only $received of $announced bytes arrived from ${url.get()}")
        }
    }

    private fun sha256Of(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private companion object {
        /** Six attempts within about a minute, each wait twice as long as the one before. */
        val WAITS_SECONDS = listOf(2L, 4L, 8L, 16L, 32L)
    }
}
