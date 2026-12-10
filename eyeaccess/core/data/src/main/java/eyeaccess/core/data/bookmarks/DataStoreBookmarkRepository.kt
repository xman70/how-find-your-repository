package eyeaccess.core.data.bookmarks

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStoreFile
import eyeaccess.core.model.Bookmark
import eyeaccess.core.model.BookmarkAddResult
import eyeaccess.core.model.BookmarkRepository
import eyeaccess.core.model.StoredBookmarks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File

/**
 * Bookmarks in a private app file that is excluded from backups with the rest of the app's data
 * (ARCHITECTURE §14) and erased by Delete all data. A damaged file is replaced with an empty
 * list and the reset is flagged, so the browser can say so.
 */
class DataStoreBookmarkRepository internal constructor(
    private val store: DataStore<BookmarkDocument>,
) : BookmarkRepository {

    override val bookmarks: Flow<StoredBookmarks> = store.data.map { it.toModel() }

    override suspend fun add(bookmark: Bookmark): BookmarkAddResult {
        var result = BookmarkAddResult.ADDED
        store.updateData { current ->
            val items = current.toModel().items
            val existing = items.any { it.url == bookmark.url }
            result = when {
                existing -> BookmarkAddResult.UPDATED
                items.size >= Bookmark.MAX_BOOKMARKS -> BookmarkAddResult.FULL
                else -> BookmarkAddResult.ADDED
            }
            if (result == BookmarkAddResult.FULL) {
                current
            } else {
                BookmarkDocument.fromModel(StoredBookmarks(listOf(bookmark) + items.filter { it.url != bookmark.url }))
            }
        }
        return result
    }

    override suspend fun remove(url: String) {
        store.updateData { current ->
            val stored = current.toModel()
            BookmarkDocument.fromModel(StoredBookmarks(stored.items.filter { it.url != url }))
        }
    }

    override suspend fun clear() {
        store.updateData { BookmarkDocument() }
    }

    companion object {
        const val FILE_NAME: String = "bookmarks.json"

        fun create(context: Context, scope: CoroutineScope): DataStoreBookmarkRepository {
            val appContext = context.applicationContext
            return DataStoreBookmarkRepository(createStore(scope) { appContext.dataStoreFile(FILE_NAME) })
        }

        internal fun createStore(scope: CoroutineScope, produceFile: () -> File): DataStore<BookmarkDocument> =
            DataStoreFactory.create(
                serializer = BookmarkSerializer,
                corruptionHandler = ReplaceFileCorruptionHandler { BookmarkDocument(bookmarksWereReset = true) },
                scope = scope,
                produceFile = produceFile,
            )
    }
}
