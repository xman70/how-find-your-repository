package eyeaccess.buildlogic

import com.android.build.api.variant.LibraryAndroidComponentsExtension
import org.gradle.api.Plugin
import org.gradle.api.Project

/** One file to add to a module's assets, and the SHA-256 it must have. */
data class VerifiedAssetFile(val path: String, val url: String, val sha256: String)

/** The files that [VerifiedAssetsPlugin] adds to a module's assets. */
abstract class VerifiedAssetsExtension {
    internal val files = mutableListOf<VerifiedAssetFile>()

    /** Adds the file at [url] to the assets as [path], for example "lexicon/en_50k.txt". */
    fun file(path: String, url: String, sha256: String) {
        require(path.isNotBlank() && !path.startsWith("/") && path.split('/').none { it.isEmpty() || it == ".." }) {
            "Invalid asset path: $path"
        }
        require(url.startsWith("https://")) { "Asset files are downloaded over HTTPS only: $url" }
        require(Regex("[0-9a-f]{64}").matches(sha256)) { "The SHA-256 of $path must be 64 lower-case hexadecimal digits" }
        require(files.none { it.path == path }) { "$path is listed twice" }
        files += VerifiedAssetFile(path, url, sha256)
    }
}

/**
 * Adds files to a library module's assets at build time, like [ModelAssetPlugin] but for several
 * files (the word lists, ADR-016). Each file is downloaded from its pinned location into each
 * variant's generated assets and must match its SHA-256, or the build fails. The files are not
 * kept in the repository.
 */
class VerifiedAssetsPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        val extension = project.extensions.create("verifiedAssets", VerifiedAssetsExtension::class.java)
        project.plugins.withId("com.android.library") {
            val components = project.extensions.getByType(LibraryAndroidComponentsExtension::class.java)
            components.onVariants(components.selector().all()) { variant ->
                for (file in extension.files) {
                    val taskName = variant.name + "Download" +
                        file.path.split('/', '.', '_', '-').joinToString("") { part -> part.replaceFirstChar(Char::uppercaseChar) }
                    // One task, and so one generated directory, per file and variant.
                    val download = project.tasks.register(taskName, DownloadVerifiedFile::class.java) {
                        description = "Downloads ${file.path} for ${variant.name} and checks its SHA-256."
                        url.set(file.url)
                        sha256.set(file.sha256)
                        fileName.set(file.path)
                    }
                    variant.sources.assets?.addGeneratedSourceDirectory(download, DownloadVerifiedFile::outputDirectory)
                }
            }
        }
    }
}
