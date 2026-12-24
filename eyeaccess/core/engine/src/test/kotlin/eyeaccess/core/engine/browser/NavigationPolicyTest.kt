package eyeaccess.core.engine.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.random.Random

/** TEST_PLAN TP-UNIT-08: the navigation policy and typed addresses. */
class NavigationPolicyTest {

    private fun page(url: String) = NavigationPolicy.forNavigation(url, isMainFrame = true)

    private fun frame(url: String) = NavigationPolicy.forNavigation(url, isMainFrame = false)

    private fun reason(decision: NavigationDecision): BlockReason? = (decision as? NavigationDecision.Block)?.reason

    @Test
    fun httpsPagesAreAllowedAsGiven() {
        val allowed = listOf(
            "https://example.com",
            "https://example.com/",
            "HTTPS://EXAMPLE.COM/Path?q=1#top",
            "https://example.com:8443/x",
            "https://[2001:db8::1]/",
            "https://[::1]:8443/x",
            "https://192.168.1.10/",
            "https://παράδειγμα.δοκιμή/",
            "https://xn--hxajbheg2az3al.xn--jxalpdlp/",
            "https://intranet/",
            "https://example.com./",
            "https://sub_domain.example.com/",
            "https://example.com?q=a",
            "https://example.com#frag",
        )
        for (url in allowed) assertEquals(url, NavigationDecision.Allow(url), page(url))
    }

    @Test
    fun controlsAndSpacesAroundAnAddressAndTabsOrNewlinesInsideAreRemovedAsTheStandardDoes() {
        assertEquals(NavigationDecision.Allow("https://example.com/"), page("  \u0000https://exa\tmple.com/\n "))
        assertEquals(NavigationDecision.Allow("https://example.com/a"), page("https://example.com/\r\na"))
    }

    @Test
    fun cleartextIsRefusedAsNotSecure() {
        for (url in listOf("http://example.com", "HTTP://example.com", " http://example.com", "hTtP://x.y", "http:example.com")) {
            assertEquals(url, BlockReason.NOT_SECURE, reason(page(url)))
        }
    }

    @Test
    fun blockedSchemesAreRefusedInAnyCaseAndWithWhitespaceOrControls() {
        val cases = mapOf(
            "intent://scan/#Intent;scheme=zxing;package=com.example;end" to BlockReason.OPENS_ANOTHER_APP,
            " intent://x" to BlockReason.OPENS_ANOTHER_APP,
            "INTENT:#Intent;end" to BlockReason.OPENS_ANOTHER_APP,
            "\u0001intent://x" to BlockReason.OPENS_ANOTHER_APP,
            "JaVaScRiPt:alert(1)" to BlockReason.UNSUPPORTED,
            " javascript:alert(1)" to BlockReason.UNSUPPORTED,
            "java\tscript:alert(1)" to BlockReason.UNSUPPORTED,
            "java\nscript:alert(1)" to BlockReason.UNSUPPORTED,
            "\u0001javascript:alert(1)" to BlockReason.UNSUPPORTED,
            "vbscript:msgbox(1)" to BlockReason.UNSUPPORTED,
            "file:///sdcard/x" to BlockReason.UNSUPPORTED,
            "FILE:///android_asset/index.html" to BlockReason.UNSUPPORTED,
            "content://com.example.provider/x" to BlockReason.UNSUPPORTED,
            "data:text/html,<script>alert(1)</script>" to BlockReason.UNSUPPORTED,
            "DATA:text/html;base64,PHNjcmlwdD4=" to BlockReason.UNSUPPORTED,
            "blob:https://example.com/uuid" to BlockReason.UNSUPPORTED,
            "mailto:someone@example.com" to BlockReason.OPENS_ANOTHER_APP,
            "tel:+302100000000" to BlockReason.OPENS_ANOTHER_APP,
            "sms:+30" to BlockReason.OPENS_ANOTHER_APP,
            "market://details?id=x" to BlockReason.OPENS_ANOTHER_APP,
            "android-app://com.example" to BlockReason.OPENS_ANOTHER_APP,
            "custom-scheme://anything" to BlockReason.OPENS_ANOTHER_APP,
            "chrome://crash" to BlockReason.UNSUPPORTED,
            "about:blank" to BlockReason.UNSUPPORTED,
            "ws://example.com" to BlockReason.UNSUPPORTED,
            "wss://example.com" to BlockReason.UNSUPPORTED,
            "ftp://example.com" to BlockReason.UNSUPPORTED,
            "view-source:https://example.com" to BlockReason.UNSUPPORTED,
        )
        for ((url, expected) in cases) assertEquals(url, expected, reason(page(url)))
    }

    @Test
    fun percentEncodingIsNeverDecodedIntoAnAllowedScheme() {
        for (url in listOf("%6Aavascript:alert(1)", "https%3A//example.com", "%68ttps://example.com", "https://ex%61mple.com/")) {
            assertEquals(url, BlockReason.MALFORMED, reason(page(url)))
        }
    }

    @Test
    fun addressesWithAUserNameOrPasswordAreRefused() {
        for (url in listOf("https://user:pass@example.com/", "https://example.com@evil.example/", "https://@example.com", "https://a@b@c.com")) {
            assertEquals(url, BlockReason.CREDENTIALS_IN_ADDRESS, reason(page(url)))
        }
    }

    @Test
    fun malformedHttpsAddressesAreRefused() {
        val malformed = listOf(
            "https:example.com",
            "https:/example.com",
            "https://",
            "https:///x",
            "https://exa mple.com",
            "https://example.com\\.evil.example/",
            "https:\\\\example.com",
            "https://example..com",
            "https://.example.com",
            "https://example.com:0",
            "https://example.com:65536",
            "https://example.com:",
            "https://example.com:8a",
            "https://[::1",
            "https://[zz]",
            "https://exam<ple.com",
            "https://exam|ple.com",
            "https://exam^ple.com",
            "https://example.com\u202E/",
            "https://exa\u200Bmple.com",
            "https://exa\u0000mple.com",
            "https://example.com/a\u0000b",
            "https://example.com/\u007F",
            "https\uFF1A//example.com",
            "",
            "   ",
            "example.com",
        )
        for (url in malformed) assertEquals(url, BlockReason.MALFORMED, reason(page(url)))
    }

    @Test
    fun overlongAddressesAreRefused() {
        val url = "https://example.com/" + "a".repeat(NavigationPolicy.MAX_URL_LENGTH)
        assertEquals(BlockReason.TOO_LONG, reason(page(url)))
        assertEquals(TypedAddress.Refused(BlockReason.TOO_LONG), NavigationPolicy.forTypedAddress(url))
        val host = "a".repeat(NavigationPolicy.MAX_HOST_LENGTH + 1) + ".com"
        assertEquals(BlockReason.MALFORMED, reason(page("https://$host/")))
    }

    @Test
    fun framesMayAlsoUseTheDocumentsThatPagesBuildFramesFrom() {
        for (url in listOf("about:blank", "ABOUT:BLANK", "about:srcdoc", "data:text/html,x", "blob:https://example.com/x", "https://example.com/")) {
            assertTrue(url, frame(url) is NavigationDecision.Allow)
        }
        assertEquals(BlockReason.NOT_SECURE, reason(frame("http://example.com")))
        assertEquals(BlockReason.OPENS_ANOTHER_APP, reason(frame("intent://x")))
        assertEquals(BlockReason.UNSUPPORTED, reason(frame("javascript:alert(1)")))
        assertEquals(BlockReason.UNSUPPORTED, reason(frame("file:///sdcard/x")))
        assertEquals(BlockReason.UNSUPPORTED, reason(frame("about:config")))
        assertEquals(BlockReason.UNSUPPORTED, reason(frame("about:blank#x")))
    }

    @Test
    fun typedAddressesAreHttpsFirst() {
        val cases = mapOf(
            "example.com" to TypedAddress.Open("https://example.com", upgradedToHttps = false),
            "  Example.com  " to TypedAddress.Open("https://Example.com", upgradedToHttps = false),
            "www.example.com/path?q=a b" to TypedAddress.Open("https://www.example.com/path?q=a b", upgradedToHttps = false),
            "https://example.com/x" to TypedAddress.Open("https://example.com/x", upgradedToHttps = false),
            "http://example.com/x" to TypedAddress.Open("https://example.com/x", upgradedToHttps = true),
            "HTTP://example.com" to TypedAddress.Open("https://example.com", upgradedToHttps = true),
            "example.com:8080/a" to TypedAddress.Open("https://example.com:8080/a", upgradedToHttps = false),
            "localhost:3000" to TypedAddress.Open("https://localhost:3000", upgradedToHttps = false),
            "localhost" to TypedAddress.Open("https://localhost", upgradedToHttps = false),
            "[::1]:8443" to TypedAddress.Open("https://[::1]:8443", upgradedToHttps = false),
            "192.168.1.1" to TypedAddress.Open("https://192.168.1.1", upgradedToHttps = false),
            "παράδειγμα.gr" to TypedAddress.Open("https://παράδειγμα.gr", upgradedToHttps = false),
        )
        for ((typed, expected) in cases) assertEquals(typed, expected, NavigationPolicy.forTypedAddress(typed))
    }

    @Test
    fun typedWordsAreNotAddressesAndEmptyInputIsEmpty() {
        for (typed in listOf("weather", "weather today", "how to cook", "Καιρός σήμερα", "dr. smith", "a..b")) {
            assertEquals(typed, TypedAddress.NotAnAddress, NavigationPolicy.forTypedAddress(typed))
        }
        assertEquals(TypedAddress.Empty, NavigationPolicy.forTypedAddress(""))
        assertEquals(TypedAddress.Empty, NavigationPolicy.forTypedAddress(" \t\n "))
    }

    @Test
    fun typedAddressesThatAreNotWebPagesAreRefused() {
        val cases = mapOf(
            "javascript:alert(1)" to BlockReason.UNSUPPORTED,
            "JAVASCRIPT:alert(1)" to BlockReason.UNSUPPORTED,
            "file:///etc/hosts" to BlockReason.UNSUPPORTED,
            "data:text/html,hi" to BlockReason.UNSUPPORTED,
            "intent://x#Intent;end" to BlockReason.OPENS_ANOTHER_APP,
            "mailto:a@b.example" to BlockReason.OPENS_ANOTHER_APP,
            "tel:123" to BlockReason.OPENS_ANOTHER_APP,
            "https://user:pw@example.com" to BlockReason.CREDENTIALS_IN_ADDRESS,
            "example.com@evil.example" to BlockReason.CREDENTIALS_IN_ADDRESS,
            "http://user@example.com" to BlockReason.CREDENTIALS_IN_ADDRESS,
            "https://exa mple.com" to BlockReason.MALFORMED,
        )
        for ((typed, expected) in cases) assertEquals(typed, TypedAddress.Refused(expected), NavigationPolicy.forTypedAddress(typed))
    }

    @Test
    fun hostOfGivesTheLowerCaseHostOfAllowedAddressesOnly() {
        assertEquals("example.com", NavigationPolicy.hostOf("https://Example.COM:8443/x"))
        assertEquals("[::1]", NavigationPolicy.hostOf("https://[::1]/"))
        assertNull(NavigationPolicy.hostOf("http://example.com"))
        assertNull(NavigationPolicy.hostOf("javascript:alert(1)"))
    }

    @Test
    fun theShownSiteIsTheHostWithoutThePage() {
        assertEquals("www.example.com", NavigationPolicy.shownSite("https://WWW.Example.com/help?from=/other.example#top"))
        assertEquals("localhost:8443", NavigationPolicy.shownSite("https://localhost:8443/"))
        assertEquals("[2001:db8::1]:8443", NavigationPolicy.shownSite("https://[2001:DB8::1]:8443/a"))
        // What the policy refuses is never a page; were it shown all the same, it would be shown as it is.
        assertEquals("http://example.com/a", NavigationPolicy.shownSite("http://example.com/a"))
    }

    /** Anyone can put another website's name in front of their own, so the end is never cut off. */
    @Test
    fun aLongSiteLosesNamesAtItsFrontAndNeverItsEnd() {
        assertEquals(
            "\u2026.sign-in.other-site.org",
            NavigationPolicy.shownSite("https://accounts.example.com.sign-in.other-site.org/accounts.example.com"),
        )
        assertEquals(
            "\u2026.example.other-site.co.uk:8443",
            NavigationPolicy.shownSite("https://www.accounts.bank.example.other-site.co.uk:8443/"),
        )
        // The last three names stay, and stay whole, however long they are.
        val owner = "not-really-the-website-that-it-says-it-is"
        assertEquals("\u2026.$owner.co.uk", NavigationPolicy.shownSite("https://www.$owner.co.uk/"))
        assertEquals("$owner.org", NavigationPolicy.shownSite("https://$owner.org/"))
        assertEquals("www.$owner.org", NavigationPolicy.shownSite("https://www.$owner.org/"))
    }

    /**
     * Fuzzing with generated strings (a fixed seed, so a failure can be reproduced): the policy
     * never throws, allows nothing but https addresses with a clean host, and every typed address
     * it opens is one that it would also allow as a page.
     */
    @Test
    fun fuzzedInputNeverThrowsAndOnlyCleanHttpsAddressesAreAllowed() {
        val random = Random(20261210)
        val pieces = listOf(
            "https", "http", "HTTPS", "javascript", "intent", "file", "data", "content", "about", "blob", ":", "//", "/",
            "\\", "@", "%", "%2F", "%3A", ".", "..", " ", "\t", "\n", "\r", "\u0000", "\u0001", "\u007F", "#", "?", "[", "]",
            "::1", "example", "com", "gr", "παράδειγμα", "\u202E", "\u200B", "\uFEFF", "\uFF1A", "\uFF0F", "a", "Z", "0",
            "8080", "65536", "-", "_", "<", ">", "^", "|", "\"", "'", "😀", "\uD800", "user:pass", "localhost",
        )
        repeat(300_000) {
            val count = random.nextInt(1, 9)
            val input = buildString { repeat(count) { append(pieces[random.nextInt(pieces.size)]) } }
            for (mainFrame in listOf(true, false)) {
                val decision = try {
                    NavigationPolicy.forNavigation(input, mainFrame)
                } catch (error: RuntimeException) {
                    fail("forNavigation threw ${error::class.simpleName} for an input of length ${input.length}")
                    return
                }
                if (decision is NavigationDecision.Allow && mainFrame) assertCleanHttps(input, decision.url)
            }
            val typed = try {
                NavigationPolicy.forTypedAddress(input)
            } catch (error: RuntimeException) {
                fail("forTypedAddress threw ${error::class.simpleName} for an input of length ${input.length}")
                return
            }
            if (typed is TypedAddress.Open) {
                assertCleanHttps(input, typed.url)
                assertEquals(NavigationDecision.Allow(typed.url), page(typed.url))
            }
        }
    }

    private fun assertCleanHttps(input: String, url: String) {
        val message = "input of length ${input.length}"
        assertTrue(message, url.startsWith("https://", ignoreCase = true))
        val authority = url.substring("https://".length).takeWhile { it != '/' && it != '?' && it != '#' }
        assertTrue(message, authority.isNotEmpty())
        assertTrue(message, authority.none { it == '@' || it == '\\' || it == '%' || it.isWhitespace() || it.code < 0x20 || it.code == 0x7F })
        assertTrue(message, url.none { it.code < 0x20 || it.code == 0x7F })
    }
}
