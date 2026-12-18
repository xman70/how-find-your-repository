package eyeaccess.feature.settings

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

/** Locale-aware formatting of the dwell time and the scanning step (ARCHITECTURE.md §12, localisation). */
class DwellTimeFormatTest {

    private val greek = Locale.forLanguageTag("el-GR")

    @Test
    fun englishUsesADecimalPoint() {
        assertEquals("1.0", formatDwellSeconds(1_000, Locale.ENGLISH))
        assertEquals("0.4", formatDwellSeconds(400, Locale.ENGLISH))
        assertEquals("3.0", formatDwellSeconds(3_000, Locale.ENGLISH))
    }

    @Test
    fun greekUsesADecimalComma() {
        assertEquals("1,0", formatDwellSeconds(1_000, greek))
        assertEquals("0,4", formatDwellSeconds(400, greek))
        assertEquals("2,7", formatDwellSeconds(2_700, greek))
    }

    @Test
    fun scanningStepsKeepTheirQuarterSeconds() {
        assertEquals("1.5", formatStepSeconds(1_500, Locale.ENGLISH))
        assertEquals("1.75", formatStepSeconds(1_750, Locale.ENGLISH))
        assertEquals("0.5", formatStepSeconds(500, Locale.ENGLISH))
        assertEquals("5.0", formatStepSeconds(5_000, Locale.ENGLISH))
        assertEquals("1,25", formatStepSeconds(1_250, greek))
        assertEquals("2,0", formatStepSeconds(2_000, greek))
    }
}
