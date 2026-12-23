package com.fishbot.control

import com.fishbot.vision.GameState
import com.fishbot.vision.HudButton
import com.fishbot.vision.PanelKind
import java.util.Locale

/**
 * Bukti layar per frame, bukan asumsi aksi yang dikirim bot.
 * `hud` = kelas tombol HUD (5 tampilan), `panel` = popup modal tengah.
 */
data class FrameEvidence(
    val panel: PanelKind = PanelKind.NONE,
    val hud: HudButton? = null,
    val castBarVisible: Boolean = false,
    val castRatio: Float? = null,
    val minigameBarValid: Boolean = false,
    val barConfidence: Float = 0f,
    val fishConfidence: Float = 0f,
) {
    fun summary(): String = buildString {
        append("panel=${panel.name}")
        append(" hud=${hud?.name ?: "-"}")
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
 * State machine mancing dengan guard bukti per frame.
 *
 * Urutan fase sah:
 * SIAP(IDLE) -> LEMPAR(CASTING) -> (biru sejenak) -> KAIL/MENUNGGU(WAITING)
 *   -> ANGKAT(STRIKE) -> MINIGAME -> HASIL(RESULT) -> SIAP(IDLE).
 *
 * Aturan khusus:
 * - MINIGAME di-latch: bar hilang/bergeser tidak mengeluarkan state. Keluar
 *   hanya lewat kartu HASIL (debounce [resultConfirmFrames]), tombol SIAP
 *   (exit c, harus tanpa bar valid dan tanpa RESULT selama
 *   [minigameExitGraceMs] lalu debounce [confirmFrames]), atau timeout
 *   [minigameNoProofMs] tanpa bar valid (fallback SIAP + event FALLBACK).
 * - SIAP hanya sah dari RESULT, MINIGAME (exit c), atau state awal null.
 *   Dari CASTING/WAITING/STRIKE tampilan SIAP ditolak (transisi ilegal) dan
 *   baru jadi recovery setelah timeout state tersebut.
 * - Tap ANGKAT memanggil [onHookTap] -> MINIGAME langsung tanpa fase tunggu.
 * - Ikan dihitung sekali saat transisi legal MINIGAME -> RESULT.
 */
class FishingStateMachine(
    private val confirmFrames: Int = 2,
    private val resultConfirmFrames: Int = 3,
    private val initNoProofMs: Long = 600L,
    private val castingNoProofMs: Long = 2_000L,
    private val waitingNoProofMs: Long = 3_000L,
    private val strikeNoProofMs: Long = 1_500L,
    private val minigameNoProofMs: Long = 27_000L,
    private val resultNoProofMs: Long = 500L,
    private val fishRearmMs: Long = 600L,
    private val minigameExitGraceMs: Long = 600L,
) {

    private var current: GameState? = null
    private var currentEnteredAt = 0L
    private var lastProofAt = 0L
    private var lastBarProofAt = 0L
    private var initStartedAt = 0L
    private var minigameExitSince = 0L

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
        lastBarProofAt = 0L
        initStartedAt = 0L
        minigameExitSince = 0L
        candidate = null
        candidateCount = 0
        rejectedKey = null
        fishLatch = false
        popupAbsentSince = 0L
    }

    /**
     * Dipanggil service tepat setelah tap tombol ANGKAT/Strike (atau kilat
     * gigitan saat WAITING) ter-queue. State langsung MINIGAME latched tanpa
     * menunggu bukti bar dan mulai loop bar di frame berikutnya.
     */
    fun onHookTap(now: Long, detail: String = "hook_tap"): FsmEvent? {
        val from = current
        if (from != GameState.STRIKE && from != GameState.WAITING) return null
        current = GameState.MINIGAME
        currentEnteredAt = now
        lastProofAt = now
        lastBarProofAt = now
        minigameExitSince = 0L
        candidate = null
        candidateCount = 0
        rejectedKey = null
        return FsmEvent(
            kind = "OK",
            from = from,
            to = GameState.MINIGAME,
            reason = "hook_tap_latched",
            evidence = "$detail ${from.name}->MINIGAME",
            timestampMs = now,
        )
    }

    fun update(evidence: FrameEvidence, now: Long): FsmUpdate {
        if (initStartedAt == 0L) initStartedAt = now
        val events = ArrayList<FsmEvent>(2)
        var fishCaught = false
        val rawTarget = targetFor(evidence, current)
        val target = adjustMinigameExit(evidence, rawTarget, now)
        val detail = evidence.summary()

        // Bar valid menahan latch MINIGAME; hilangnya bar tidak mengubah state.
        if (current == GameState.MINIGAME && evidence.minigameBarValid) {
            lastBarProofAt = now
        }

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
            val need = if (target == GameState.RESULT) resultConfirmFrames else confirmFrames
            if (candidateCount >= need.coerceAtLeast(1)) {
                val from = current
                if (from == null || isLegal(from, target)) {
                    current = target
                    currentEnteredAt = now
                    lastProofAt = now
                    if (target == GameState.MINIGAME) lastBarProofAt = now
                    val okReason = transitionReason(from, target, evidence, now)
                    if (from == GameState.MINIGAME || target == GameState.MINIGAME) {
                        minigameExitSince = 0L
                    }
                    candidate = null
                    candidateCount = 0
                    rejectedKey = null
                    events.add(
                        FsmEvent(
                            kind = "OK",
                            from = from,
                            to = target,
                            reason = okReason,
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
        } else if (nowState == GameState.MINIGAME) {
            // MINIGAME latched: hanya timeout aman tanpa bar valid yang
            // memaksa turun ke SIAP (recovery).
            if (now - lastBarProofAt > minigameNoProofMs) {
                current = GameState.IDLE
                currentEnteredAt = now
                lastProofAt = now
                lastBarProofAt = now
                minigameExitSince = 0L
                candidate = null
                candidateCount = 0
                rejectedKey = null
                events.add(
                    FsmEvent(
                        kind = "FALLBACK",
                        from = GameState.MINIGAME,
                        to = GameState.IDLE,
                        reason = "minigame_no_bar_timeout",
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
                    if (fallback == GameState.MINIGAME) lastBarProofAt = now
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

    private fun adjustMinigameExit(
        evidence: FrameEvidence,
        target: GameState?,
        now: Long,
    ): GameState? {
        if (current != GameState.MINIGAME || target != GameState.IDLE) {
            minigameExitSince = 0L
            return target
        }
        if (evidence.minigameBarValid) {
            minigameExitSince = 0L
            return GameState.MINIGAME
        }
        if (minigameExitSince == 0L) minigameExitSince = now
        if (now - minigameExitSince < minigameExitGraceMs) return GameState.MINIGAME
        return GameState.IDLE
    }

    private fun transitionReason(
        from: GameState?,
        to: GameState,
        evidence: FrameEvidence,
        now: Long,
    ): String = when {
        from == GameState.MINIGAME && to == GameState.IDLE ->
            "minigame_exit_c_no_bar_no_result_${now - minigameExitSince}ms"
        else -> reasonFor(to, evidence)
    }

    private fun targetFor(evidence: FrameEvidence, current: GameState?): GameState? {
        if (evidence.panel == PanelKind.PROFILE) return null
        if (evidence.panel == PanelKind.RESULT) return GameState.RESULT
        if (evidence.panel != PanelKind.NONE) return null

        val hud = evidence.hud

        // MINIGAME latched: HUD hanya dibaca untuk exit c (tombol SIAP).
        if (current == GameState.MINIGAME) {
            return if (hud == HudButton.SIAP) GameState.IDLE else GameState.MINIGAME
        }

        // LEMPAR / hold cast (bar tenaga terlihat) -> CASTING.
        if (hud == HudButton.LEMPAR) {
            return when {
                // Kilat oranye saat menunggu = gigitan, bukan lempar ulang.
                current == GameState.WAITING || current == GameState.STRIKE -> GameState.WAITING
                current == GameState.CASTING -> GameState.CASTING
                evidence.castBarVisible -> GameState.CASTING
                else -> null
            }
        }
        // Bar tenaga masih terlihat walau HUD belum/kembali terbaca.
        if (current == GameState.CASTING && evidence.castBarVisible && hud == null) {
            return GameState.CASTING
        }

        return when (hud) {
            HudButton.SIAP -> GameState.IDLE
            // KAIL (biru "..." setelah lepas) dan MENUNGGU (abu "Angkat")
            // sama-sama fase menunggu gigitan.
            HudButton.KAIL, HudButton.MENUNGGU -> GameState.WAITING
            HudButton.ANGKAT -> GameState.STRIKE
            HudButton.LEMPAR -> null
            null -> null
        }
    }

    /**
     * Hanya transisi sesuai urutan fase game yang sah. SIAP dari
     * CASTING/WAITING/STRIKE sengaja tidak sah (ditolak dan dicatat), supaya
     * biru sejenak setelah LEMPAR tidak dianggap SIAP baru.
     */
    private fun isLegal(from: GameState, to: GameState): Boolean {
        if (from == to) return true
        return when (from) {
            GameState.IDLE -> to == GameState.CASTING
            GameState.CASTING -> to == GameState.WAITING
            GameState.WAITING -> to == GameState.STRIKE
            GameState.STRIKE -> to == GameState.MINIGAME
            // RESULT = kartu hasil (a), IDLE = exit c / timeout recovery.
            GameState.MINIGAME -> to == GameState.RESULT || to == GameState.IDLE
            GameState.RESULT -> to == GameState.IDLE
            GameState.BIG_BITE -> to == GameState.WAITING || to == GameState.IDLE
        }
    }

    private fun proofTimeoutMs(state: GameState): Long = when (state) {
        GameState.CASTING -> castingNoProofMs
        GameState.WAITING -> waitingNoProofMs
        GameState.STRIKE -> strikeNoProofMs
        GameState.MINIGAME -> minigameNoProofMs
        GameState.RESULT -> resultNoProofMs
        GameState.IDLE -> 0L
        GameState.BIG_BITE -> 0L
    }

    private fun reasonFor(state: GameState, evidence: FrameEvidence): String = when (state) {
        GameState.IDLE -> if (evidence.hud == HudButton.SIAP) "hud_siap" else "fallback_idle"
        GameState.CASTING -> "hud_lepar_cast_bar"
        GameState.WAITING -> if (evidence.hud == HudButton.LEMPAR) {
            "orange_bite_on_waiting"
        } else {
            "hud_menunggu_kail"
        }
        GameState.STRIKE -> "hud_angkat_strike"
        GameState.MINIGAME -> "minigame_latched"
        GameState.RESULT -> "result_card_cream_text_pill"
        GameState.BIG_BITE -> "big_bite_annotation"
    }
}
