package com.fishbot.control

import android.content.Context

/** Release builds must not contain the cast CSV logger. */
object CastSinkFactory {
    @Suppress("UNUSED_PARAMETER")
    fun create(context: Context): CastSink? = null
}
