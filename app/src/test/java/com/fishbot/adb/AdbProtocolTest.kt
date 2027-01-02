package com.fishbot.adb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdbProtocolTest {

    @Test
    fun pairingCodeMustBeSixDigits() {
        assertTrue(AdbProtocol.isValidPairingCode("123456"))
        assertTrue(AdbProtocol.isValidPairingCode(" 654321 "))
        assertFalse(AdbProtocol.isValidPairingCode("12345"))
        assertFalse(AdbProtocol.isValidPairingCode("1234567"))
        assertFalse(AdbProtocol.isValidPairingCode("12a456"))
        assertFalse(AdbProtocol.isValidPairingCode(""))
    }

    @Test
    fun newTokenIsRandomUrlSafeAndLongEnough() {
        val a = AdbProtocol.newToken()
        val b = AdbProtocol.newToken()
        assertNotEquals(a, b)
        assertTrue(AdbProtocol.isValidToken(a))
        assertTrue(a.length >= 40)
        assertTrue(a.matches(Regex("[A-Za-z0-9_-]+")))
        assertFalse(AdbProtocol.isValidToken("short"))
    }

    @Test
    fun helloAndAuthRoundTrip() {
        val token = AdbProtocol.newToken()
        val hello = AdbProtocol.hello(token, 43210)
        assertEquals(token to 43210, AdbProtocol.parseHello(hello))
        assertNull(AdbProtocol.parseHello("HELLO $token"))
        assertNull(AdbProtocol.parseHello("HELLO $token 70000"))
        assertNull(AdbProtocol.parseHello("HELLO short 1234"))
        assertNull(AdbProtocol.parseHello("BYE $token 1234"))

        assertEquals(token, AdbProtocol.parseAuth(AdbProtocol.auth(token)))
        assertNull(AdbProtocol.parseAuth("AUTH short"))
        assertNull(AdbProtocol.parseAuth("PING"))
    }

    @Test
    fun downParsesFiniteCoordinates() {
        val target = AdbProtocol.TouchTarget()
        assertTrue(AdbProtocol.parseDown("DOWN 100.5 200.25", target))
        assertEquals(100.5f, target.x, 0.001f)
        assertEquals(200.25f, target.y, 0.001f)
        assertFalse(AdbProtocol.parseDown("DOWN NaN 10", target))
        assertFalse(AdbProtocol.parseDown("DOWN 10 Infinity", target))
        assertFalse(AdbProtocol.parseDown("DOWN 10", target))
        assertFalse(AdbProtocol.parseDown("UP", target))
    }

    @Test
    fun tapParsesAndClampsHold() {
        val target = AdbProtocol.TouchTarget()
        assertEquals(40L, AdbProtocol.parseTap("TAP 10 20 40", target))
        assertEquals(10f, target.x, 0.001f)
        assertEquals(20f, target.y, 0.001f)
        assertEquals(2_000L, AdbProtocol.parseTap("TAP 10 20 99999", target))
        assertEquals(1L, AdbProtocol.parseTap("TAP 10 20 0", target))
        assertNull(AdbProtocol.parseTap("TAP 10 20", target))
        assertNull(AdbProtocol.parseTap("TAP x 20 40", target))
    }

    @Test
    fun commandsAreWellFormed() {
        assertEquals("PING", AdbProtocol.ping())
        assertEquals("PONG", AdbProtocol.pong())
        assertEquals("OK", AdbProtocol.ok())
        assertEquals("UP", AdbProtocol.up())
        assertEquals("SHUTDOWN", AdbProtocol.shutdown())
        assertEquals("DOWN 10.25 20.5", AdbProtocol.down(10.25f, 20.5f))
        assertEquals("TAP 10.25 20.5 40", AdbProtocol.tap(10.25f, 20.5f, 40L))
        assertNotNull(AdbProtocol.hello(AdbProtocol.newToken(), 1234))
    }
}
