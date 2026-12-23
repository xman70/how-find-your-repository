package eyeaccess.app.notices

/** A named section of a long notice file. Lines are counted from 0. */
data class NoticeSection(val name: String, val firstLine: Int, val lineCount: Int)

/** What a notice file, or one section of it, looks like on screen. */
sealed interface NoticeContent {
    /** Text to read, cut into [parts] that each fit on a few screens. */
    data class Reading(val parts: List<String>) : NoticeContent

    /** The table of contents of a file with named sections. */
    data class Contents(val sections: List<NoticeSection>) : NoticeContent
}

/**
 * Prepares licence and notice texts for the screen. MediaPipe's notice alone has more than 58,000
 * lines about 287 projects, too long for one screen: it gets a table of contents, and every text
 * is cut into parts. Nothing of a text is left out or changed; only blank lines at the edges of a
 * part are dropped.
 */
object NoticeText {

    /** The line that MediaPipe's notice puts above the name of each project. */
    private val SectionLine = "=".repeat(17)

    const val PART_LINES = 60
    const val PART_CHARACTERS = 4_000

    /**
     * The named sections of a file. What comes before the first name is a section without a name.
     * A file without section lines gives one section or, if it is empty, none.
     */
    fun sections(lines: Sequence<String>): List<NoticeSection> {
        val sections = mutableListOf<NoticeSection>()
        var name = ""
        var first = 0
        var count = 0
        var afterSectionLine = false
        for (line in lines) {
            if (afterSectionLine && line.isNotBlank()) {
                // The section line itself, one line back, ends the section before it.
                if (count - 1 > first) sections += NoticeSection(name, first, count - 1 - first)
                name = line.trim()
                first = count
            }
            afterSectionLine = line == SectionLine
            count++
        }
        if (count > first) sections += NoticeSection(name, first, count - first)
        return sections
    }

    /** The lines as parts of at most [PART_LINES] lines and [PART_CHARACTERS] characters. */
    fun parts(lines: List<String>): List<String> {
        val parts = mutableListOf<String>()
        val part = mutableListOf<String>()
        var characters = 0

        fun close(size: Int) {
            val text = part.take(size).dropWhile(String::isBlank).dropLastWhile(String::isBlank)
            if (text.isNotEmpty()) parts += text.joinToString("\n")
            val rest = part.drop(size)
            part.clear()
            part += rest
            characters = rest.sumOf { it.length + 1 }
        }

        for (line in lines.flatMap { it.chunked(PART_CHARACTERS).ifEmpty { listOf("") } }) {
            if (part.size == PART_LINES || (part.isNotEmpty() && characters + line.length > PART_CHARACTERS)) {
                // Prefer to break between paragraphs, if there is a blank line in the second half.
                val blank = part.indexOfLast(String::isBlank)
                close(if (blank >= part.size / 2) blank + 1 else part.size)
                // A long line may still not fit beside the lines that were kept.
                if (part.isNotEmpty() && characters + line.length > PART_CHARACTERS) close(part.size)
            }
            part += line
            characters += line.length + 1
        }
        close(part.size)
        return parts
    }
}
