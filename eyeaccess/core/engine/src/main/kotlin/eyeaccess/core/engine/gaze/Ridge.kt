package eyeaccess.core.engine.gaze

import kotlin.math.sqrt

/** Solves A·x = b for a symmetric positive definite A by Cholesky decomposition. */
internal object Cholesky {

    /** The solution, or null when A is not positive definite (to working precision). */
    fun solve(a: Array<DoubleArray>, b: DoubleArray): DoubleArray? {
        val n = b.size
        require(a.size == n && a.all { it.size == n }) { "A must be $n × $n" }
        val l = Array(n) { DoubleArray(n) }
        for (i in 0 until n) {
            for (j in 0..i) {
                var sum = a[i][j]
                for (k in 0 until j) sum -= l[i][k] * l[j][k]
                if (i == j) {
                    if (!(sum > 0.0) || !sum.isFinite()) return null
                    l[i][i] = sqrt(sum)
                } else {
                    l[i][j] = sum / l[j][j]
                }
            }
        }
        val y = DoubleArray(n)
        for (i in 0 until n) {
            var sum = b[i]
            for (k in 0 until i) sum -= l[i][k] * y[k]
            y[i] = sum / l[i][i]
        }
        val x = DoubleArray(n)
        for (i in n - 1 downTo 0) {
            var sum = y[i]
            for (k in i + 1 until n) sum -= l[k][i] * x[k]
            x[i] = sum / l[i][i]
        }
        return x.takeIf { values -> values.all(Double::isFinite) }
    }
}

/** One regression row: the non-constant terms, the value to predict and the row's weight. */
internal class RidgeRow(val terms: DoubleArray, val value: Double, val weight: Double)

/**
 * A fitted ridge regression on standardised terms: value ≈ c₀ + Σ cⱼ·(xⱼ − meanⱼ) / scaleⱼ.
 */
internal class RidgeSolution(val means: DoubleArray, val scales: DoubleArray, val coefficients: DoubleArray) {

    fun predict(terms: DoubleArray): Double {
        var sum = coefficients[0]
        for (j in terms.indices) sum += coefficients[j + 1] * (terms[j] - means[j]) / scales[j]
        return sum
    }
}

/**
 * Weighted ridge regression with an unpenalised constant (Hoerl and Kennard, 1970):
 * the coefficients minimise Σ wᵢ (yᵢ − c₀ − Σ cⱼ zᵢⱼ)² + λ Σ cⱼ², where z are the terms
 * standardised with the weighted mean and standard deviation of the rows. This is
 * w = (FᵀWF + λI′)⁻¹ FᵀWy of ARCHITECTURE §8, with I′ the identity without the constant's entry.
 */
internal object Ridge {

    /** A term whose weighted standard deviation is below this is treated as constant. */
    const val MIN_SCALE = 1e-12

    fun fit(rows: List<RidgeRow>, lambda: Double): RidgeSolution? {
        require(rows.isNotEmpty()) { "No rows" }
        require(lambda > 0.0 && lambda.isFinite()) { "lambda must be positive and finite" }
        val k = rows.first().terms.size
        val totalWeight = rows.sumOf { it.weight }
        if (!(totalWeight > 0.0)) return null
        val means = DoubleArray(k) { j -> rows.sumOf { it.weight * it.terms[j] } / totalWeight }
        val scales = DoubleArray(k) { j ->
            val variance = rows.sumOf { it.weight * (it.terms[j] - means[j]) * (it.terms[j] - means[j]) } / totalWeight
            sqrt(variance).takeIf { it >= MIN_SCALE } ?: 1.0
        }
        val size = k + 1
        val a = Array(size) { DoubleArray(size) }
        val b = DoubleArray(size)
        val z = DoubleArray(size)
        for (row in rows) {
            z[0] = 1.0
            for (j in 0 until k) z[j + 1] = (row.terms[j] - means[j]) / scales[j]
            for (i in 0 until size) {
                b[i] += row.weight * z[i] * row.value
                for (j in 0..i) a[i][j] += row.weight * z[i] * z[j]
            }
        }
        for (i in 0 until size) {
            for (j in i + 1 until size) a[i][j] = a[j][i]
        }
        for (j in 1 until size) a[j][j] += lambda
        val coefficients = Cholesky.solve(a, b) ?: return null
        return RidgeSolution(means, scales, coefficients)
    }
}
