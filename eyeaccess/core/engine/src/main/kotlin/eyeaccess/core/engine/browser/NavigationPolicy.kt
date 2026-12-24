package eyeaccess.core.engine.browser

/**
 * Which web addresses the browser may open (ARCHITECTURE §11, ADR-030).
 *
 * - **Pages** (the main frame): `https` only. Cleartext `http` is refused with an explanation,
 *   addresses that would open another app (`intent:`, `mailto:`, `tel:` and any scheme EyeAccess
 *   does not know) are refused, because another app could leave a gaze user stranded, and local
 *   or script addresses (`file:`, `content:`, `javascript:`, `data:`, `blob:`, `chrome:`, `about:`)
 *   are refused.
 * - **Frames inside a page** may also be `about:blank`, `about:srcdoc`, `data:` or `blob:`: pages
 *   build frames from these, and they stay inside the page. Anything else a page frame asks for
 *   is cancelled silently.
 * - **Typed addresses** are https-first: `example.com` opens `https://example.com`, and a typed
 *   `http://` address is tried as `https://` instead.
 *
 * Parsing follows the WHATWG URL Standard only as far as the policy needs, and errs towards
 * refusing: leading and trailing C0 controls and spaces are removed and tabs and newlines are
 * dropped, as the standard does; the scheme is compared in ASCII lower case; and an https
 * address must have `//`, a host and no user name or password. Backslashes, percent signs,
 * spaces, controls and the other code points the standard forbids in hosts are refused, so the
 * policy never approves an address that WebView would read as a different host.
 *
 * Pure function of its input: no I/O, no Android SDK (rule R-3).
 */
object NavigationPolicy {

    /** Longer addresses are refused. Typed addresses are limited further by the keyboard. */
    const val MAX_URL_LENGTH: Int = 8_192

    /** Longest host accepted: 253 characters, the DNS limit for a name in text form. */
    const val MAX_HOST_LENGTH: Int = 253

    /** They fit on the browser's address button in its normal type, on a small phone too. */
    private const val SITE_SHOWN_CHARS = 24
    private const val NAMES_KEPT = 3

    /** Schemes that ask Android to open another app. Unknown schemes are treated the same way. */
    private val APP_SCHEMES = setOf(
        "intent", "android-app", "market", "mailto", "tel", "sms", "smsto", "mms", "mmsto", "geo",
        "callto", "facetime", "whatsapp", "tg", "skype", "sip", "sips", "maps", "google.navigation",
    )

    /** Local, internal or script content: never a page EyeAccess shows. */
    private val UNSUPPORTED_SCHEMES = setOf(
        "file", "content", "filesystem", "javascript", "vbscript", "data", "blob", "about", "chrome",
        "chrome-extension", "view-source", "android-asset", "android-resource", "resource", "jar", "ws",
        "wss", "ftp",
    )

    /** Frames inside a page may use these besides https. */
    private val FRAME_DOCUMENTS = setOf("about:blank", "about:srcdoc")

    /**
     * Decides a navigation that WebView reports: a link, a script, a redirect or a frame.
     * [isMainFrame] is false for frames inside the page.
     */
    fun forNavigation(url: String, isMainFrame: Boolean): NavigationDecision {
        if (url.length > MAX_URL_LENGTH) return NavigationDecision.Block(BlockReason.TOO_LONG, null)
        val address = normalise(url)
        val scheme = schemeOf(address) ?: return NavigationDecision.Block(BlockReason.MALFORMED, null)
        if (!isMainFrame) {
            if (scheme == "about" && address.lowercase() in FRAME_DOCUMENTS) return NavigationDecision.Allow(address)
            if (scheme == "data" || scheme == "blob") return NavigationDecision.Allow(address)
        }
        return when (scheme) {
            "https" -> checkHttps(address)
            else -> NavigationDecision.Block(reasonFor(scheme), scheme)
        }
    }

    /** Turns what the user typed in the address field into an address to open, https first. */
    fun forTypedAddress(input: String): TypedAddress {
        val address = normalise(input)
        if (address.isEmpty()) return TypedAddress.Empty
        if (address.length > MAX_URL_LENGTH) return TypedAddress.Refused(BlockReason.TOO_LONG)
        val scheme = schemeOf(address)
        return when {
            scheme == "https" -> checkHttps(address).toTyped(upgradedToHttps = false)
            scheme == "http" -> checkHttps("https:" + address.substring("http:".length)).toTyped(upgradedToHttps = true)
            // "example.com:8080/page" parses as the scheme "example.com"; read it as a host and port.
            scheme != null && !looksLikeHostAndPort(address, scheme) -> TypedAddress.Refused(reasonFor(scheme))
            else -> {
                val host = address.substringBefore('/').substringBefore('?').substringBefore('#')
                when {
                    '@' in host && ' ' !in host -> TypedAddress.Refused(BlockReason.CREDENTIALS_IN_ADDRESS)
                    !looksLikeHost(host) -> TypedAddress.NotAnAddress
                    else -> checkHttps("https://$address").toTyped(upgradedToHttps = false)
                }
            }
        }
    }

    /** The host of an address the policy allowed, for display and comparison; null otherwise. */
    fun hostOf(allowedUrl: String): String? = siteOf(allowedUrl)?.first

    /**
     * The website of an address, as the browser shows it: the host, and the port if the address
     * names one. Without "https://", because the policy allows nothing else, and without the page.
     *
     * The end of a host says whose website it is; its front is the owner's free choice, so
     * "www.example.com.another-site.org" belongs to another-site.org. A host longer than
     * [maxChars] therefore loses names at its front, whole ones only, and always keeps the last
     * [NAMES_KEPT]: in "example.co.uk" the owner's name is the third from the end (ADR-030).
     */
    fun shownSite(url: String, maxChars: Int = SITE_SHOWN_CHARS): String {
        val (host, port) = siteOf(url) ?: return DisplayText.clean(url, maxChars)
        val names = host.split('.')
        val dropped = (0..maxOf(0, names.size - NAMES_KEPT)).let { choices ->
            choices.firstOrNull { names.drop(it).joinToString(".").length <= maxChars } ?: choices.last
        }
        val shown = if (dropped == 0) host else "\u2026." + names.drop(dropped).joinToString(".")
        return if (port == null) shown else "$shown:$port"
    }

    private fun siteOf(allowedUrl: String): Pair<String, Int?>? {
        val decision = forNavigation(allowedUrl, isMainFrame = true)
        if (decision !is NavigationDecision.Allow) return null
        val (host, port) = authorityOf(decision.url)?.let(::splitHostAndPort) ?: return null
        return host.lowercase() to port
    }

    /**
     * Removes leading and trailing C0 controls and spaces, then every tab and newline, as the
     * WHATWG URL parser does before it reads a URL.
     */
    internal fun normalise(raw: String): String {
        var start = 0
        var end = raw.length
        while (start < end && raw[start] <= ' ') start++
        while (end > start && raw[end - 1] <= ' ') end--
        val builder = StringBuilder(end - start)
        for (index in start until end) {
            val c = raw[index]
            if (c != '\t' && c != '\n' && c != '\r') builder.append(c)
        }
        return builder.toString()
    }

    /** The scheme in ASCII lower case, or null when the address does not start with one. */
    internal fun schemeOf(address: String): String? {
        if (address.isEmpty() || !address[0].isAsciiLetter()) return null
        for (index in 1 until address.length) {
            val c = address[index]
            if (c == ':') return address.substring(0, index).lowercase()
            if (!(c.isAsciiLetter() || c in '0'..'9' || c == '+' || c == '-' || c == '.')) return null
        }
        return null
    }

    private fun reasonFor(scheme: String): BlockReason = when (scheme) {
        "http" -> BlockReason.NOT_SECURE
        in UNSUPPORTED_SCHEMES -> BlockReason.UNSUPPORTED
        in APP_SCHEMES -> BlockReason.OPENS_ANOTHER_APP
        // An unknown scheme can only be handed to another app, which EyeAccess never does.
        else -> BlockReason.OPENS_ANOTHER_APP
    }

    /** Checks an address that starts with "https:" (any case). */
    private fun checkHttps(address: String): NavigationDecision {
        if (address.length > MAX_URL_LENGTH) return NavigationDecision.Block(BlockReason.TOO_LONG, "https")
        // WebView reports addresses with controls percent-encoded; a raw control means a typed or forged address.
        if (address.any { it.code < 0x20 || it.code == 0x7F }) return NavigationDecision.Block(BlockReason.MALFORMED, "https")
        val authority = authorityOf(address) ?: return NavigationDecision.Block(BlockReason.MALFORMED, "https")
        if ('@' in authority) return NavigationDecision.Block(BlockReason.CREDENTIALS_IN_ADDRESS, "https")
        val (host, _) = splitHostAndPort(authority) ?: return NavigationDecision.Block(BlockReason.MALFORMED, "https")
        if (!validHost(host)) return NavigationDecision.Block(BlockReason.MALFORMED, "https")
        return NavigationDecision.Allow(address)
    }

    /** The authority of an "https://" address, or null when the address is not of that form. */
    private fun authorityOf(address: String): String? {
        val prefix = "https://"
        if (address.length < prefix.length || !address.regionMatches(0, prefix, 0, prefix.length, ignoreCase = true)) return null
        val rest = address.substring(prefix.length)
        val end = rest.indexOfFirst { it == '/' || it == '?' || it == '#' }
        val authority = if (end < 0) rest else rest.substring(0, end)
        return authority.ifEmpty { null }
    }

    /** Splits "host", "host:port", "[v6]" or "[v6]:port"; null when the port is not 1 to 65535. */
    private fun splitHostAndPort(authority: String): Pair<String, Int?>? {
        if (authority.startsWith("[")) {
            val close = authority.indexOf(']')
            if (close < 0) return null
            val host = authority.substring(0, close + 1)
            val rest = authority.substring(close + 1)
            if (rest.isEmpty()) return host to null
            if (!rest.startsWith(":")) return null
            return host to (parsePort(rest.substring(1)) ?: return null)
        }
        val colon = authority.lastIndexOf(':')
        if (colon < 0) return authority to null
        val host = authority.substring(0, colon)
        return host to (parsePort(authority.substring(colon + 1)) ?: return null)
    }

    private fun parsePort(text: String): Int? {
        if (text.isEmpty() || text.length > 5 || !text.all { it in '0'..'9' }) return null
        val port = text.toInt()
        return if (port in 1..65_535) port else null
    }

    private fun validHost(host: String): Boolean {
        if (host.isEmpty() || host.length > MAX_HOST_LENGTH) return false
        if (host.startsWith("[")) {
            // An IPv6 literal: hexadecimal digits, colons and the dots of an embedded IPv4 address.
            val inner = host.removePrefix("[").removeSuffix("]")
            return host.endsWith("]") && inner.isNotEmpty() && inner.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' || it == ':' || it == '.' }
        }
        if (host.any { !allowedInHost(it) }) return false
        // No empty labels, except the single trailing dot of a fully qualified name.
        val labels = host.removeSuffix(".").split('.')
        return labels.none { it.isEmpty() }
    }

    /**
     * Characters allowed in a host name: letters and digits of any script (international domain
     * names are converted by WebView), hyphens, underscores and dots. Everything the WHATWG
     * standard forbids in hosts or domains, every control and formatting character and every
     * space is refused.
     */
    private fun allowedInHost(c: Char): Boolean = when {
        c == '-' || c == '.' || c == '_' -> true
        c.isLetterOrDigit() -> true
        c.isSurrogate() -> true // letters outside the Basic Multilingual Plane; WebView checks them
        else -> false
    }

    private fun looksLikeHost(host: String): Boolean {
        if (host.isEmpty()) return false
        if (host.startsWith("[")) return true
        val name = splitHostAndPort(host)?.first ?: return false
        return name.equals("localhost", ignoreCase = true) || ('.' in name && validHost(name))
    }

    /** "example.com:8080" or "localhost:3000": a host and port typed without a scheme. */
    private fun looksLikeHostAndPort(address: String, scheme: String): Boolean {
        val afterColon = address.substring(scheme.length + 1)
        return ('.' in scheme || scheme == "localhost") && afterColon.firstOrNull()?.let { it in '0'..'9' } == true
    }

    private fun Char.isAsciiLetter(): Boolean = this in 'a'..'z' || this in 'A'..'Z'

    private fun NavigationDecision.toTyped(upgradedToHttps: Boolean): TypedAddress = when (this) {
        is NavigationDecision.Allow -> TypedAddress.Open(url, upgradedToHttps)
        is NavigationDecision.Block -> TypedAddress.Refused(reason)
    }
}

/** The outcome of [NavigationPolicy.forNavigation]. */
sealed interface NavigationDecision {
    /** Open [url] (the address after normalisation). */
    data class Allow(val url: String) : NavigationDecision

    /** Refuse; [scheme] is the address's scheme in lower case, when it had a valid one. */
    data class Block(val reason: BlockReason, val scheme: String?) : NavigationDecision
}

/** Why an address is refused. The browser explains each one to the user. */
enum class BlockReason {
    /** Cleartext http: not secure. */
    NOT_SECURE,

    /** The address would open another app (intent:, mailto:, tel: or an unknown scheme). */
    OPENS_ANOTHER_APP,

    /** Local, internal or script content (file:, content:, javascript:, data:, chrome: ...). */
    UNSUPPORTED,

    /** The address carries a user name or password, a common way to disguise a site. */
    CREDENTIALS_IN_ADDRESS,

    /** Not a valid web address. */
    MALFORMED,

    /** Longer than [NavigationPolicy.MAX_URL_LENGTH]. */
    TOO_LONG,
}

/** The outcome of [NavigationPolicy.forTypedAddress]. */
sealed interface TypedAddress {
    /** Open [url]. [upgradedToHttps] is true when the user typed http:// and https is tried instead. */
    data class Open(val url: String, val upgradedToHttps: Boolean) : TypedAddress

    /** The address is refused for [reason]. */
    data class Refused(val reason: BlockReason) : TypedAddress

    /** Words rather than an address. EyeAccess has no search engine (ADR-030). */
    data object NotAnAddress : TypedAddress

    /** Nothing was typed. */
    data object Empty : TypedAddress
}
