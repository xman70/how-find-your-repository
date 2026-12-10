package eyeaccess.core.model

import kotlinx.coroutines.flow.Flow

/**
 * A web page the user chose to save (ARCHITECTURE §11). Bookmarks are the only browsing data
 * EyeAccess stores itself: there is no history and no saved session.
 *
 * @property url an https address that the browser's navigation policy allowed.
 * @property title the page's title, cleaned to plain text, or the address when there was none.
 */
data class Bookmark(val url: String, val title: String) {
    init {
        require(url.length in 9..MAX_URL_LENGTH && url.regionMatches(0, "https://", 0, 8, ignoreCase = true)) {
            "A bookmark needs an https address"
        }
        require(title.length <= MAX_TITLE_LENGTH) { "Bookmark title too long" }
    }

    /** Only the lengths: addresses and titles never reach logs or test output. */
    override fun toString(): String = "Bookmark(urlLength=${url.length}, titleLength=${title.length})"

    companion object {
        /** The browser's own limit for addresses (NavigationPolicy.MAX_URL_LENGTH). */
        const val MAX_URL_LENGTH: Int = 8_192
        const val MAX_TITLE_LENGTH: Int = 200

        /** At most this many bookmarks are kept; adding one more is refused, never silently dropped. */
        const val MAX_BOOKMARKS: Int = 100

        /**
         * A bookmark for the page at [url], titled [title] (the address when the title is blank,
         * either shortened to [MAX_TITLE_LENGTH]); null when [url] is not an https address of an
         * accepted length.
         */
        fun createOrNull(url: String, title: String): Bookmark? {
            if (url.length !in 9..MAX_URL_LENGTH || !url.regionMatches(0, "https://", 0, 8, ignoreCase = true)) return null
            val shown = title.trim().ifEmpty { url }
            return Bookmark(url, shown.take(MAX_TITLE_LENGTH))
        }
    }
}

/**
 * The stored bookmarks, newest first.
 *
 * @property wereReset true after a damaged file was replaced with an empty one, until the next
 *   change.
 */
data class StoredBookmarks(
    val items: List<Bookmark> = emptyList(),
    val wereReset: Boolean = false,
)

/** What [BookmarkRepository.add] did. */
enum class BookmarkAddResult {
    /** A new bookmark, now first in the list. */
    ADDED,

    /** The address was saved already: its title was updated and it moved to the top. */
    UPDATED,

    /** [Bookmark.MAX_BOOKMARKS] are stored already; nothing changed. */
    FULL,
}

/** Port for bookmarks. Implemented in :core:data and bound in :app. */
interface BookmarkRepository {

    /** Emits the stored bookmarks and then every change. */
    val bookmarks: Flow<StoredBookmarks>

    suspend fun add(bookmark: Bookmark): BookmarkAddResult

    /** Removes the bookmark for [url], if there is one. */
    suspend fun remove(url: String)

    /** Removes every bookmark. */
    suspend fun clear()
}
