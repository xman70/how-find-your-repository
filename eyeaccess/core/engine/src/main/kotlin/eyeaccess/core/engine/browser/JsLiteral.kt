package eyeaccess.core.engine.browser

/**
 * Turns values into JavaScript source text, for the scripts the browser runs in web pages
 * (ARCHITECTURE §11). Values are never pasted into scripts as raw text: a typed word or a
 * token goes in as a string literal made here.
 */
object JsLiteral {

    /**
     * A double-quoted JavaScript string literal for [value]. Only printable ASCII appears as
     * itself; everything else, quotes, backslashes, line breaks, U+2028 and U+2029 included, is
     * written as a `\uXXXX` escape (one per UTF-16 unit, so characters outside the Basic
     * Multilingual Plane become their surrogate pair). The literal is therefore valid in every
     * JavaScript version and cannot end the string early.
     */
    fun string(value: String): String {
        val out = StringBuilder(value.length + 2)
        out.append('"')
        for (c in value) {
            when {
                c == '"' || c == '\\' || c == '<' || c == '>' -> appendEscape(out, c)
                c.code in 0x20..0x7E -> out.append(c)
                else -> appendEscape(out, c)
            }
        }
        out.append('"')
        return out.toString()
    }

    private fun appendEscape(out: StringBuilder, c: Char) {
        out.append("\\u")
        val hex = c.code.toString(16)
        repeat(4 - hex.length) { out.append('0') }
        out.append(hex)
    }
}
