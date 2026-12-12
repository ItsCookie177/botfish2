package com.fishbot.control

/** Fires once per big-fish event; reset only when the bot is started again. */
class BigBiteStopGate {
    var handled = false
        private set

    fun claim(): Boolean {
        if (handled) return false
        handled = true
        return true
    }

    fun reset() {
        handled = false
    }
}
