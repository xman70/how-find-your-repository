package eyeaccess.core.engine.gaze

import eyeaccess.core.model.IrisPoint
import eyeaccess.core.model.ModelTerms
import eyeaccess.core.model.ScreenPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/** TP-UNIT-02: the ridge gaze model on synthetic features with a known answer. */
class GazeModelFitterTest {

    private val linear: (Double, Double) -> ScreenPoint = { u, v -> ScreenPoint((500 + 2000 * u).toFloat(), (1000 + 4000 * v).toFloat()) }
    private val quadratic: (Double, Double) -> ScreenPoint = { u, v ->
        ScreenPoint((500 + 2000 * u + 3000 * u * u).toFloat(), (1000 + 4000 * v - 2000 * v * v + 1000 * u * v).toFloat())
    }

    private fun success(result: FitResult): FitResult.Success {
        assertTrue("Expected success, got $result", result is FitResult.Success)
        return result as FitResult.Success
    }

    private fun error(model: eyeaccess.core.model.GazeModel, mapping: (Double, Double) -> ScreenPoint, u: Double, v: Double): Double {
        val predicted = GazeModelEvaluator.predict(model, GazeFixtures.features(u, v))!!
        val truth = mapping(u, v)
        return hypot((predicted.x - truth.x).toDouble(), (predicted.y - truth.y).toDouble())
    }

    @Test
    fun recoversALinearMappingWithoutNoise() {
        val result = success(GazeModelFitter.fit(GazeFixtures.calibrationSamples(10, 0.0, mapping = linear)))
        for ((u, v) in listOf(0.0 to 0.0, 0.13 to -0.07, -0.18 to 0.19)) {
            assertTrue("error at ($u, $v)", error(result.model, linear, u, v) < 2.0)
        }
        assertEquals(ModelTerms.LINEAR, result.model.x.terms)
        assertEquals(ModelTerms.LINEAR, result.model.y.terms)
    }

    @Test
    fun recoversAQuadraticMappingWithNoiseAndPrefersTheQuadraticTerms() {
        val samples = GazeFixtures.calibrationSamples(30, 0.002, mapping = quadratic)
        val result = success(GazeModelFitter.fit(samples, allowedTerms = setOf(ModelTerms.LINEAR, ModelTerms.QUADRATIC)))
        assertEquals(ModelTerms.QUADRATIC, result.model.x.terms)
        // Feature noise of 0.002 maps to about 4–8 px on screen; the fit must stay close to that.
        for ((u, v) in listOf(0.0 to 0.0, 0.1 to 0.1, -0.15 to 0.12)) {
            assertTrue("error at ($u, $v)", error(result.model, quadratic, u, v) < 25.0)
        }
        assertTrue(result.model.x.crossValidationRmsPx.isFinite() && result.model.y.crossValidationRmsPx.isFinite())
    }

    @Test
    fun refusesWithTooFewTargets() {
        val samples = GazeFixtures.calibrationSamples(5, 0.0, layout = TargetLayouts.CALIBRATION.take(3), mapping = linear)
        assertEquals(FitResult.Failure(FitFailure.TOO_FEW_TARGETS), GazeModelFitter.fit(samples))
    }

    @Test
    fun refusesWhenTheEyeFeaturesDoNotVary() {
        val samples = GazeFixtures.calibrationSamples(5, 0.0, mapping = linear).map {
            it.copy(features = GazeFixtures.features(0.01, 0.02))
        }
        assertEquals(FitResult.Failure(FitFailure.NO_FEATURE_VARIATION), GazeModelFitter.fit(samples))
    }

    @Test
    fun collinearFeaturesStayFiniteBecauseOfTheRidgePenalty() {
        // u and v move together, so the normal equations are singular without the penalty.
        val samples = GazeFixtures.calibrationSamples(5, 0.0, mapping = linear).map {
            it.copy(features = GazeFixtures.features(it.features.centreU, it.features.centreU))
        }
        val model = success(GazeModelFitter.fit(samples, allowedTerms = setOf(ModelTerms.LINEAR))).model
        assertTrue((model.x.coefficients + model.y.coefficients).all { it.isFinite() })
        assertTrue(GazeModelEvaluator.predict(model, GazeFixtures.features(0.05, 0.05))!!.x.isFinite())
    }

    @Test
    fun headTermsAreSkippedWhenAnyFrameHasNoHeadPose() {
        val result = success(GazeModelFitter.fit(GazeFixtures.calibrationSamples(5, 0.0, mapping = linear)))
        assertTrue(result.scores.none { it.terms.usesHead })
    }

    @Test
    fun theOneStandardErrorRulePrefersTheSimplerModelAndTheLargerPenalty() {
        fun score(terms: ModelTerms, lambda: Double, rms: Double, se: Double) =
            CandidateScore(IrisPoint.CENTRE, Axis.X, terms, lambda, rms, se)
        val best = score(ModelTerms.QUADRATIC, 0.01, 10.0, 30.0)
        val close = score(ModelTerms.LINEAR, 0.1, 11.0, 5.0) // 121 ≤ 100 + 30
        val closeHeavier = score(ModelTerms.LINEAR, 1.0, 11.2, 5.0) // 125.44 ≤ 130
        val far = score(ModelTerms.LINEAR, 10.0, 12.0, 5.0) // 144 > 130
        assertEquals(closeHeavier, GazeModelFitter.choose(listOf(best, close, closeHeavier, far)))
        assertNull(GazeModelFitter.choose(emptyList()))
    }

    @Test
    fun choleskyRejectsAMatrixThatIsNotPositiveDefinite() {
        assertNull(Cholesky.solve(arrayOf(doubleArrayOf(1.0, 2.0), doubleArrayOf(2.0, 1.0)), doubleArrayOf(1.0, 1.0)))
        val x = Cholesky.solve(arrayOf(doubleArrayOf(4.0, 2.0), doubleArrayOf(2.0, 3.0)), doubleArrayOf(2.0, 1.0))!!
        assertEquals(0.5, x[0], 1e-12)
        assertEquals(0.0, x[1], 1e-12)
    }

    @Test
    fun eachTargetWeighsTheSameWhateverItsSampleCount() {
        // One target has 50 samples and the rest 5; with equal weights the fit stays unbiased.
        val base = GazeFixtures.calibrationSamples(5, 0.0, mapping = linear)
        val extra = GazeFixtures.calibrationSamples(50, 0.0, mapping = linear).filter { it.targetIndex == 0 }
        val model = success(GazeModelFitter.fit(base.filter { it.targetIndex != 0 } + extra)).model
        assertTrue(error(model, linear, 0.15, -0.15) < 2.0)
    }

    @Test
    fun trimmingDropsGlancesAwayButKeepsTheCluster() {
        val clean = GazeFixtures.calibrationSamples(20, 0.002, mapping = linear)
        val glance = clean.first().copy(features = GazeFixtures.features(0.4, -0.4))
        val trimmed = SampleTrimming.trim(clean + glance)
        assertTrue(glance !in trimmed)
        assertTrue(trimmed.size >= clean.size * 0.9)
        assertEquals(0.3, SampleTrimming.opennessBaseline(clean.map { it.features })!!, 1e-12)
    }
}
