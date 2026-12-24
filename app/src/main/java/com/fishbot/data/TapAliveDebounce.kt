package com.fishbot.data

/**
 * Menahan kegagalan pemeriksaan backend sebentar supaya status root/Shizuku
 * yang berkedip tidak langsung menjeda bot. [fail] mengembalikan true saat
 * kegagalan berturut-turut mencapai [limit].
 */
internal class TapAliveDebounce(private val limit: Int = 3) {
    init {
        require(limit > 0) { "limit harus > 0" }
    }

    private var failures = 0
    val failuresSoFar: Int get() = failures

    fun ok() {
        failures = 0
    }

    fun fail(): Boolean {
        failures++
        return failures >= limit
    }

    fun reset() {
        failures = 0
    }
}
