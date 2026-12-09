package eyeaccess.core.data.settings

import kotlinx.serialization.json.Json

/**
 * Encodes and decodes the settings document.
 *
 * - Unknown keys are ignored, so a document written by a newer version can still be read.
 * - Missing keys take their defaults; a document without a schema version is version 1.
 * - Defaults are always written, so every stored document is complete and versioned.
 *
 * Schema migrations: version 1 is the only schema so far. When version 2 is introduced,
 * add a pure function that rewrites a version-1 document and unit-test it
 * (ARCHITECTURE.md §14).
 */
internal object SettingsCodec {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /** @throws IllegalArgumentException if [text] is not a valid settings document. */
    fun decode(text: String): SettingsDocument = json.decodeFromString(SettingsDocument.serializer(), text)

    fun encode(document: SettingsDocument): String = json.encodeToString(SettingsDocument.serializer(), document)
}
