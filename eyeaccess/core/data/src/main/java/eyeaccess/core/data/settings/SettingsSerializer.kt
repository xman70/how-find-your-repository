package eyeaccess.core.data.settings

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import java.io.InputStream
import java.io.OutputStream

/**
 * DataStore serializer for the settings document.
 *
 * A file that cannot be decoded raises [CorruptionException]; the repository's corruption
 * handler then replaces it with defaults and flags the reset for the user. The exception
 * message never contains file content.
 */
internal object SettingsSerializer : Serializer<SettingsDocument> {

    override val defaultValue: SettingsDocument = SettingsDocument()

    override suspend fun readFrom(input: InputStream): SettingsDocument {
        val text = input.readBytes().decodeToString()
        return try {
            SettingsCodec.decode(text)
        } catch (_: IllegalArgumentException) {
            // Includes kotlinx.serialization's SerializationException. Its message can quote the
            // file, so it is not passed on, not even as the cause.
            throw CorruptionException("The settings file could not be decoded.")
        }
    }

    override suspend fun writeTo(t: SettingsDocument, output: OutputStream) {
        output.write(SettingsCodec.encode(t).encodeToByteArray())
    }
}
