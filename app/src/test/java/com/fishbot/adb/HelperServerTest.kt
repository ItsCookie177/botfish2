package com.fishbot.adb

import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HelperServerTest {

    private class RecordingInjector : TouchInjector {
        val downs = AtomicInteger(0)
        val ups = AtomicInteger(0)
        val taps = AtomicInteger(0)
        @Volatile var lastX = 0f
        @Volatile var lastY = 0f

        override fun injectDown(x: Float, y: Float): Boolean {
            lastX = x
            lastY = y
            downs.incrementAndGet()
            return true
        }

        override fun injectUp(): Boolean {
            ups.incrementAndGet()
            return true
        }

        override fun injectTap(x: Float, y: Float, holdMs: Long): Boolean {
            lastX = x
            lastY = y
            taps.incrementAndGet()
            return true
        }
    }

    private class Client(port: Int, token: String) : AutoCloseable {
        val socket = Socket()
        val reader: BufferedReader
        val writer: BufferedWriter

        init {
            socket.connect(InetSocketAddress(AdbProtocol.LOOPBACK, port), 1_500)
            socket.soTimeout = 2_000
            reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
            writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
            send(AdbProtocol.auth(token))
        }

        fun send(line: String) {
            writer.write(line)
            writer.write("\n")
            writer.flush()
        }

        fun readLine(): String? = reader.readLine()

        override fun close() {
            runCatching { socket.close() }
        }
    }

    private fun waitUntil(timeoutMs: Long = 2_000, condition: () -> Boolean): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return true
            Thread.sleep(15)
        }
        return condition()
    }

    private fun startServer(
        injector: RecordingInjector,
        token: String,
        heartbeatTimeoutMs: Long = 1_500,
    ): Pair<HelperServer, Int> {
        var port = -1
        val server = HelperServer(
            token = token,
            injector = injector,
            heartbeatTimeoutMs = heartbeatTimeoutMs,
            idleExitMs = 60_000,
            onHello = { line ->
                val parsed = AdbProtocol.parseHello(line)
                requireNotNull(parsed) { "hello tidak valid: $line" }
                port = parsed.second
            },
            log = { },
        )
        server.start()
        require(port in 1..65535) { "port helper tidak didapat" }
        return server to port
    }

    @Test
    fun rejectsWrongToken() {
        val token = "a".repeat(32)
        val injector = RecordingInjector()
        val (server, port) = startServer(injector, token)
        try {
            Client(port, "wrong-token-wrong-token-wrong-token").use { client ->
                assertNull(client.readLine())
            }
            assertEquals(0, injector.downs.get())
            assertTrue(waitUntil { injector.ups.get() == 0 })
        } finally {
            server.close()
        }
    }

    @Test
    fun downThenDisconnectReleasesHeldTouch() {
        val token = "b".repeat(32)
        val injector = RecordingInjector()
        val (server, port) = startServer(injector, token)
        try {
            val client = Client(port, token)
            assertEquals(AdbProtocol.ok(), client.readLine())
            client.send(AdbProtocol.down(120.5f, 340.25f))
            assertEquals(AdbProtocol.ok(), client.readLine())
            assertEquals(1, injector.downs.get())
            assertEquals(120.5f, injector.lastX, 0.001f)
            assertEquals(340.25f, injector.lastY, 0.001f)
            assertEquals(0, injector.ups.get())
            client.close()
            assertTrue(waitUntil { injector.ups.get() >= 1 })
        } finally {
            server.close()
        }
    }

    @Test
    fun heartbeatTimeoutReleasesHeldTouch() {
        val token = "c".repeat(32)
        val injector = RecordingInjector()
        val (server, port) = startServer(injector, token, heartbeatTimeoutMs = 120)
        try {
            Client(port, token).use { client ->
                assertEquals(AdbProtocol.ok(), client.readLine())
                client.send(AdbProtocol.down(50f, 60f))
                assertEquals(AdbProtocol.ok(), client.readLine())
                assertEquals(1, injector.downs.get())
                assertTrue("watchdog harus melepas sentuhan", waitUntil { injector.ups.get() >= 1 })
            }
        } finally {
            server.close()
        }
    }

    @Test
    fun pingKeepsHoldAliveAndProbeDoesNotReleaseOwner() {
        val token = "d".repeat(32)
        val injector = RecordingInjector()
        val (server, port) = startServer(injector, token, heartbeatTimeoutMs = 2_000)
        try {
            val owner = Client(port, token)
            assertEquals(AdbProtocol.ok(), owner.readLine())
            owner.send(AdbProtocol.down(10f, 20f))
            assertEquals(AdbProtocol.ok(), owner.readLine())

            Client(port, token).use { probe ->
                assertEquals(AdbProtocol.ok(), probe.readLine())
                probe.send(AdbProtocol.ping())
                assertEquals(AdbProtocol.pong(), probe.readLine())
            }
            Thread.sleep(120)
            assertEquals("probe tidak boleh melepas DOWN pemilik", 0, injector.ups.get())

            owner.send(AdbProtocol.ping())
            assertEquals(AdbProtocol.pong(), owner.readLine())
            assertEquals(0, injector.ups.get())

            owner.close()
            assertTrue(waitUntil { injector.ups.get() >= 1 })
        } finally {
            server.close()
        }
    }

    @Test
    fun tapForwardsCoordinatesAndHold() {
        val token = "e".repeat(32)
        val injector = RecordingInjector()
        val (server, port) = startServer(injector, token)
        try {
            Client(port, token).use { client ->
                assertEquals(AdbProtocol.ok(), client.readLine())
                client.send(AdbProtocol.tap(77f, 88f, 45L))
                assertEquals(AdbProtocol.ok(), client.readLine())
                assertEquals(1, injector.taps.get())
                assertEquals(77f, injector.lastX, 0.001f)
                assertEquals(88f, injector.lastY, 0.001f)
            }
        } finally {
            server.close()
        }
    }
}
