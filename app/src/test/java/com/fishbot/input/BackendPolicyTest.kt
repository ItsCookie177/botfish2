package com.fishbot.input

import org.junit.Assert.assertEquals
import org.junit.Test

class BackendPolicyTest {

    @Test
    fun autoOrderPrefersShizukuThenRootThenAdb() {
        assertEquals(
            listOf(BackendKind.SHIZUKU, BackendKind.ROOT, BackendKind.ADB),
            BackendPolicy.autoOrder(
                shizukuReady = true,
                rootGranted = true,
                adbReady = true,
            ),
        )
    }

    @Test
    fun autoOrderSkipsUnavailableOrUnprovenRoot() {
        assertEquals(
            listOf(BackendKind.ADB),
            BackendPolicy.autoOrder(
                shizukuReady = false,
                rootGranted = false,
                adbReady = true,
            ),
        )
        assertEquals(
            emptyList<BackendKind>(),
            BackendPolicy.autoOrder(
                shizukuReady = false,
                rootGranted = false,
                adbReady = false,
            ),
        )
    }

    @Test
    fun quietStartNeverAutoPromptsRoot() {
        assertEquals(
            BackendPreference.AUTO,
            BackendPolicy.quietStartPreference(BackendPreference.ROOT),
        )
        assertEquals(
            BackendPreference.ADB,
            BackendPolicy.quietStartPreference(BackendPreference.ADB),
        )
        assertEquals(
            BackendPreference.SHIZUKU,
            BackendPolicy.quietStartPreference(BackendPreference.SHIZUKU),
        )
    }

    @Test
    fun fallbackMessageExplainsMissingBackend() {
        assertEquals(
            "Tidak ada backend. Aktifkan Shizuku + izin, root, atau pairing ADB.",
            BackendPolicy.fallbackMessage(false, false, false, null),
        )
        assertEquals(
            "Shizuku: boom",
            BackendPolicy.fallbackMessage(true, false, false, "Shizuku: boom"),
        )
    }
}
