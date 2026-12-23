package eyeaccess.core.data.bookmarks

import androidx.datastore.core.CorruptionException
import eyeaccess.core.model.Bookmark
import eyeaccess.core.model.BookmarkAddResult
import eyeaccess.core.model.StoredBookmarks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Bookmark storage on real files (TEST_PLAN TP-UNIT-10 extended to bookmarks, Phase 5). */
class BookmarkStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun file(): File = File(folder.root, DataStoreBookmarkRepository.FILE_NAME)

    private fun <T> withRepository(block: suspend (DataStoreBookmarkRepository) -> T): T = runBlocking {
        val job = SupervisorJob()
        try {
            block(DataStoreBookmarkRepository(DataStoreBookmarkRepository.createStore(CoroutineScope(Dispatchers.IO + job)) { file() }))
        } finally {
            job.cancelAndJoin()
        }
    }

    private fun bookmark(n: Int, title: String = "Page $n") = Bookmark("https://example.com/$n", title)

    @Test
    fun newBookmarksComeFirstAndASavedAddressMovesUpWithItsNewTitle() {
        val (results, stored) = withRepository { repository ->
            val results = listOf(
                repository.add(bookmark(1)),
                repository.add(bookmark(2)),
                repository.add(bookmark(1, "Renamed")),
            )
            results to repository.bookmarks.first()
        }
        assertEquals(listOf(BookmarkAddResult.ADDED, BookmarkAddResult.ADDED, BookmarkAddResult.UPDATED), results)
        assertEquals(listOf(bookmark(1, "Renamed"), bookmark(2)), stored.items)
        assertFalse(stored.wereReset)
    }

    /** The parser's own message quotes the file, and Google Play shows a developer crash reports. */
    @Test
    fun theErrorForADamagedFileQuotesNothingFromIt() {
        val damaged = """{"schemaVersion":1,"bookmarks":[{"url":"https://example.com/private-page","title":"Private title"}"""
        val error = assertThrows(CorruptionException::class.java) {
            runBlocking { BookmarkSerializer.readFrom(damaged.byteInputStream()) }
        }
        val messages = generateSequence<Throwable>(error) { it.cause }.flatMap { listOf(it) + it.suppressed }.map { it.toString() }.toList()
        assertTrue(messages.toString(), messages.none { it.contains("private", ignoreCase = true) })
    }

    @Test
    fun bookmarksSurviveReopeningTheFile() {
        withRepository { it.add(bookmark(1)) }
        val stored = withRepository { it.bookmarks.first() }
        assertEquals(listOf(bookmark(1)), stored.items)
    }

    @Test
    fun aFullListRefusesAnotherBookmarkAndKeepsEveryOne() {
        val (result, stored) = withRepository { repository ->
            for (n in 1..Bookmark.MAX_BOOKMARKS) repository.add(bookmark(n))
            repository.add(bookmark(Bookmark.MAX_BOOKMARKS + 1)) to repository.bookmarks.first()
        }
        assertEquals(BookmarkAddResult.FULL, result)
        assertEquals(Bookmark.MAX_BOOKMARKS, stored.items.size)
        assertEquals(bookmark(Bookmark.MAX_BOOKMARKS), stored.items.first())
        assertEquals(bookmark(1), stored.items.last())
        // An address that is already saved can still be updated.
        val updated = withRepository { it.add(bookmark(1, "Again")) }
        assertEquals(BookmarkAddResult.UPDATED, updated)
    }

    @Test
    fun removeAndClear() {
        val afterRemove = withRepository { repository ->
            repository.add(bookmark(1))
            repository.add(bookmark(2))
            repository.remove("https://example.com/1")
            repository.remove("https://example.com/not-saved")
            repository.bookmarks.first()
        }
        assertEquals(listOf(bookmark(2)), afterRemove.items)
        val afterClear = withRepository { repository ->
            repository.clear()
            repository.bookmarks.first()
        }
        assertEquals(StoredBookmarks(), afterClear)
    }

    @Test
    fun onlyHttpsAddressesOfBoundedLengthAreBookmarks() {
        assertThrows(IllegalArgumentException::class.java) { Bookmark("http://example.com/", "x") }
        assertThrows(IllegalArgumentException::class.java) { Bookmark("javascript:alert(1)", "x") }
        assertThrows(IllegalArgumentException::class.java) { Bookmark("https://", "x") }
        assertThrows(IllegalArgumentException::class.java) { Bookmark("https://example.com/" + "a".repeat(Bookmark.MAX_URL_LENGTH), "x") }
        assertThrows(IllegalArgumentException::class.java) { Bookmark("https://example.com/", "t".repeat(Bookmark.MAX_TITLE_LENGTH + 1)) }
        Bookmark("HTTPS://example.com/", "")
    }

    @Test
    fun damagedUnknownOrInvalidFilesAreReplacedAndFlagged() {
        val valid = BookmarkCodec.encode(BookmarkDocument.fromModel(StoredBookmarks(listOf(bookmark(1)))))
        val tooMany = BookmarkCodec.encode(
            BookmarkDocument(bookmarks = (1..Bookmark.MAX_BOOKMARKS + 1).map { BookmarkEntry("https://example.com/$it", "t") }),
        )
        val cases = listOf(
            "{not json",
            valid.replace("\"schemaVersion\":1", "\"schemaVersion\":2"),
            valid.replace("https://example.com/1", "javascript:alert(1)"),
            valid.replace("https://example.com/1", "http://example.com/1"),
            BookmarkCodec.encode(BookmarkDocument(bookmarks = listOf(BookmarkEntry("https://a.example/", "a"), BookmarkEntry("https://a.example/", "b")))),
            tooMany,
        )
        for (text in cases) {
            file().writeText(text)
            val result = withRepository { it.bookmarks.first() }
            assertTrue("Expected a reset", result.wereReset)
            assertTrue(result.items.isEmpty())
            file().delete()
        }
    }

    @Test
    fun storedFileHoldsAddressesAndTitlesOnly() {
        val text = BookmarkCodec.encode(BookmarkDocument.fromModel(StoredBookmarks(listOf(bookmark(1)))))
        val root = Json.parseToJsonElement(text).jsonObject
        assertEquals(setOf("schemaVersion", "bookmarks", "bookmarksWereReset"), root.keys)
        assertEquals(setOf("url", "title"), root.getValue("bookmarks").jsonArray.single().jsonObject.keys)
    }

    @Test
    fun aBookmarksStringFormHidesTheAddressAndTitle() {
        val text = Bookmark("https://private.example/path", "Private title").toString()
        assertFalse(text.contains("private"))
        assertFalse(text.contains("Private"))
    }
}
