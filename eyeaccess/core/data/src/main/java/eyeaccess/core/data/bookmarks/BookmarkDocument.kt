package eyeaccess.core.data.bookmarks

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import eyeaccess.core.model.Bookmark
import eyeaccess.core.model.StoredBookmarks
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.io.OutputStream

/**
 * The stored form of bookmarks: an address and a title for each, newest first, and nothing
 * else (no visit times, counts or history). Versioned like the calibration document: a version
 * this build does not know, a duplicate address, too many entries or an entry that is not a
 * valid [Bookmark] makes the file count as damaged, and it is replaced.
 */
@Serializable
internal data class BookmarkDocument(
    val schemaVersion: Int = SCHEMA_VERSION,
    val bookmarks: List<BookmarkEntry> = emptyList(),
    val bookmarksWereReset: Boolean = false,
) {
    fun toModel(): StoredBookmarks {
        require(schemaVersion == SCHEMA_VERSION) { "Unsupported bookmark schema" }
        require(bookmarks.size <= Bookmark.MAX_BOOKMARKS) { "Too many bookmarks" }
        val items = bookmarks.map { Bookmark(it.url, it.title) }
        require(items.map { it.url }.toSet().size == items.size) { "Duplicate bookmark" }
        return StoredBookmarks(items, bookmarksWereReset)
    }

    companion object {
        const val SCHEMA_VERSION = 1

        fun fromModel(stored: StoredBookmarks) = BookmarkDocument(
            bookmarks = stored.items.map { BookmarkEntry(it.url, it.title) },
            bookmarksWereReset = stored.wereReset,
        )
    }
}

@Serializable
internal data class BookmarkEntry(val url: String, val title: String)

/** Encodes and decodes [BookmarkDocument]; decoding also validates every entry. */
internal object BookmarkCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(document: BookmarkDocument): String = json.encodeToString(BookmarkDocument.serializer(), document)

    /** Throws IllegalArgumentException when the text is not a valid, supported document. */
    fun decode(text: String): BookmarkDocument =
        json.decodeFromString(BookmarkDocument.serializer(), text).also { it.toModel() }
}

internal object BookmarkSerializer : Serializer<BookmarkDocument> {
    override val defaultValue: BookmarkDocument = BookmarkDocument()

    override suspend fun readFrom(input: InputStream): BookmarkDocument {
        val text = input.readBytes().decodeToString()
        return try {
            BookmarkCodec.decode(text)
        } catch (_: IllegalArgumentException) {
            // Includes kotlinx.serialization's SerializationException. Its message can quote the
            // file, so it is not passed on, not even as the cause.
            throw CorruptionException("The bookmark file could not be decoded.")
        }
    }

    override suspend fun writeTo(t: BookmarkDocument, output: OutputStream) {
        output.write(BookmarkCodec.encode(t).encodeToByteArray())
    }
}
