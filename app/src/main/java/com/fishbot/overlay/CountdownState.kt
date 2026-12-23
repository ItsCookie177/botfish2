package com.fishbot.overlay

/**
 * State hitung mundur pil yang murni (tanpa Android) supaya mudah diuji.
 *
 * Waktu berkurang hanya saat bot ON. Mode PER_ON_OFF memulai penuh setiap ON;
 * PER_SESSION melanjutkan sisa dari jeda terakhir. Saat habis, ON berikutnya
 * selalu mulai penuh. Reset penuh juga terjadi saat capture berhenti.
 */
class CountdownState {
    private var durationMs = 0L
    private var anchorRemainingMs = 0L
    private var startedAtMs = 0L
    private var running = false
    private var configured = false
    private var enabled = false
    private var mode = PillTimerMode.PER_ON_OFF

    /** Sinkronkan dengan config dan status bot; dipanggil rutin oleh overlay. */
    fun configure(
        durationMs: Long,
        mode: PillTimerMode,
        enabled: Boolean,
        botRunning: Boolean,
        now: Long,
    ) {
        val duration = durationMs.coerceAtLeast(0L)
        if (!configured || !enabled || !this.enabled || mode != this.mode) {
            configured = true
            this.enabled = enabled
            this.mode = mode
            this.durationMs = duration
            anchorRemainingMs = duration
            running = enabled && botRunning
            startedAtMs = if (running) now else 0L
            return
        }
        if (duration != this.durationMs) {
            if (running && botRunning) {
                val elapsed = (this.durationMs - remainingMs(now)).coerceAtLeast(0L)
                this.durationMs = duration
                anchorRemainingMs = (duration - elapsed).coerceAtLeast(0L)
                startedAtMs = now
            } else {
                if (running) pauseAt(now)
                this.durationMs = duration
                anchorRemainingMs = duration
                running = false
                startedAtMs = 0L
            }
            if (botRunning && !running) start(now)
            return
        }
        if (botRunning && !running) {
            start(now)
        } else if (!botRunning && running) {
            pauseAt(now)
        }
    }

    /** Capture berhenti/baru mulai: sisa selalu kembali penuh. */
    fun onCaptureReset(now: Long, botRunning: Boolean) {
        if (!enabled) return
        anchorRemainingMs = durationMs
        running = botRunning
        startedAtMs = if (running) now else 0L
    }

    fun remainingMs(now: Long): Long {
        if (!enabled) return 0L
        return if (running) {
            (anchorRemainingMs - (now - startedAtMs).coerceAtLeast(0L)).coerceAtLeast(0L)
        } else {
            anchorRemainingMs.coerceAtLeast(0L)
        }
    }

    fun isExpired(now: Long): Boolean = enabled && remainingMs(now) <= 0L

    private fun start(now: Long) {
        if (!enabled) return
        if (mode == PillTimerMode.PER_ON_OFF || anchorRemainingMs <= 0L) {
            anchorRemainingMs = durationMs
        }
        startedAtMs = now
        running = true
    }

    private fun pauseAt(now: Long) {
        if (!running) return
        anchorRemainingMs = remainingMs(now)
        running = false
        startedAtMs = 0L
    }
}

/** Aturan auto-stop target ikan yang murni supaya bisa diuji terpisah. */
object PillAutoStop {
    /**
     * Hanya terpicu saat jumlah ikan naik melewati target dari bawah. Target
     * yang lebih kecil/sama dengan jumlah sekarang tidak langsung menghentikan
     * bot; UI menampilkan peringatan target harus lebih besar.
     */
    fun targetReached(previousFish: Int, currentFish: Int, targetFish: Int): Boolean =
        currentFish > previousFish &&
            previousFish < targetFish &&
            currentFish >= targetFish
}
