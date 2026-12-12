package com.fishbot.overlay

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class BoxBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

data class IntPosition(val x: Int, val y: Int)

object OverlayMath {

    fun clampPillPosition(
        x: Int,
        y: Int,
        width: Int,
        height: Int,
        screenWidth: Int,
        screenHeight: Int,
    ): IntPosition = IntPosition(
        x = x.coerceIn(0, (screenWidth - width).coerceAtLeast(0)),
        y = y.coerceIn(0, (screenHeight - height).coerceAtLeast(0)),
    )

    fun snapSide(x: Int, width: Int, screenWidth: Int, zone: Int): PillSnap? {
        val leftDistance = abs(x)
        val rightDistance = abs(screenWidth - (x + width))
        return when {
            leftDistance < zone && rightDistance < zone ->
                if (leftDistance <= rightDistance) PillSnap.LEFT else PillSnap.RIGHT
            leftDistance < zone -> PillSnap.LEFT
            rightDistance < zone -> PillSnap.RIGHT
            else -> null
        }
    }

    fun snappedX(snap: PillSnap, width: Int, screenWidth: Int, margin: Int): Int =
        when (snap) {
            PillSnap.LEFT -> margin
            PillSnap.RIGHT -> screenWidth - width - margin
        }

    fun panelBounds(
        screenWidth: Float,
        screenHeight: Float,
        desiredWidth: Float,
        desiredHeight: Float,
        margin: Float,
    ): BoxBounds {
        val width = min(desiredWidth, (screenWidth - margin * 2f).coerceAtLeast(1f))
        val height = min(desiredHeight, (screenHeight - margin * 2f).coerceAtLeast(1f))
        val left = (screenWidth - width) / 2f
        val top = (screenHeight - height) / 2f
        return BoxBounds(left, top, left + width, top + height)
    }

    fun sliderValue(
        x: Float,
        width: Float,
        min: Int,
        max: Int,
        step: Int,
        thumbRadius: Float,
    ): Int {
        val start = thumbRadius
        val end = (width - thumbRadius).coerceAtLeast(start + 1f)
        val fraction = ((x - start) / (end - start)).coerceIn(0f, 1f)
        val raw = min + fraction * (max - min)
        return ((raw / step).roundToInt() * step).coerceIn(min, max)
    }

    fun defaultPillY(screenHeight: Int, height: Int): Int =
        max(0, (screenHeight * 0.25f - height / 2f).roundToInt())
}
