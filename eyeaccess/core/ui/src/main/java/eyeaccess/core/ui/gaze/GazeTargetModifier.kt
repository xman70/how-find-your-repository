package eyeaccess.core.ui.gaze

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import eyeaccess.core.engine.interaction.GazeTarget
import eyeaccess.core.engine.interaction.TargetId
import eyeaccess.core.engine.interaction.TargetRole
import eyeaccess.core.model.Bounds

/**
 * Registers this element as a gaze target of [host] while it is laid out on screen.
 *
 * The target's bounds are the element's visible bounds in window coordinates. A completed
 * dwell runs [onSelect], which should be the same action a tap performs. Targets that are
 * scrolled or clipped completely out of view are not registered.
 *
 * @param id unique among the targets on screen.
 */
fun Modifier.gazeTarget(
    host: InteractionHostState,
    id: TargetId,
    onSelect: () -> Unit,
    role: TargetRole = TargetRole.STANDARD,
    enabled: Boolean = true,
): Modifier = this then GazeTargetElement(host, id, role, enabled, onSelect)

private data class GazeTargetElement(
    val host: InteractionHostState,
    val id: TargetId,
    val role: TargetRole,
    val enabled: Boolean,
    val onSelect: () -> Unit,
) : ModifierNodeElement<GazeTargetNode>() {

    override fun create() = GazeTargetNode(host, id, role, enabled, onSelect)

    override fun update(node: GazeTargetNode) {
        node.update(host, id, role, enabled, onSelect)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "gazeTarget"
        properties["id"] = id.value
        properties["role"] = role
        properties["enabled"] = enabled
    }
}

private class GazeTargetNode(
    private var host: InteractionHostState,
    private var id: TargetId,
    private var role: TargetRole,
    private var enabled: Boolean,
    private var onSelect: () -> Unit,
) : Modifier.Node(), GlobalPositionAwareModifierNode {

    private var bounds: Bounds? = null

    fun update(
        host: InteractionHostState,
        id: TargetId,
        role: TargetRole,
        enabled: Boolean,
        onSelect: () -> Unit,
    ) {
        if (host !== this.host || id != this.id) {
            this.host.registry.remove(this.id, this)
            this.host = host
            this.id = id
        }
        this.role = role
        this.enabled = enabled
        this.onSelect = onSelect
        publish()
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        bounds = coordinates.visibleBoundsInWindow()
        publish()
    }

    override fun onDetach() {
        host.registry.remove(id, this)
        bounds = null
    }

    private fun publish() {
        if (!isAttached) return
        val current = bounds
        if (current == null) {
            host.registry.remove(id, this)
        } else {
            host.registry.put(this, GazeTarget(id, current, role, enabled), onSelect)
        }
    }
}

/** Bounds in the window, clipped by the parents; null when nothing of the element is visible. */
private fun LayoutCoordinates.visibleBoundsInWindow(): Bounds? {
    if (!isAttached) return null
    val rect = boundsInWindow()
    if (rect.isEmpty) return null
    if (!rect.left.isFinite() || !rect.top.isFinite() || !rect.right.isFinite() || !rect.bottom.isFinite()) {
        return null
    }
    return Bounds(rect.left, rect.top, rect.right, rect.bottom)
}
