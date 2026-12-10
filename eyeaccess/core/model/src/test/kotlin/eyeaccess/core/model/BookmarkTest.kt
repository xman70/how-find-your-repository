package eyeaccess.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** The bookmark model's own checks (ARCHITECTURE §11): https only, bounded, never in logs. */
class BookmarkTest {

    @Test
    fun createOrNullAcceptsOnlyHttpsAddressesOfAnAcceptedLength() {
        assertEquals("https://example.com/", Bookmark.createOrNull("https://example.com/", "Example")?.url)
        assertNull(Bookmark.createOrNull("http://example.com/", "Example"))
        assertNull(Bookmark.createOrNull("javascript:alert(1)", "Script"))
        assertNull(Bookmark.createOrNull("https://", "Too short"))
        assertNull(Bookmark.createOrNull("https://example.com/" + "a".repeat(Bookmark.MAX_URL_LENGTH), "Too long"))
    }

    @Test
    fun createOrNullUsesTheAddressForABlankTitleAndShortensLongTitles() {
        assertEquals("https://example.com/", Bookmark.createOrNull("https://example.com/", "   ")?.title)
        val long = Bookmark.createOrNull("https://example.com/", "x".repeat(500))
        assertEquals(Bookmark.MAX_TITLE_LENGTH, long?.title?.length)
    }

    @Test
    fun toStringRevealsNeitherTheAddressNorTheTitle() {
        val text = Bookmark("https://private.example/secret", "My bank").toString()
        assertFalse(text.contains("private"))
        assertFalse(text.contains("bank"))
    }
}
