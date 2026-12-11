package com.elvisgastelum.einklauncher.lan

import java.io.IOException
import java.net.ConnectException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LanFileServerTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val loopback = InetAddress.getByName("127.0.0.1") as Inet4Address
    private val servers = mutableListOf<LanFileServer>()
    private val blockers = mutableListOf<ServerSocket>()
    private var now = 0L

    @After
    fun tearDown() {
        servers.forEach { it.stop() }
        blockers.forEach { it.close() }
    }

    private fun freePort(): Int = ServerSocket(0, 1, loopback).use { it.localPort }

    /** Keeps a port busy, the way another app would. */
    private fun busyPort(): Int = ServerSocket(0, 1, loopback).also { blockers += it }.localPort

    private fun server(
        ports: List<Int>,
        address: Inet4Address? = loopback,
        random: SequenceRandom = SequenceRandom(482913, 105726, 333333),
        timeouts: LanTimeouts = LanTimeouts(),
        realSleep: ((Long) -> Unit)? = null,
    ): LanFileServer = if (realSleep != null) {
        LanFileServer(temp.root, { address }, ports, random = random, sleep = realSleep, timeouts = timeouts)
    } else {
        LanFileServer(
            storageRoot = temp.root,
            addressProvider = { address },
            ports = ports,
            random = random,
            nanoTime = { now },
            sleep = { now += it },
            timeouts = timeouts,
        )
    }.also { servers += it }

    /** Sends [request] and leaves the connection open without reading. */
    private fun openRequest(port: Int, request: String, receiveBuffer: Int? = null): Socket =
        Socket().apply {
            receiveBuffer?.let { receiveBufferSize = it }
            connect(InetSocketAddress(loopback, port))
            soTimeout = 5_000
            getOutputStream().apply {
                write(request.toByteArray(Charsets.UTF_8))
                flush()
            }
        }

    /** Reads until the server closes; fails if it does not within the socket timeout. */
    private fun assertClosedByServer(socket: Socket) {
        val input = socket.getInputStream()
        try {
            while (input.read() >= 0) Unit
        } catch (e: SocketTimeoutException) {
            fail("The server did not close the connection")
        } catch (e: IOException) {
            // Reset by the server: closed.
        }
        socket.close()
    }

    private fun pinRequest(port: Int, pin: String): String {
        val body = "pin=$pin&next=%2F"
        return "POST /signin HTTP/1.1\r\nHost: 127.0.0.1:$port\r\nOrigin: http://127.0.0.1:$port\r\n" +
            "Content-Type: application/x-www-form-urlencoded\r\nContent-Length: ${body.length}\r\n\r\n$body"
    }

    private fun exchange(port: Int, request: String): String =
        Socket(loopback, port).use { socket ->
            socket.soTimeout = 5_000
            socket.getOutputStream().apply {
                write(request.toByteArray(Charsets.UTF_8))
                flush()
            }
            socket.getInputStream().readBytes().toString(Charsets.UTF_8)
        }

    private fun get(port: Int, target: String, cookie: String? = null): String = exchange(
        port,
        "GET $target HTTP/1.1\r\nHost: 127.0.0.1:$port\r\n" + (cookie?.let { "Cookie: $it\r\n" } ?: "") + "\r\n",
    )

    private fun postPin(port: Int, pin: String): String = exchange(port, pinRequest(port, pin))

    private fun sessionCookie(response: String): String =
        Regex("Set-Cookie: (${LanRouter.SESSION_COOKIE}=[^;]+);").find(response)!!.groupValues[1]

    @Test
    fun refusesToStartWithoutWifiAndOpensNoPort() {
        val port = freePort()
        val server = server(listOf(port), address = null)
        assertEquals(LanServerState.Stopped(LanFailure.NoWifi), server.start())
        assertEquals(LanServerState.Stopped(LanFailure.NoWifi), server.state.value)
        ServerSocket(port, 1, loopback).close()
    }

    @Test
    fun listensOnlyOnTheWifiAddressAndReportsItWithItsPort() {
        val port = freePort()
        val server = server(listOf(port))
        val state = server.start()
        assertEquals(LanServerState.Running("http://127.0.0.1:$port", "127.0.0.1", port, "482913"), state)
        assertEquals(state, server.state.value)
        assertEquals(InetSocketAddress(loopback, port), server.boundAddress)
        val response = get(port, "/")
        assertTrue(response, response.startsWith("HTTP/1.1 200 OK\r\n"))
        assertTrue(response.contains("Enter the PIN shown on the phone."))
    }

    @Test
    fun fallsBackToTheNextPortWhenTheFirstCannotBeOpened() {
        val taken = busyPort()
        val port = freePort()
        val state = server(listOf(taken, port)).start() as LanServerState.Running
        assertEquals(port, state.port)
        assertEquals("http://127.0.0.1:$port", state.address)
    }

    @Test
    fun reportsWhenNoPortCanBeOpened() {
        val server = server(listOf(busyPort(), busyPort()))
        assertEquals(LanServerState.Stopped(LanFailure.PortUnavailable), server.start())
    }

    @Test
    fun theAddressLeavesOutOnlyPort80() {
        assertEquals("http://192.168.1.5", lanAddress("192.168.1.5", 80))
        assertEquals("http://192.168.1.5:8080", lanAddress("192.168.1.5", 8080))
    }

    @Test
    fun hostHeaderMustNameThePhone() {
        listOf("192.168.1.5", "192.168.1.5:8080", "hibreak.local", "HiBreak.local:8080", "my-phone.local").forEach {
            assertTrue(it, isLanHost(it, "192.168.1.5"))
        }
        listOf(
            "",
            "evil.example",
            "192.168.1.50",
            "192.168.1.5.evil.example",
            "hibreak.local.evil.example",
            ".local",
            "bad host.local",
            "192.168.1.5:80x",
            "[::1]:8080",
        ).forEach { assertFalse(it, isLanHost(it, "192.168.1.5")) }
    }

    @Test
    fun aVeryLongLocalHostIsRefusedWithoutThrowing() {
        // About 14 KB of labels used to overflow the regex stack before sign-in.
        assertFalse(isLanHost("a.".repeat(7000) + "local", "192.168.1.5"))
        assertFalse(isLanHost("a".repeat(64) + ".local", "192.168.1.5"))
        assertTrue(isLanHost("a".repeat(63) + ".local", "192.168.1.5"))
    }

    @Test
    fun startingTwiceKeepsTheSameServer() {
        val port = freePort()
        val server = server(listOf(port))
        val first = server.start()
        assertEquals(first, server.start())
    }

    @Test
    fun stopClosesTheListenerAndEveryOpenConnection() {
        val port = freePort()
        val server = server(listOf(port))
        server.start()
        val idle = Socket(loopback, port)
        idle.soTimeout = 5_000
        idle.getOutputStream().write("GET / HTTP/1.1\r\n".toByteArray())
        waitUntil { server.openConnections == 1 }

        server.stop()

        assertEquals(LanServerState.Stopped(), server.state.value)
        val read = try {
            idle.getInputStream().read()
        } catch (e: SocketTimeoutException) {
            fail("The open connection was not closed")
        } catch (e: IOException) {
            -1
        }
        assertEquals(-1, read)
        idle.close()
        assertThrows(ConnectException::class.java) { Socket(loopback, port).close() }
        assertEquals(0, server.openConnections)
    }

    @Test
    fun eachStartMakesANewPinAndEndsOldSessions() {
        val port = freePort()
        val server = server(listOf(port))
        server.start()
        val cookie = sessionCookie(postPin(port, "482913"))
        assertTrue(get(port, "/", cookie).contains("aria-current=\"page\">Storage<"))

        server.stop()
        val restarted = server.start() as LanServerState.Running

        assertEquals(port, restarted.port)
        assertNotEquals("482913", restarted.pin)
        assertTrue(get(port, "/", cookie).contains("Enter the PIN shown on the phone."))
    }

    @Test
    fun aPinRenewedAfterFiveWrongTriesReachesTheState() {
        val port = freePort()
        val server = server(listOf(port))
        server.start()
        repeat(LanAuth.MAX_WRONG_PINS) { postPin(port, "000000") }
        assertEquals("105726", (server.state.value as LanServerState.Running).pin)
    }

    @Test
    fun malformedRequestsGetAnAnswerAndTheServerKeepsRunning() {
        val port = freePort()
        server(listOf(port)).start()
        assertTrue(exchange(port, "BROKEN\r\n\r\n").startsWith("HTTP/1.1 400 Bad Request\r\n"))
        assertTrue(get(port, "/").startsWith("HTTP/1.1 200 OK\r\n"))
    }

    @Test
    fun stoppingWhileAPinCheckWaitsForItsTurnDoesNotCrash() {
        val uncaught = mutableListOf<Throwable>()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, e -> synchronized(uncaught) { uncaught += e } }
        try {
            val port = freePort()
            val sleeping = CountDownLatch(1)
            val server = server(listOf(port)) { nanos ->
                sleeping.countDown()
                Thread.sleep(nanos / 1_000_000, (nanos % 1_000_000).toInt())
            }
            server.start()
            postPin(port, "000000")
            // The second check within a second waits for its turn in a real sleep.
            val waiting = openRequest(port, pinRequest(port, "000000"))
            assertTrue("The check never waited", sleeping.await(5, TimeUnit.SECONDS))

            server.stop()

            assertClosedByServer(waiting)
            Thread.sleep(LanAuth.MIN_CHECK_INTERVAL_NANOS / 1_000_000)
            assertEquals(emptyList<Throwable>(), synchronized(uncaught) { uncaught.toList() })
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(previous)
        }
    }

    @Test
    fun aRequestWhoseBodyStallsIsDropped() {
        val port = freePort()
        val server = server(listOf(port), timeouts = LanTimeouts(requestMillis = 300, writeIdleMillis = 300, checkEveryMillis = 50))
        server.start()
        val stalled = openRequest(
            port,
            "POST /signin HTTP/1.1\r\nHost: 127.0.0.1:$port\r\nOrigin: http://127.0.0.1:$port\r\n" +
                "Content-Type: application/x-www-form-urlencoded\r\nContent-Length: 100\r\n\r\npin=1",
        )
        assertClosedByServer(stalled)
        waitUntil { server.openConnections == 0 }
        assertTrue(get(port, "/").startsWith("HTTP/1.1 200 OK\r\n"))
    }

    @Test
    fun aDownloadNobodyReadsIsDropped() {
        java.io.File(temp.root, "big.bin").writeBytes(ByteArray(16 * 1024 * 1024))
        val port = freePort()
        val server = server(listOf(port), timeouts = LanTimeouts(requestMillis = 2_000, writeIdleMillis = 300, checkEveryMillis = 50))
        server.start()
        val cookie = sessionCookie(postPin(port, "482913"))
        val stalled = openRequest(
            port,
            "GET /download?path=big.bin HTTP/1.1\r\nHost: 127.0.0.1:$port\r\nCookie: $cookie\r\n\r\n",
            receiveBuffer = 4096,
        )
        waitUntil { server.openConnections == 0 }
        stalled.close()
    }

    @Test
    fun timeoutsMustBePositive() {
        assertThrows(IllegalArgumentException::class.java) { LanTimeouts(checkEveryMillis = 0) }
        assertThrows(IllegalArgumentException::class.java) { LanTimeouts(requestMillis = -1) }
        assertThrows(IllegalArgumentException::class.java) { LanTimeouts(writeIdleMillis = 0) }
    }

    @Test
    fun stoppingAStoppedServerIsHarmless() {
        val server = server(listOf(freePort()))
        server.stop()
        assertEquals(LanServerState.Stopped(), server.state.value)
    }

    private fun waitUntil(condition: () -> Boolean) {
        val deadline = System.nanoTime() + 5_000_000_000
        while (!condition()) {
            if (System.nanoTime() > deadline) fail("Timed out")
            Thread.sleep(10)
        }
    }
}
