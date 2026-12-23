package eyeaccess.app.notices

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NoticeTextTest {

    private val line = "================="

    @Test
    fun aFileWithoutSectionLinesIsOneSection() {
        assertEquals(listOf(NoticeSection("", 0, 2)), NoticeText.sections(sequenceOf("Apache License", "Version 2.0")))
        assertEquals(emptyList<NoticeSection>(), NoticeText.sections(emptySequence()))
    }

    @Test
    fun sectionsStartAtTheNameUnderASectionLine() {
        val lines = listOf("Privacy notice", "", line, "Abseil", "licence A", "", line, "zlib ", "licence Z")
        val sections = NoticeText.sections(lines.asSequence())
        assertEquals(
            listOf(NoticeSection("", 0, 2), NoticeSection("Abseil", 3, 3), NoticeSection("zlib", 7, 2)),
            sections,
        )
        assertEquals(listOf("zlib ", "licence Z"), lines.drop(sections[2].firstLine).take(sections[2].lineCount))
    }

    @Test
    fun aSectionLineWithoutANameIsText() {
        val sections = NoticeText.sections(sequenceOf(line, "One", "text", line, "", "more", line))
        assertEquals(listOf(NoticeSection("One", 1, 6)), sections)
    }

    @Test
    fun otherRulersAreText() {
        val lines = sequenceOf(line, "One", "=".repeat(18), "not a name", "  $line", "nor this")
        assertEquals(listOf(NoticeSection("One", 1, 5)), NoticeText.sections(lines))
    }

    @Test
    fun aShortTextIsOnePartWithoutBlankEdges() {
        assertEquals(listOf("  Title\n\ntext"), NoticeText.parts(listOf("", "  Title", "", "text", "", " ")))
        assertEquals(emptyList<String>(), NoticeText.parts(listOf("", " ")))
        assertEquals(emptyList<String>(), NoticeText.parts(emptyList()))
    }

    @Test
    fun partsBreakBetweenParagraphs() {
        val paragraph = List(24) { "line $it" } + ""
        val parts = NoticeText.parts(paragraph + paragraph + paragraph)
        assertEquals(listOf(49, 24), parts.map { it.lines().size })
    }

    @Test
    fun partsStayWithinTheirSizeAndKeepEveryWord() {
        val source = buildList {
            repeat(500) { add("word$it ".repeat(it % 40)) }
            add("x".repeat(3 * NoticeText.PART_CHARACTERS + 17))
            repeat(130) { add("tail$it") }
        }
        val parts = NoticeText.parts(source)
        for (part in parts) {
            assertTrue("${part.length} characters", part.length <= NoticeText.PART_CHARACTERS)
            assertTrue("${part.lines().size} lines", part.lines().size <= NoticeText.PART_LINES)
            assertTrue(part.isNotBlank())
        }
        fun letters(texts: List<String>) = texts.joinToString("").filterNot(Char::isWhitespace)
        assertEquals(letters(source), letters(parts))
    }
}
