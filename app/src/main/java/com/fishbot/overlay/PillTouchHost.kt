package com.fishbot.overlay

import android.content.Context
import android.view.MotionEvent
import android.widget.FrameLayout
import kotlin.math.hypot

/**
 * Parent touch detector: buttons keep taps, movement over slop becomes a drag.
 *
 * The non-clickable area must consume ACTION_DOWN here, otherwise ComposeView
 * (no clickable child under the finger) returns false, FrameLayout never becomes
 * the touch target, and MOVE never arrives -> "only the button drags".
 */
class PillTouchHost(
    context: Context,
    private val slopPx: Float,
    private val listener: Listener,
) : FrameLayout(context) {

    interface Listener {
        fun onPillTouchStart()
        fun onPillDragStart()
        fun onPillDrag(dx: Float, dy: Float)
        fun onPillDragEnd()
        fun onPillDragCancel()
        fun onPillTouchEnd()
    }

    private var downX = 0f
    private var downY = 0f
    private var dragging = false
    private var touchStarted = false

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.rawX
                downY = event.rawY
                dragging = false
                beginTouch()
                return false
            }
            MotionEvent.ACTION_MOVE -> {
                if (exceedsSlop(event)) {
                    beginDrag()
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!dragging) endTouch()
            }
        }
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.rawX
                downY = event.rawY
                dragging = false
                beginTouch()
            }
            MotionEvent.ACTION_MOVE -> {
                if (exceedsSlop(event)) beginDrag()
                if (dragging) {
                    listener.onPillDrag(event.rawX - downX, event.rawY - downY)
                }
            }
            MotionEvent.ACTION_UP -> {
                if (dragging) {
                    dragging = false
                    listener.onPillDragEnd()
                }
                endTouch()
            }
            MotionEvent.ACTION_CANCEL -> {
                if (dragging) {
                    dragging = false
                    listener.onPillDragCancel()
                }
                endTouch()
            }
        }
        return true
    }

    private fun exceedsSlop(event: MotionEvent): Boolean =
        !dragging && hypot(event.rawX - downX, event.rawY - downY) > slopPx

    private fun beginTouch() {
        if (touchStarted) return
        touchStarted = true
        listener.onPillTouchStart()
    }

    private fun beginDrag() {
        if (dragging) return
        dragging = true
        listener.onPillDragStart()
    }

    private fun endTouch() {
        if (!touchStarted) return
        touchStarted = false
        listener.onPillTouchEnd()
    }
}
