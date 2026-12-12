package com.fishbot.capture

import android.content.Context
import android.graphics.Bitmap
import com.fishbot.vision.BigBiteCandidate

/** Release builds do not save debug crops. */
object BigBiteDebug {
    @Suppress("UNUSED_PARAMETER")
    fun saveCrop(context: Context, frame: Bitmap, candidate: BigBiteCandidate) = Unit
}
