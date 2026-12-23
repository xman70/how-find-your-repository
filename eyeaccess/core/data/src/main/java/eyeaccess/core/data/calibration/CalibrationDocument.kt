package eyeaccess.core.data.calibration

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import eyeaccess.core.model.AxisModel
import eyeaccess.core.model.CalibrationProfile
import eyeaccess.core.model.DisplayRotation
import eyeaccess.core.model.GazeModel
import eyeaccess.core.model.IrisPoint
import eyeaccess.core.model.ModelTerms
import eyeaccess.core.model.OutputCorrection
import eyeaccess.core.model.ScreenGeometry
import eyeaccess.core.model.StoredProfiles
import eyeaccess.core.model.ValidationSummary
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.io.OutputStream

/**
 * The stored form of calibration profiles: model parameters and summary numbers only.
 *
 * Nothing here can reconstruct an image, a landmark or anything the user looked at: the
 * calibration samples themselves are discarded once the model is fitted (ARCHITECTURE §14).
 * The document is versioned; a version this build does not know is treated as damaged and
 * replaced, so a stale or foreign model can never drive the pointer.
 */
@Serializable
internal data class CalibrationDocument(
    val schemaVersion: Int = SCHEMA_VERSION,
    val profiles: List<ProfileDocument> = emptyList(),
    val profilesWereReset: Boolean = false,
) {
    fun toModel(): StoredProfiles {
        require(schemaVersion == SCHEMA_VERSION) { "Unsupported calibration schema" }
        val byRotation = profiles.map { it.toModel() }.associateBy { it.screen.rotation }
        require(byRotation.size == profiles.size) { "Two profiles for one rotation" }
        return StoredProfiles(byRotation, profilesWereReset)
    }

    companion object {
        const val SCHEMA_VERSION = 1

        fun fromModel(stored: StoredProfiles) = CalibrationDocument(
            profiles = stored.byRotation.values.sortedBy { it.screen.rotation.ordinal }.map(ProfileDocument::fromModel),
            profilesWereReset = stored.profilesWereReset,
        )
    }
}

@Serializable
internal data class AxisDocument(
    val terms: String,
    val lambda: Double,
    val means: List<Double>,
    val scales: List<Double>,
    val coefficients: List<Double>,
    val crossValidationRmsPx: Double,
) {
    fun toModel() = AxisModel(ModelTerms.valueOf(terms), lambda, means, scales, coefficients, crossValidationRmsPx)

    companion object {
        fun fromModel(m: AxisModel) = AxisDocument(m.terms.name, m.lambda, m.means, m.scales, m.coefficients, m.crossValidationRmsPx)
    }
}

@Serializable
internal data class ProfileDocument(
    val widthPx: Int,
    val heightPx: Int,
    val pixelsPerInch: Double,
    val rotation: String,
    val iris: String,
    val x: AxisDocument,
    val y: AxisDocument,
    val correction: List<Double>,
    val opennessBaseline: Double,
    val validation: SummaryDocument,
    val createdAtEpochMillis: Long,
    val appVersion: String,
    val quickRecalibrated: Boolean = false,
) {
    fun toModel(): CalibrationProfile {
        require(correction.size == 6) { "The correction needs six values" }
        require(opennessBaseline.isFinite() && opennessBaseline > 0.0) { "Invalid openness baseline" }
        val (ax, bx, cx, ay, by, cy) = correction
        return CalibrationProfile(
            screen = ScreenGeometry(widthPx, heightPx, pixelsPerInch, DisplayRotation.valueOf(rotation)),
            model = GazeModel(IrisPoint.valueOf(iris), x.toModel(), y.toModel(), OutputCorrection(ax, bx, cx, ay, by, cy)),
            opennessBaseline = opennessBaseline,
            validation = validation.toModel(),
            createdAtEpochMillis = createdAtEpochMillis,
            appVersion = appVersion,
            quickRecalibrated = quickRecalibrated,
        )
    }

    companion object {
        fun fromModel(p: CalibrationProfile) = ProfileDocument(
            widthPx = p.screen.widthPx,
            heightPx = p.screen.heightPx,
            pixelsPerInch = p.screen.pixelsPerInch,
            rotation = p.screen.rotation.name,
            iris = p.model.iris.name,
            x = AxisDocument.fromModel(p.model.x),
            y = AxisDocument.fromModel(p.model.y),
            correction = with(p.model.correction) { listOf(ax, bx, cx, ay, by, cy) },
            opennessBaseline = p.opennessBaseline,
            validation = SummaryDocument.fromModel(p.validation),
            createdAtEpochMillis = p.createdAtEpochMillis,
            appVersion = p.appVersion,
            quickRecalibrated = p.quickRecalibrated,
        )
    }
}

private operator fun <T> List<T>.component6(): T = this[5]

@Serializable
internal data class SummaryDocument(
    val targetCount: Int,
    val validTargetCount: Int,
    val medianOffsetCm: Double,
    val meanOffsetCm: Double,
    val medianOffsetDegrees: Double? = null,
    val meanOffsetDegrees: Double? = null,
    val precisionRmsCm: Double,
    val rawPrecisionRmsCm: Double,
    val precisionRmsDegrees: Double? = null,
    val dataLoss: Double,
    val viewingDistanceCm: Double? = null,
    val regionOffsetsCm: List<Double?>,
    val recommendedPitchCm: Double,
) {
    fun toModel() = ValidationSummary(
        targetCount, validTargetCount, medianOffsetCm, meanOffsetCm, medianOffsetDegrees, meanOffsetDegrees,
        precisionRmsCm, rawPrecisionRmsCm, precisionRmsDegrees, dataLoss, viewingDistanceCm, regionOffsetsCm, recommendedPitchCm,
    )

    companion object {
        fun fromModel(s: ValidationSummary) = SummaryDocument(
            s.targetCount, s.validTargetCount, s.medianOffsetCm, s.meanOffsetCm, s.medianOffsetDegrees, s.meanOffsetDegrees,
            s.precisionRmsCm, s.rawPrecisionRmsCm, s.precisionRmsDegrees, s.dataLoss, s.viewingDistanceCm, s.regionOffsetsCm, s.recommendedPitchCm,
        )
    }
}

/** Encodes and decodes [CalibrationDocument]; decoding also validates every stored model. */
internal object CalibrationCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(document: CalibrationDocument): String = json.encodeToString(CalibrationDocument.serializer(), document)

    /** Throws IllegalArgumentException when the text is not a valid, supported document. */
    fun decode(text: String): CalibrationDocument =
        json.decodeFromString(CalibrationDocument.serializer(), text).also { it.toModel() }
}

internal object CalibrationSerializer : Serializer<CalibrationDocument> {
    override val defaultValue: CalibrationDocument = CalibrationDocument()

    override suspend fun readFrom(input: InputStream): CalibrationDocument {
        val text = input.readBytes().decodeToString()
        return try {
            CalibrationCodec.decode(text)
        } catch (_: IllegalArgumentException) {
            // Includes kotlinx.serialization's SerializationException. Its message can quote the
            // file, so it is not passed on, not even as the cause.
            throw CorruptionException("The calibration file could not be decoded.")
        }
    }

    override suspend fun writeTo(t: CalibrationDocument, output: OutputStream) {
        output.write(CalibrationCodec.encode(t).encodeToByteArray())
    }
}
