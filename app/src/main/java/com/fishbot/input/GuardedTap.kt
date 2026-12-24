package com.fishbot.input

/**
 * Menyimpan satu keputusan freshness untuk sepasang event DOWN/UP milik tap
 * yang sama, supaya UP tidak pernah dilewati setelah DOWN sudah terkirim.
 */
internal class GuardedTap(private val fresh: () -> Boolean) {
    @Volatile
    private var decision: Boolean? = null

    fun allow(): Boolean {
        decision?.let { return it }
        synchronized(this) {
            decision?.let { return it }
            val ok = runCatching { fresh() }.getOrDefault(false)
            decision = ok
            return ok
        }
    }
}
