package eyeaccess.core.data.settings

import androidx.datastore.core.CorruptionException
import eyeaccess.core.model.AppSettings
import eyeaccess.core.model.FacialGesture
import eyeaccess.core.model.GestureSensitivity
import eyeaccess.core.model.HeadCentre
import eyeaccess.core.model.PointerMode
import eyeaccess.core.model.SelectionMode
import eyeaccess.core.model.TargetScale
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/** TEST_PLAN TP-UNIT-10: settings serialisation, schema version and corruption. */
class SettingsCodecTest {

    @Test
    fun roundTripPreservesEverySetting() {
        val settings = AppSettings(
            onboardingCompleted = true,
            dwellTimeMillis = 1_700,
            targetScale = TargetScale.EXTRA_LARGE,
            highContrast = false,
            reducedMotion = true,
            settingsWereReset = true,
            eyeControlEnabled = false,
            safeBrowsingEnabled = true,
            pointerMode = PointerMode.HEAD,
            selectionMode = SelectionMode.SCANNING,
            scanStepMillis = 2_250,
            headRangeDegrees = 25,
            headCentre = HeadCentre(yawRadians = 0.05, pitchRadians = -0.12),
            driftCorrectionEnabled = true,
            restReminderMinutes = 45,
            speechEnabled = true,
            gestureSwitch = FacialGesture.RAISE_EYEBROWS,
            gestureSensitivity = GestureSensitivity.HIGH,
            pursuitPanelEnabled = true,
        )
        val decoded = SettingsCodec.decode(SettingsCodec.encode(SettingsDocument.fromModel(settings)))
        assertEquals(settings, decoded.toModel())
    }

    @Test
    fun aPhaseFiveDocumentKeepsDwellWithEyeGazeAndEveryNewOptionOff() {
        val document = SettingsCodec.decode(
            """{"schemaVersion":1,"onboardingCompleted":true,"dwellTimeMillis":1200,"targetScale":"LARGE",""" +
                """"highContrast":true,"reducedMotion":false,"settingsWereReset":false,""" +
                """"eyeControlEnabled":true,"safeBrowsingEnabled":false}""",
        )
        val settings = document.toModel()
        // Phase 6 (ADR-036 to ADR-041): an existing user keeps eye gaze with dwell, and nothing new turns on.
        assertEquals(PointerMode.EYES, settings.pointerMode)
        assertEquals(SelectionMode.DWELL, settings.selectionMode)
        assertNull(settings.headCentre)
        assertFalse(settings.driftCorrectionEnabled)
        assertEquals(0, settings.restReminderMinutes)
        assertFalse(settings.speechEnabled)
        assertEquals(FacialGesture.OFF, settings.gestureSwitch)
        assertFalse(settings.pursuitPanelEnabled)
        assertEquals(1_200, settings.dwellTimeMillis)
    }

    @Test
    fun unknownPhaseSixNamesFallBackToTheDefaults() {
        val settings = SettingsCodec.decode(
            """{"pointerMode":"FEET","selectionMode":"TELEPATHY","gestureSwitch":"WINK","gestureSensitivity":"MAX"}""",
        ).toModel()
        assertEquals(PointerMode.EYES, settings.pointerMode)
        assertEquals(SelectionMode.DWELL, settings.selectionMode)
        assertEquals(FacialGesture.OFF, settings.gestureSwitch)
        assertEquals(GestureSensitivity.MEDIUM, settings.gestureSensitivity)
    }

    @Test
    fun aHeadCentreNeedsBothAngles() {
        assertNull(SettingsCodec.decode("""{"headCentreYaw":0.1}""").toModel().headCentre)
        assertNull(SettingsCodec.decode("""{"headCentrePitch":0.1}""").toModel().headCentre)
        assertEquals(
            HeadCentre(0.1, -0.2),
            SettingsCodec.decode("""{"headCentreYaw":0.1,"headCentrePitch":-0.2}""").toModel().headCentre,
        )
    }

    @Test
    fun phaseSixNumbersAreNormalisedOnRead() {
        val settings = SettingsCodec.decode(
            """{"scanStepMillis":99999,"headRangeDegrees":17,"restReminderMinutes":5}""",
        ).toModel()
        assertEquals(5_000, settings.scanStepMillis)
        assertEquals(15, settings.headRangeDegrees)
        assertEquals(10, settings.restReminderMinutes)
        assertEquals(0, SettingsCodec.decode("""{"restReminderMinutes":-3}""").toModel().restReminderMinutes)
    }

    @Test
    fun emptyObjectTakesDefaultsAsSchemaVersionOne() {
        val document = SettingsCodec.decode("{}")
        assertEquals(1, document.schemaVersion)
        assertEquals(AppSettings.DEFAULT, document.toModel())
    }

    @Test
    fun unknownKeysFromANewerVersionAreIgnored() {
        val document = SettingsCodec.decode("""{"schemaVersion":7,"futureFeature":true,"dwellTimeMillis":1500}""")
        assertEquals(7, document.schemaVersion)
        assertEquals(1_500, document.toModel().dwellTimeMillis)
    }

    @Test
    fun aPhaseThreeDocumentKeepsEyeControlOn() {
        val document = SettingsCodec.decode(
            """{"schemaVersion":1,"onboardingCompleted":true,"dwellTimeMillis":1000,"targetScale":"LARGE",""" +
                """"highContrast":true,"reducedMotion":false,"settingsWereReset":false}""",
        )
        assertTrue(document.toModel().eyeControlEnabled)
        // Phase 5: a document from before the browser keeps Safe Browsing off (ADR-032).
        assertFalse(document.toModel().safeBrowsingEnabled)
    }

    @Test
    fun unknownTargetScaleFallsBackToTheDefault() {
        val document = SettingsCodec.decode("""{"targetScale":"GIGANTIC"}""")
        assertEquals(AppSettings.DEFAULT.targetScale, document.toModel().targetScale)
    }

    @Test
    fun outOfRangeDwellTimeIsClampedOnRead() {
        assertEquals(3_000, SettingsCodec.decode("""{"dwellTimeMillis":99999}""").toModel().dwellTimeMillis)
        assertEquals(400, SettingsCodec.decode("""{"dwellTimeMillis":-5}""").toModel().dwellTimeMillis)
    }

    @Test
    fun storedDocumentIsVersionedAndHoldsOnlySettings() {
        // TP-PRIV-03 at unit level: the only stored keys are the settings themselves.
        val keys = Json.parseToJsonElement(SettingsCodec.encode(SettingsDocument())).jsonObject.keys
        assertEquals(
            setOf(
                "schemaVersion",
                "onboardingCompleted",
                "dwellTimeMillis",
                "targetScale",
                "highContrast",
                "reducedMotion",
                "settingsWereReset",
                "eyeControlEnabled",
                "safeBrowsingEnabled",
                "pointerMode",
                "selectionMode",
                "scanStepMillis",
                "headRangeDegrees",
                "headCentreYaw",
                "headCentrePitch",
                "driftCorrectionEnabled",
                "restReminderMinutes",
                "speechEnabled",
                "gestureSwitch",
                "gestureSensitivity",
                "pursuitPanelEnabled",
            ),
            keys,
        )
        assertTrue(SettingsCodec.encode(SettingsDocument()).contains("\"schemaVersion\":1"))
    }

    @Test
    fun malformedOrMistypedDocumentsAreRejected() {
        for (text in listOf("", "{", "[]", """{"dwellTimeMillis":"fast"}""", "not json at all")) {
            try {
                SettingsCodec.decode(text)
                fail("decoding must fail for: $text")
            } catch (expected: IllegalArgumentException) {
                // kotlinx.serialization reports decoding errors as IllegalArgumentException.
            }
        }
    }

    @Test
    fun serializerReportsCorruptionWithoutFileContent() {
        val secretLookingContent = "{ broken but contains SECRET-123"
        try {
            runBlocking { SettingsSerializer.readFrom(ByteArrayInputStream(secretLookingContent.encodeToByteArray())) }
            fail("a corrupted file must raise CorruptionException")
        } catch (expected: CorruptionException) {
            assertTrue(expected.message.orEmpty().contains("could not be decoded"))
            assertTrue("file content must not leak into messages", !expected.message.orEmpty().contains("SECRET"))
        }
    }

    @Test
    fun serializerWritesWhatItReads() {
        val document = SettingsDocument(onboardingCompleted = true, dwellTimeMillis = 800)
        val bytes = ByteArrayOutputStream().also { runBlocking { SettingsSerializer.writeTo(document, it) } }.toByteArray()
        val read = runBlocking { SettingsSerializer.readFrom(ByteArrayInputStream(bytes)) }
        assertEquals(document, read)
    }
}
