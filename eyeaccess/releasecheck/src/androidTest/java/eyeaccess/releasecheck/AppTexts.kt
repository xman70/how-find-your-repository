package eyeaccess.releasecheck

import android.util.Xml
import androidx.test.platform.app.InstrumentationRegistry
import org.xmlpull.v1.XmlPullParser
import java.util.Locale

/**
 * The app's texts in one language, as they are written in the modules' string files. The build
 * copies those files into this test APK (releasecheck/build.gradle.kts).
 */
internal class AppTexts private constructor(val language: String, private val texts: Map<String, String>) {

    private val locale: Locale = Locale.forLanguageTag(language)

    /** The text called [name], with its placeholders filled in when [arguments] are given. */
    operator fun get(name: String, vararg arguments: Any): String {
        val text = requireNotNull(texts[name]) { "There is no text called $name" }
        return if (arguments.isEmpty()) text else String.format(locale, text, *arguments)
    }

    /** The part of the text before its first placeholder. */
    fun beginning(name: String): String = get(name).substringBefore('%')

    companion object {
        const val ENGLISH = "en"
        const val GREEK = "el"

        /** The texts in [language]. A text that is not translated is the English one, as in the app. */
        fun load(language: String): AppTexts {
            val texts = HashMap(read(ENGLISH))
            if (language != ENGLISH) texts.putAll(read(language))
            return AppTexts(language, texts)
        }

        private fun read(language: String): Map<String, String> {
            val assets = InstrumentationRegistry.getInstrumentation().context.assets
            val folder = "texts/$language"
            val files = assets.list(folder).orEmpty()
            check(files.isNotEmpty()) { "The test APK has no texts in $folder" }
            val texts = HashMap<String, String>()
            for (file in files) {
                assets.open("$folder/$file").use { stream ->
                    val parser = Xml.newPullParser()
                    parser.setInput(stream, null)
                    while (parser.next() != XmlPullParser.END_DOCUMENT) {
                        // Plurals are left out: no test needs one.
                        if (parser.eventType != XmlPullParser.START_TAG || parser.name != "string") continue
                        val name = parser.getAttributeValue(null, "name")
                        val earlier = texts.put(name, unescape(parser.nextText()))
                        check(earlier == null) { "Two modules have a text called $name" }
                    }
                }
            }
            return texts
        }

        /** What Android makes of the text of a string resource: white space, escapes and quotes. */
        private fun unescape(raw: String): String {
            val text = raw.trim().replace(Regex("\\s+"), " ")
            val result = StringBuilder()
            var index = 0
            while (index < text.length) {
                val char = text[index]
                if (char == '\\' && index + 1 < text.length) {
                    when (val next = text[index + 1]) {
                        'n' -> result.append('\n')
                        't' -> result.append('\t')
                        'u' -> {
                            result.append(text.substring(index + 2, index + 6).toInt(16).toChar())
                            index += 4
                        }
                        else -> result.append(next)
                    }
                    index += 2
                } else {
                    if (char != '"') result.append(char)
                    index++
                }
            }
            return result.toString()
        }
    }
}
