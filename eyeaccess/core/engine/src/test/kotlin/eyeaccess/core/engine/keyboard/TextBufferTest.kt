package eyeaccess.core.engine.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextBufferTest {

    @Test
    fun appendAndBackspaceEditTheEnd() {
        val buffer = TextBuffer("ab")
        assertTrue(buffer.append('c'))
        assertEquals("abc", buffer.text)
        assertEquals(3, buffer.length)
        assertEquals('c', buffer.lastChar())
        assertTrue(buffer.backspace())
        assertTrue(buffer.backspace())
        assertTrue(buffer.backspace())
        assertTrue(buffer.isEmpty())
        assertNull(buffer.lastChar())
        assertFalse(buffer.backspace())
    }

    @Test
    fun theMaximumLengthIsKept() {
        val buffer = TextBuffer("abc", maxLength = 4)
        assertTrue(buffer.append('d'))
        assertFalse(buffer.append('e'))
        assertEquals("abcd", buffer.text)
        assertFalse(buffer.replaceCurrentWord("abcde"))
        assertEquals("abcd", buffer.text)
        assertTrue(buffer.replaceCurrentWord("wxyz"))
        assertEquals("wxyz", buffer.text)
    }

    @Test(expected = IllegalArgumentException::class)
    fun anInitialTextLongerThanTheMaximumIsRefused() {
        TextBuffer("abc", maxLength = 2)
    }

    @Test
    fun backspaceRemovesASurrogatePairWhole() {
        val face = String(Character.toChars(0x1F600))
        val buffer = TextBuffer("a$face")
        assertEquals(3, buffer.length)
        buffer.backspace()
        assertEquals("a", buffer.text)
    }

    @Test
    fun theCurrentWordIsTheLettersAndApostrophesAtTheEnd() {
        assertEquals("wor", TextBuffer("hello wor").currentWord())
        assertEquals("don't", TextBuffer("I don't").currentWord())
        assertEquals("don" + Char(0x2019) + "t", TextBuffer("I don" + Char(0x2019) + "t").currentWord())
        assertEquals("", TextBuffer("hello ").currentWord())
        assertEquals("", TextBuffer("hello.").currentWord())
        assertEquals("", TextBuffer("").currentWord())
        assertEquals("καλη", TextBuffer("πολύ καλη").currentWord())
    }

    @Test
    fun replacingTheCurrentWordKeepsTheRest() {
        val buffer = TextBuffer("hello wor")
        assertTrue(buffer.replaceCurrentWord("world"))
        assertEquals("hello world", buffer.text)
        val empty = TextBuffer("hello ")
        assertTrue(empty.replaceCurrentWord("there"))
        assertEquals("hello there", empty.text)
    }

    @Test
    fun clearEmptiesTheText() {
        val buffer = TextBuffer("something")
        buffer.clear()
        assertTrue(buffer.isEmpty())
    }

    @Test
    fun finishLeavesEnglishTextAlone() {
        val buffer = TextBuffer("this is ")
        buffer.append('s')
        assertEquals("this is s", buffer.finish())
    }

    @Test
    fun toStringRevealsOnlyTheLength() {
        val buffer = TextBuffer("secret words")
        assertFalse(buffer.toString().contains("secret"))
        assertTrue(buffer.toString().contains("12"))
    }
}
