package com.example.awancoalledger.ui.components.backdrop.backdrops

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import com.example.awancoalledger.ui.components.backdrop.internal.recordLayer

fun Modifier.layerBackdrop(backdrop: LayerBackdrop): Modifier =
    this then LayerBackdropElement(backdrop)

private class LayerBackdropElement(
    val backdrop: LayerBackdrop
) : ModifierNodeElement<LayerBackdropNode>() {

    override fun create(): LayerBackdropNode = LayerBackdropNode(backdrop)

    override fun update(node: LayerBackdropNode) {
        if (node.backdrop != backdrop) {
            node.backdrop.layerCoordinates = null
            node.backdrop = backdrop
        }
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "layerBackdrop"
        properties["backdrop"] = backdrop
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is LayerBackdropElement) return false
        return backdrop == other.backdrop
    }

    override fun hashCode(): Int = backdrop.hashCode()
}

private class LayerBackdropNode(
    var backdrop: LayerBackdrop
) : DrawModifierNode, GlobalPositionAwareModifierNode, Modifier.Node() {

    override fun ContentDrawScope.draw() {
        if (size.width < 1f || size.height < 1f) {
            drawContent()
            return
        }
        recordLayer(this@LayerBackdropNode, backdrop.graphicsLayer) {
            // Redirect LayoutNodeDrawScope's drawContext into the layer's recording canvas
            // so drawContent() and drawRect() record into backdrop.graphicsLayer rather than
            // painting directly onto the outer screen canvas.
            val targetContext = this@draw.drawContext
            val prevCanvas = targetContext.canvas
            val prevSize = targetContext.size
            val prevDensity = targetContext.density
            val prevLayoutDirection = targetContext.layoutDirection
            val prevLayer = targetContext.graphicsLayer
            targetContext.canvas = drawContext.canvas
            targetContext.size = drawContext.size
            targetContext.density = drawContext.density
            targetContext.layoutDirection = drawContext.layoutDirection
            targetContext.graphicsLayer = drawContext.graphicsLayer
            try {
                backdrop.onDraw(this@draw)
            } finally {
                targetContext.canvas = prevCanvas
                targetContext.size = prevSize
                targetContext.density = prevDensity
                targetContext.layoutDirection = prevLayoutDirection
                targetContext.graphicsLayer = prevLayer
            }
        }
        drawLayer(backdrop.graphicsLayer)
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        if (coordinates.isAttached) {
            backdrop.layerCoordinates = coordinates
        }
    }

    override fun onDetach() {
        backdrop.layerCoordinates = null
    }
}
