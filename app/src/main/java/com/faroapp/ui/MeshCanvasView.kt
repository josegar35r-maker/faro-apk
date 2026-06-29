package com.faroapp.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.ColorUtils
import kotlin.math.cos
import kotlin.math.sin

/**
 * MeshCanvasView: Visualization of mesh network topology.
 * Shows nodes and edges with animated packet flow.
 *
 * Node types:
 * - Me (yellow/amber): current device
 * - Peers (teal): connected devices
 * - Bridge (white pulsing): internet gateway
 * - Disconnected (gray): known but not connected
 */
class MeshCanvasView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val nodePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private var animator: ValueAnimator? = null
    private var animationProgress = 0f

    // Mock nodes for visualization
    data class Node(
        val x: Float,
        val y: Float,
        val type: NodeType,
        val label: String
    )

    enum class NodeType {
        ME, PEER, BRIDGE, DISCONNECTED
    }

    private var nodes = listOf<Node>()
    private var edges = listOf<Pair<Int, Int>>()

    init {
        textPaint.color = Color.parseColor("#E8F1F8")
        textPaint.textSize = 12f
        textPaint.textAlign = Paint.Align.CENTER

        startAnimation()
        generateMockTopology()
    }

    private fun generateMockTopology() {
        val centerX = 160f
        val centerY = 160f

        // Create mock network topology
        nodes = listOf(
            Node(centerX, centerY, NodeType.ME, "Yo"),
            Node(centerX + 80f, centerY, NodeType.PEER, "P1"),
            Node(centerX - 80f, centerY, NodeType.PEER, "P2"),
            Node(centerX, centerY + 80f, NodeType.PEER, "P3"),
            Node(centerX + 60f, centerY + 60f, NodeType.BRIDGE, "Puente"),
            Node(centerX - 100f, centerY + 60f, NodeType.DISCONNECTED, "P4")
        )

        edges = listOf(
            0 to 1,  // Me to P1
            0 to 2,  // Me to P2
            0 to 3,  // Me to P3
            1 to 4,  // P1 to Bridge
            2 to 5   // P2 to P4
        )
    }

    private fun startAnimation() {
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 2000
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { animator ->
                animationProgress = animator.animatedValue as Float
                invalidate()
            }
        }
        animator?.start()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        // Draw edges (lines between nodes)
        edgePaint.style = Paint.Style.STROKE
        edgePaint.strokeWidth = 2f
        edgePaint.color = Color.parseColor("#7A8FA1")

        for ((from, to) in edges) {
            val fromNode = nodes[from]
            val toNode = nodes[to]
            canvas.drawLine(fromNode.x, fromNode.y, toNode.x, toNode.y, edgePaint)
        }

        // Draw nodes
        nodePaint.style = Paint.Style.FILL
        for (node in nodes) {
            val color = when (node.type) {
                NodeType.ME -> Color.parseColor("#FFC24B")
                NodeType.PEER -> Color.parseColor("#4FD3C4")
                NodeType.BRIDGE -> Color.parseColor("#FFFFFF")
                NodeType.DISCONNECTED -> Color.parseColor("#7A8FA1")
            }

            // For bridge node, pulse with animation
            val nodeColor = if (node.type == NodeType.BRIDGE) {
                val alpha = (127f + 128f * sin(animationProgress * 2f * Math.PI)).toInt()
                ColorUtils.setAlphaComponent(color, alpha)
            } else {
                color
            }

            nodePaint.color = nodeColor
            canvas.drawCircle(node.x, node.y, 12f, nodePaint)

            // Draw label
            canvas.drawText(node.label, node.x, node.y + 24f, textPaint)
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        animator?.cancel()
    }
}
