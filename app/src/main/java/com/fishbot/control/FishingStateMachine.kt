package com.fishbot.control

import com.fishbot.vision.GameState
import com.fishbot.vision.PanelKind
import java.util.Locale

/**
 * Bukti layar per frame, bukan asumsi aksi yang dikirim bot.
 * `button` hanya berisi kelas tombol non-oranye (IDLE/WAITING/MINIGAME/null).
 */
data class FrameEvidence(
    val panel: PanelKind = PanelKind.NONE,
    val button: GameState? = null,
    val orange: Boolean = false,
    val castBarVisible: Boolean = false,
    val castRatio: Float? = null,
    val minigameBarValid: Boolean = false,
    val barConfidence: Float = 0f,
    val fishConfidence: Float = 0f,
) {
    fun summary(): String = buildString {
        append("panel=${panel.name}")
        append(" btn=${button?.name ?: "-"}")
        append(" orange=$orange")
        append(" castBar=${castRatio?.let { "%.2f".format(Locale.US, it) } ?: "-"}")
        append(" bar=${if (minigameBarValid) "ok" else "-"}")
        append(" barConf=${"%.2f".format(Locale.US, barConfidence)}")
        append(" fishConf=${"%.2f".format(Locale.US, fishConfidence)}")
    }
}

data class FsmEvent(
    val kind: String,
    val from: GameState?,
    val to: GameState?,
    val reason: String,
    val evidence: String,
    val timestampMs: Long,
) {
    fun toLogLine(): String = when (kind) {
        "FISH" -> "fish CONFIRMED from=${from?.name ?: "INIT"} to=${to?.name ?: "-"} " +
            "reason=$reason $evidence ts=$timestampMs"
        else -> "fsm $kind ${from?.name ?: "INIT"}->${to?.name ?: "INIT"} " +
            "reason=$reason $evidence ts=$timestampMs"
    }
}

data class FsmSnapshot(
    val state: GameState?,
    val hasProof: Boolean,
    val reason: String,
    val enteredAtMs: Long,
    val fishCaught: Boolean,
)

data class FsmUpdate(
    val snapshot: FsmSnapshot,
    val events: List<FsmEvent>,
)

/**
 * State machine mancing dengan guard bukti per frame:
 * - satu sumber state untuk overlay, controller, dan hitungan ikan;
 * - debounce beberapa frame sebelum pindah;
 * - tiap state punya timeout tanpa bukti (turun ke Idle);
 * - transisi ilegal ditolak dan dicatat;
 * - ikan dihitung sekali saat transisi legal MINIGAME -> RESULT.
 */
class FishingStateMachine(
    private val confirmFrames: Int = 3,
    private val initNoProofMs: Long = 600L,
    private val castingNoProofMs: Long = 300L,
    private val waitingNoProofMs: Long = 600L,
    private val minigameNoProofMs: Long = 250L,
    private val resultNoProofMs: Long = 500L,
    private val fishRearmMs: Long = 600L,
) {

    private var current: GameState? = null
    private var currentEnteredAt = 0L
    private var lastProofAt = 0L
    private var initStartedAt = 0L

    private var candidate: GameState? = null
    private var candidateCount = 0
    private var rejectedKey: Pair<GameState, GameState>? = null

    private var fishLatch = false
    private var popupAbsentSince = 0L

    val state: GameState? get() = current

    fun reset() {
        current = null
        currentEnteredAt = 0L
        lastProofAt = 0L
        initStartedAt = 0L
        candidate = null
        candidateCount = 0
        rejectedKey = null
        fishLatch = false
        popupAbsentSince = 0L
    }

    fun update(evidence: FrameEvidence, now: Long): FsmUpdate {
        if (initStartedAt == 0L) initStartedAt = now
        val events = ArrayList<FsmEvent>(2)
        var fishCaught = false
        val target = targetFor(evidence, current)
        val detail = evidence.summary()

        // Popup RESULT harus hilang cukup lama sebelum latch ikan dilepas,
        // supaya popup yang berkedip tidak dihitung dua kali.
        if (evidence.panel != PanelKind.RESULT) {
            if (popupAbsentSince == 0L) popupAbsentSince = now
            if (now - popupAbsentSince >= fishRearmMs) fishLatch = false
        } else {
            popupAbsentSince = 0L
        }

        if (target != null && target == current) {
            lastProofAt = now
            candidate = null
            candidateCount = 0
            rejectedKey = null
        } else if (target != null) {
            if (target == candidate) {
                candidateCount++
            } else {
                candidate = target
                candidateCount = 1
            }
            if (candidateCount >= confirmFrames) {
                val from = current
                if (from == null || isLegal(from, target)) {
                    current = target
                    currentEnteredAt = now
                    lastProofAt = now
                    candidate = null
                    candidateCount = 0
                    rejectedKey = null
                    events.add(
                        FsmEvent(
                            kind = "OK",
                            from = from,
                            to = target,
                            reason = reasonFor(target, evidence),
                            evidence = detail,
                            timestampMs = now,
                        ),
                    )
                    if (from == GameState.MINIGAME && target == GameState.RESULT && !fishLatch) {
                        fishLatch = true
                        fishCaught = true
                        events.add(
                            FsmEvent(
                                kind = "FISH",
                                from = from,
                                to = target,
                                reason = "legal_result_after_minigame",
                                evidence = detail,
                                timestampMs = now,
                            ),
                        )
                    }
                } else {
                    val key = from to target
                    if (rejectedKey != key) {
                        rejectedKey = key
                        events.add(
                            FsmEvent(
                                kind = "REJECT",
                                from = from,
                                to = target,
                                reason = "illegal_transition",
                                evidence = detail,
                                timestampMs = now,
                            ),
                        )
                    }
                }
            }
        } else {
            candidate = null
            candidateCount = 0
            rejectedKey = null
        }

        // Watchdog: tanpa bukti segar selama batas waktu state -> turun ke Idle.
        val nowState = current
        if (nowState == null) {
            if (target == null && now - initStartedAt > initNoProofMs) {
                current = GameState.IDLE
                currentEnteredAt = now
                lastProofAt = now
                events.add(
                    FsmEvent(
                        kind = "FALLBACK",
                        from = null,
                        to = GameState.IDLE,
                        reason = "init_no_evidence",
                        evidence = detail,
                        timestampMs = now,
                    ),
                )
            }
        } else if (target != nowState) {
            val timeout = proofTimeoutMs(nowState)
            if (timeout > 0L && now - lastProofAt > timeout) {
                // Kalau target sudah punya bukti dan legal, pakai itu; kalau tidak, Idle.
                val fallback = if (target != null && isLegal(nowState, target)) {
                    target
                } else {
                    GameState.IDLE
                }
                if (fallback != nowState) {
                    current = fallback
                    currentEnteredAt = now
                    lastProofAt = now
                    candidate = null
                    candidateCount = 0
                    rejectedKey = null
                    events.add(
                        FsmEvent(
                            kind = "FALLBACK",
                            from = nowState,
                            to = fallback,
                            reason = "no_${nowState.name.lowercase(Locale.US)}_proof",
                            evidence = detail,
                            timestampMs = now,
                        ),
                    )
                }
            }
        }

        val stateNow = current
        val snapshot = FsmSnapshot(
            state = stateNow,
            hasProof = stateNow != null && target == stateNow,
            reason = if (stateNow != null && target == stateNow) {
                reasonFor(stateNow, evidence)
            } else {
                "no_fresh_proof"
            },
            enteredAtMs = currentEnteredAt,
            fishCaught = fishCaught,
        )
        return FsmUpdate(snapshot, events)
    }

    private fun targetFor(evidence: FrameEvidence, current: GameState?): GameState? {
        if (evidence.panel == PanelKind.PROFILE) return null
        if (evidence.panel == PanelKind.RESULT) return GameState.RESULT
        if (evidence.panel != PanelKind.NONE) return null

        // CASTING: tombol oranye + bar tenaga benar-benar terlihat.
        if (evidence.castBarVisible && (evidence.orange || current == GameState.CASTING)) {
            return GameState.CASTING
        }
        if (evidence.orange) {
            // Kilat oranye tanpa bar cast = gigitan saat WAITING, bukan state baru.
            return if (current == GameState.WAITING) GameState.WAITING else null
        }
        // MINIGAME: bar valid wajib. Tombol hijau untuk masuk; setelah di
        // dalam MINIGAME, bar valid tetap menahan state walau tombol sesaat
        // tidak terbaca (animasi/efek).
        if (evidence.minigameBarValid &&
            (evidence.button == GameState.MINIGAME || current == GameState.MINIGAME)
        ) {
            return GameState.MINIGAME
        }
        return when (evidence.button) {
            GameState.IDLE, GameState.WAITING -> evidence.button
            else -> null
        }
    }

    private fun isLegal(from: GameState, to: GameState): Boolean {
        if (from == to) return true
        if (to == GameState.IDLE) return true
        return when (from) {
            GameState.IDLE -> to == GameState.CASTING || to == GameState.WAITING
            GameState.CASTING -> to == GameState.WAITING
            GameState.WAITING -> to == GameState.MINIGAME
            GameState.MINIGAME -> to == GameState.RESULT
            GameState.RESULT -> false
            GameState.BIG_BITE -> false
        }
    }

    private fun proofTimeoutMs(state: GameState): Long = when (state) {
        GameState.CASTING -> castingNoProofMs
        GameState.WAITING -> waitingNoProofMs
        GameState.MINIGAME -> minigameNoProofMs
        GameState.RESULT -> resultNoProofMs
        GameState.IDLE -> 0L
        GameState.BIG_BITE -> 0L
    }

    private fun reasonFor(state: GameState, evidence: FrameEvidence): String = when (state) {
        GameState.IDLE -> "button_idle"
        GameState.CASTING -> "orange_cast_bar"
        GameState.WAITING -> if (evidence.orange) "orange_bite_on_waiting" else "button_waiting"
        GameState.MINIGAME -> "green_button_with_bar"
        GameState.RESULT -> "strict_popup_result"
        GameState.BIG_BITE -> "big_bite_annotation"
    }

}
