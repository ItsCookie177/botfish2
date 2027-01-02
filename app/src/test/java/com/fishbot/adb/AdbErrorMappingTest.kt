package com.fishbot.adb

import io.github.muntashirakon.adb.AdbAuthenticationFailedException
import io.github.muntashirakon.adb.AdbPairingRequiredException
import java.io.IOException
import java.net.SocketTimeoutException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdbErrorMappingTest {

    @Test
    fun pairingRequiredMapsToPairingFailed() {
        val (kind, message) = mapAdbConnectFailure(AdbPairingRequiredException("pair"))
        assertEquals(AdbSetupManager.ErrorKind.PAIRING_FAILED, kind)
        assertTrue(message.contains("pairing ulang"))
    }

    @Test
    fun authenticationFailureMapsToAuthFailed() {
        val (kind, _) = mapAdbConnectFailure(AdbAuthenticationFailedException())
        assertEquals(AdbSetupManager.ErrorKind.AUTH_FAILED, kind)
    }

    @Test
    fun timeoutsMapToPairingTimeout() {
        assertEquals(
            AdbSetupManager.ErrorKind.PAIRING_TIMEOUT,
            mapAdbConnectFailure(SocketTimeoutException("timeout")).first,
        )
        assertEquals(
            AdbSetupManager.ErrorKind.PAIRING_TIMEOUT,
            mapAdbConnectFailure(InterruptedException("sleep")).first,
        )
    }

    @Test
    fun genericIoErrorMapsToConnectFailedWithDetail() {
        val (kind, message) = mapAdbConnectFailure(IOException("connection refused"))
        assertEquals(AdbSetupManager.ErrorKind.CONNECT_FAILED, kind)
        assertTrue(message.contains("connection refused"))
    }
}
