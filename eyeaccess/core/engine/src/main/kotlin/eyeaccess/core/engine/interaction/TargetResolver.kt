package eyeaccess.core.engine.interaction

import eyeaccess.core.model.ScreenPoint

/**
 * Settings for [TargetResolver], in pixels.
 *
 * @property magnetismRadiusPx when the point is inside no target, the nearest target within
 *   this distance is chosen. Phase 3 scales it with the user's measured accuracy.
 * @property hysteresisMarginPx the current target is kept until the point leaves its bounds
 *   grown by this margin, which stops flicker between neighbours.
 */
data class ResolverConfig(
    val magnetismRadiusPx: Float,
    val hysteresisMarginPx: Float,
) {
    init {
        require(magnetismRadiusPx >= 0f && magnetismRadiusPx.isFinite()) { "Invalid magnetism radius" }
        require(hysteresisMarginPx >= 0f && hysteresisMarginPx.isFinite()) { "Invalid hysteresis margin" }
    }
}

/**
 * Decides which target a pointer position refers to (ARCHITECTURE.md §9.2).
 *
 * Order of rules:
 * 1. Hysteresis: keep [current] while the point is inside its bounds grown by the margin.
 * 2. Direct hit: a target that contains the point. If targets overlap, the smallest wins.
 * 3. Magnetism: the nearest target within the magnetism radius.
 *
 * Disabled targets are never returned. Ties go to the earlier target in the list.
 */
class TargetResolver(private val config: ResolverConfig) {

    fun resolve(point: ScreenPoint, targets: List<GazeTarget>, current: TargetId?): GazeTarget? {
        if (current != null) {
            val kept = targets.firstOrNull { it.id == current && it.enabled }
            if (kept != null && kept.bounds.expandedBy(config.hysteresisMarginPx).contains(point)) {
                return kept
            }
        }

        var hit: GazeTarget? = null
        for (target in targets) {
            if (!target.enabled || !target.bounds.contains(point)) continue
            if (hit == null || target.bounds.area < hit.bounds.area) hit = target
        }
        if (hit != null) return hit

        var nearest: GazeTarget? = null
        var nearestDistance = Float.POSITIVE_INFINITY
        for (target in targets) {
            if (!target.enabled) continue
            val distance = target.bounds.distanceTo(point)
            if (distance <= config.magnetismRadiusPx && distance < nearestDistance) {
                nearest = target
                nearestDistance = distance
            }
        }
        return nearest
    }
}
