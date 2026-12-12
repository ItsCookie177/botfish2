package com.fishbot.control

/**
 * Session-scoped counters shared by the capture and overlay services.
 *
 * Fish count is per capture session: it survives bot stop/start but resets
 * whenever capture starts or stops. Bag-full is a latch that clears when the
 * bot is started again or capture stops.
 */
class SessionState {
    @Volatile
    var fish: Int = 0
        private set

    @Volatile
    var bagFull: Boolean = false
        private set

    @Synchronized
    fun captureStarted() {
        fish = 0
        bagFull = false
    }

    @Synchronized
    fun captureStopped() {
        fish = 0
        bagFull = false
    }

    @Synchronized
    fun caughtFish() {
        fish++
    }

    @Synchronized
    fun onBotStarted() {
        bagFull = false
    }

    @Synchronized
    fun onBagFull() {
        bagFull = true
    }

    @Synchronized
    fun bagEmptied() {
        bagFull = false
    }
}

/** Single instance shared by every service in the app process. */
val Session = SessionState()
