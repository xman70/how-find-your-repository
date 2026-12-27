package eyeaccess.core.engine.keyboard

import eyeaccess.core.engine.keyboard.KeyboardRoom.Texts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** TEST_PLAN TP-UNIT-21: the keys always keep room, and the texts adapt to what is left. */
class KeyboardRoomTest {

    /** Two controls of 88 with the field's name beside the second, the typed text (32 a line and 32 around it) and the line of state (30 and 8). */
    private fun height(texts: Texts): Float =
        2 * 88f + texts.lines * 32f * texts.type + 32f + if (texts.state) 30f * texts.type + 8f else 0f

    /** The same, but the field's name has a line of its own (34 and 8), as beside the keys. */
    private fun heightWithName(texts: Texts): Float = height(texts) + if (texts.labels) 34f * texts.type + 8f else 0f

    @Test
    fun twoRowsOfKeysAreKept() {
        assertEquals(300f, KeyboardRoom.forKeys(height = 700f, pitch = 150f, leastTexts = 250f), 0f)
        assertEquals("Small keys still get two fifths of the window", 280f, KeyboardRoom.forKeys(700f, 75f, 250f), 0.01f)
        assertEquals("The texts can spare the second row", 320f, KeyboardRoom.forKeys(570f, 160f, 250f), 0f)
        assertEquals("They cannot, and both get half", 280f, KeyboardRoom.forKeys(560f, 160f, 250f), 0f)
        assertEquals("Keys come before texts", 120f, KeyboardRoom.forKeys(300f, 60f, 250f), 0.01f)
    }

    @Test
    fun withRoomNothingChanges() {
        assertEquals(Texts(2, 1f), KeyboardRoom.texts(room = 400f, largestType = 1f, mostLines = 2, ::height))
        assertEquals(Texts(2, 2f), KeyboardRoom.texts(room = 500f, largestType = 2f, mostLines = 2, ::height))
    }

    @Test
    fun thePreviewGivesUpALineBeforeTheTypeGetsSmaller() {
        assertEquals(Texts(1, 2f), KeyboardRoom.texts(room = 350f, largestType = 2f, mostLines = 2, ::height))
        val smaller = KeyboardRoom.texts(room = 300f, largestType = 2f, mostLines = 2, ::height)
        assertEquals(1, smaller.lines)
        assertTrue("The type is ${smaller.type}", smaller.type in 1.2f..1.4f)
        assertTrue(smaller.labels && smaller.state)
        assertTrue(height(smaller) <= 300f)
    }

    @Test
    fun theLabelsGoFirstAndOnlyWhereThatHelps() {
        assertEquals(Texts(1, 1f, labels = false), KeyboardRoom.texts(room = 280f, largestType = 2f, mostLines = 2, ::heightWithName))
        assertEquals(Texts(1, 1f, labels = false, state = false), KeyboardRoom.texts(room = 245f, largestType = 2f, mostLines = 2, ::heightWithName))
        assertEquals("Beside Speak the name takes no height", Texts(1, 1f, state = false), KeyboardRoom.texts(250f, 2f, 2, ::height))
        assertEquals("Nothing fits", Texts(1, 1f, labels = false, state = false), KeyboardRoom.texts(10f, 1.5f, 2, ::height))
    }

    @Test
    fun typeSmallerThanNormalStaysAsItIs() {
        assertEquals(Texts(1, 0.85f), KeyboardRoom.texts(room = 272f, largestType = 0.85f, mostLines = 2, ::height))
        assertEquals(Texts(1, 0.85f, state = false), KeyboardRoom.texts(room = 240f, largestType = 0.85f, mostLines = 2, ::height))
    }
}
