package com.fishbot.control

import android.content.Context

/** Debug builds write the CSV log; release builds get no sink. */
object CastSinkFactory {
    fun create(context: Context): CastSink = CastLogger(context)
}
