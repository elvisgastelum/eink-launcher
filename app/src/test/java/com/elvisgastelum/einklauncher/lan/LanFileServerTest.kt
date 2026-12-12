package com.elvisgastelum.einklauncher.lan

import com.elvisgastelum.einklauncher.domain.tasks.TaskCounts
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
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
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

    private fun minutesInNanos(minutes: Long): Long = TimeUnit.MINUTES.toNanos(minutes)

    private fun freePort(): Int = ServerSocket(0, 1, loopback).use { it.localPort }

    /** Keeps a port busy, the way another app would. */
    private fun busyPort(): Int = ServerSocket(0, 1, loopback).also { blockers += it }.localPort

    private fun server(
        ports: List<Int>,
        address: Inet4Address? = loopback,
        random: SequenceRandom = SequenceRandom(482913, 105726, 333333),
        timeouts: LanTimeouts = LanTimeouts(),
        announcer: LanNameAnnouncer = LanNameAnnouncer.None,
        taskCounts: () -> TaskCounts? = { null },
        // Last, so a test can pass it as a trailing lambda.
        realSleep: ((Long) -> Unit)? = null,
    ): LanFileServer = if (realSleep != null) {
        LanFileServer(temp.root, { address }, ports, random = random, sleep = realSleep, timeouts = timeouts, announcer = announcer, taskCounts = taskCounts)
    } else {
        LanFileServer(
            storageRoot = temp.root,
            addressProvider = { address },
            ports = ports,
            random = random,
            nanoTime = { now },
            sleep = { now += it },
            timeouts = timeouts,
            announcer = announcer,
            taskCounts = taskCounts,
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
        // No announcer here, so the default name is tried and only the IP address works.
        assertEquals(
            LanServerState.Running(
                "http://127.0.0.1:$port",
                "127.0.0.1",
                port,
                "482913",
                localHost = "eink-launcher.local",
                nameStatus = LanNameStatus.Unavailable,
            ),
            state,
        )
        assertEquals(state, server.state.value)
        assertEquals(InetSocketAddress(loopback, port), server.boundAddress)
        val response = get(port, "/")
        assertTrue(response, response.startsWith("HTTP/1.1 200 OK\r\n"))
        assertTrue(response.contains("Enter the PIN shown on the phone."))
    }

    @Test
    fun signedOutRequestsDoNotCountAsActivityForTheIdleStop() {
        val port = freePort()
        val server = server(listOf(port))
        server.start()
        now += minutesInNanos(10)

        // A device on the Wi-Fi probing the port: the PIN page, a stray path, an unknown host, a refused method.
        assertTrue(get(port, "/").contains("Enter the PIN shown on the phone."))
        get(port, "/files?path=")
        exchange(port, "GET / HTTP/1.1\r\nHost: evil.example\r\n\r\n")
        exchange(port, "PUT / HTTP/1.1\r\nHost: 127.0.0.1:$port\r\n\r\n")
        waitUntil { server.openConnections == 0 }

        assertEquals(10 * 60_000L, server.activity.idleMillis())
    }

    @Test
    fun aPinFormAndSignedInRequestsCountAsActivityForTheIdleStop() {
        val port = freePort()
        val server = server(listOf(port))
        server.start()
        now += minutesInNanos(10)

        val cookie = sessionCookie(postPin(port, "482913"))
        waitUntil { server.openConnections == 0 }
        assertEquals(0L, server.activity.idleMillis())

        now += minutesInNanos(10)
        assertEquals(10 * 60_000L, server.activity.idleMillis())
        get(port, "/", cookie)
        waitUntil { server.openConnections == 0 }

        assertEquals(0L, server.activity.idleMillis())
    }

    @Test
    fun malformedPinFormsDoNotCountAsActivityButACountedPinDoes() {
        val port = freePort()
        val server = server(listOf(port))
        server.start()
        now += minutesInNanos(10)

        // Neither reaches the wrong-PIN lockout, so neither may keep sharing from going idle.
        exchange(
            port,
            "POST /signin HTTP/1.1\r\nHost: 127.0.0.1:$port\r\nOrigin: http://127.0.0.1:$port\r\n" +
                "Content-Type: application/x-www-form-urlencoded\r\nContent-Length: 0\r\n\r\n",
        )
        postPin(port, "12")
        waitUntil { server.openConnections == 0 }
        assertEquals(10 * 60_000L, server.activity.idleMillis())

        // A wrong six-digit PIN counts towards the lockout, so it counts as activity too.
        postPin(port, "000000")
        waitUntil { server.openConnections == 0 }
        assertEquals(0L, server.activity.idleMillis())
    }

    @Test
    fun aRequestStillArrivingIsNeverIdle() {
        val port = freePort()
        val server = server(listOf(port))
        server.start()
        val cookie = sessionCookie(postPin(port, "482913"))
        waitUntil { server.openConnections == 0 }
        // The head is in, but the upload's body is still on its way: the computer is busy with the phone.
        val head = uploadHead(port, cookie, "", 100) + "--b0undary\r\n"
        now += minutesInNanos(10)
        val socket = openRequest(port, head)
        waitUntil { server.activity.idleMillis() == 0L }

        now += minutesInNanos(60)
        assertEquals(0L, server.activity.idleMillis())

        socket.close()
        // The request ends with its connection: idle time counts from then.
        waitUntil { server.openConnections == 0 }
        now += minutesInNanos(1)
        assertEquals(60_000L, server.activity.idleMillis())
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
    fun hostHeaderMustNameThePhoneAsAnnouncedWithTheBoundPort() {
        listOf("192.168.1.5:8080", "hibreak.local:8080", "HiBreak.LOCAL:8080").forEach {
            assertTrue(it, isLanHost(it, "192.168.1.5", 8080, "hibreak.local"))
        }
        listOf(
            "",
            ":8080",
            "192.168.1.5",
            "hibreak.local",
            "192.168.1.5:80",
            "hibreak.local:80",
            "hibreak.local:08080",
            "hibreak.local:",
            "hibreak.local:8080x",
            "my-phone.local:8080",
            "other.local:8080",
            "hibreak.local.evil.example:8080",
            "evil.example:8080",
            "192.168.1.50:8080",
            "192.168.1.5.evil.example:8080",
            ".local:8080",
            "hibreak.local.:8080",
            "[::1]:8080",
            // Unicode case rules match the Kelvin sign with k and the dotless i with I; a Host header never may.
            "hibrea\u212A.local:8080",
            "h\u0131break.local:8080",
        ).forEach { assertFalse(it, isLanHost(it, "192.168.1.5", 8080, "hibreak.local")) }
    }

    @Test
    fun onPort80TheHostMayLeaveThePortOut() {
        listOf("192.168.1.5", "192.168.1.5:80", "hibreak.local", "HIBREAK.local:80").forEach {
            assertTrue(it, isLanHost(it, "192.168.1.5", 80, "hibreak.local"))
        }
        listOf("192.168.1.5:8080", "hibreak.local:8080", "other.local").forEach {
            assertFalse(it, isLanHost(it, "192.168.1.5", 80, "hibreak.local"))
        }
    }

    @Test
    fun withoutAnAnnouncedNameOnlyTheAddressIsAccepted() {
        assertTrue(isLanHost("192.168.1.5:8080", "192.168.1.5", 8080, localHost = null))
        assertFalse(isLanHost("hibreak.local:8080", "192.168.1.5", 8080, localHost = null))
    }

    @Test
    fun aVeryLongHostIsRefusedWithoutThrowing() {
        assertFalse(isLanHost("a.".repeat(7000) + "local", "192.168.1.5", 80, "hibreak.local"))
        assertFalse(isLanHost("a".repeat(100_000) + ":8080", "192.168.1.5", 8080, "hibreak.local"))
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
        assertTrue(get(port, "/files", cookie).contains("aria-current=\"page\">Storage<"))

        server.stop()
        val restarted = server.start() as LanServerState.Running

        assertEquals(port, restarted.port)
        assertNotEquals("482913", restarted.pin)
        assertTrue(get(port, "/", cookie).contains("Enter the PIN shown on the phone."))
    }

    @Test
    fun thePinPageReadsEInkLauncher() {
        val port = freePort()
        server(listOf(port)).start()

        val html = get(port, "/")

        assertTrue(html.contains("<h1>E-Ink Launcher</h1>"))
        assertTrue(html.contains("<title>E-Ink Launcher</title>"))
        assertFalse(html.contains("Sign in"))
        assertFalse(html.contains("hibreak", ignoreCase = true))
    }

    @Test
    fun theHubShowsTheTaskCountsTheServerIsGiven() {
        val port = freePort()
        server(listOf(port), taskCounts = { TaskCounts(6, 2, 3, 4, 5) }).start()
        val cookie = sessionCookie(postPin(port, "482913"))

        assertTrue(get(port, "/", cookie).contains("6 open · 2 today"))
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
        assertThrows(IllegalArgumentException::class.java) { LanTimeouts(headMillis = 0) }
        assertThrows(IllegalArgumentException::class.java) { LanTimeouts(lingerMillis = 0) }
    }

    @Test
    fun fifteenWrongPinsStopSharingWithTheReasonAndTellTheBrowser() {
        val port = freePort()
        // The first PIN, two renewed ones, then the PIN of the restart at the end.
        val server = server(listOf(port), random = SequenceRandom(482913, 105726, 333333, 271828))
        server.start()
        repeat(LanAuth.MAX_WRONG_PINS_PER_SESSION - 1) { postPin(port, "000000") }
        assertTrue(server.state.value is LanServerState.Running)

        val last = postPin(port, "000000")

        assertTrue(last, last.startsWith("HTTP/1.1 403 Forbidden\r\n"))
        assertTrue(last, last.contains("Too many wrong PINs."))
        waitUntil { server.state.value == LanServerState.Stopped(LanFailure.TooManyWrongPins) }
        assertThrows(ConnectException::class.java) { Socket(loopback, port).close() }
        // The port is free again, so starting on the phone works at once.
        server.start()
        assertTrue(server.state.value.toString(), server.state.value is LanServerState.Running)
    }

    @Test
    fun oneClientCanHoldAtMostSixConnections() {
        val port = freePort()
        val server = server(listOf(port))
        server.start()
        val held = List(LanFileServer.MAX_CONNECTIONS_PER_CLIENT) { openRequest(port, "GET / HTTP/1.1\r\n") }
        waitUntil { server.openConnections == LanFileServer.MAX_CONNECTIONS_PER_CLIENT }

        val extra = openRequest(port, "GET / HTTP/1.1\r\nHost: 127.0.0.1:$port\r\n\r\n")
        val answer = try {
            extra.getInputStream().readBytes()
        } catch (e: SocketTimeoutException) {
            throw AssertionError("The extra connection was neither answered nor closed", e)
        } catch (e: IOException) {
            ByteArray(0)
        }
        extra.close()
        assertEquals("", answer.toString(Charsets.UTF_8))
        assertEquals(LanFileServer.MAX_CONNECTIONS_PER_CLIENT, server.openConnections)

        held.first().close()
        waitUntil { server.openConnections == LanFileServer.MAX_CONNECTIONS_PER_CLIENT - 1 }
        assertTrue(get(port, "/").startsWith("HTTP/1.1 200 OK\r\n"))
        held.drop(1).forEach { it.close() }
    }

    @Test
    fun anUploadThatKeepsMovingOutlivesTheRequestDeadline() {
        val port = freePort()
        val timeouts = LanTimeouts(requestMillis = 400, writeIdleMillis = 2_000, checkEveryMillis = 50, headMillis = 2_000)
        val server = server(listOf(port), timeouts = timeouts)
        server.start()
        val cookie = sessionCookie(postPin(port, "482913"))
        val content = ByteArray(20 * 32 * 1024) { (it % 251).toByte() }
        val body = "--b0undary\r\nContent-Disposition: form-data; name=\"files\"; filename=\"big.bin\"\r\n\r\n".toByteArray() +
            content + "\r\n--b0undary--\r\n".toByteArray()
        val answer = Socket(loopback, port).use { socket ->
            socket.soTimeout = 5_000
            val out = socket.getOutputStream()
            out.write(uploadHead(port, cookie, "", body.size.toLong()).toByteArray())
            // About a second in all, well past the 400 ms deadline, but 64 KB arrives every 100 ms.
            var at = 0
            while (at < body.size) {
                val n = minOf(32 * 1024, body.size - at)
                out.write(body, at, n)
                out.flush()
                at += n
                Thread.sleep(50)
            }
            socket.getInputStream().readBytes().toString(Charsets.UTF_8)
        }
        assertTrue(answer, answer.startsWith("HTTP/1.1 303 See Other\r\n"))
        assertTrue(content.contentEquals(java.io.File(temp.root, "big.bin").readBytes()))
    }

    @Test
    fun aRefusedUploadStillGetsItsAnswerWhileItsBodyArrives() {
        val port = freePort()
        val server = server(listOf(port))
        server.start()
        val cookie = sessionCookie(postPin(port, "482913"))
        val answer = Socket(loopback, port).use { socket ->
            socket.soTimeout = 5_000
            val out = socket.getOutputStream()
            // The folder does not exist, so the answer comes before the body is read.
            out.write(uploadHead(port, cookie, "Missing", 4_000_000).toByteArray())
            out.write(ByteArray(512 * 1024))
            out.flush()
            val input = socket.getInputStream()
            val head = StringBuilder()
            while (!head.endsWith("\r\n\r\n")) {
                val b = input.read()
                if (b < 0) break
                head.append(b.toChar())
            }
            head.toString()
        }
        assertTrue(answer, answer.startsWith("HTTP/1.1 303 See Other\r\n"))
        assertTrue(answer, answer.contains("Location: /files\r\n"))
    }

    @Test
    fun aRefusedUploadIsReadToItsEndWhileItKeepsMovingThenClosed() {
        val port = freePort()
        val timeouts = LanTimeouts(requestMillis = 400, writeIdleMillis = 2_000, checkEveryMillis = 50, headMillis = 2_000)
        val server = server(listOf(port), timeouts = timeouts)
        server.start()
        val cookie = sessionCookie(postPin(port, "482913"))
        val body = ByteArray(20 * 32 * 1024)
        Socket(loopback, port).use { socket ->
            socket.soTimeout = 5_000
            val out = socket.getOutputStream()
            // The folder does not exist, so the answer goes out first; the body then takes about a second, well
            // past the 400 ms deadline, but 64 KB arrives every 100 ms.
            out.write(uploadHead(port, cookie, "Missing", body.size.toLong()).toByteArray())
            var at = 0
            while (at < body.size) {
                val n = minOf(32 * 1024, body.size - at)
                out.write(body, at, n)
                out.flush()
                at += n
                Thread.sleep(50)
            }
            val answer = socket.getInputStream().readBytes().toString(Charsets.UTF_8)
            assertTrue(answer, answer.startsWith("HTTP/1.1 303 See Other\r\n"))
            // The whole body was read, so the server closes now, while this browser still holds the socket.
            val deadline = System.nanoTime() + 2_000_000_000
            while (server.openConnections > 0 && System.nanoTime() < deadline) Thread.sleep(10)
            assertEquals(0, server.openConnections)
        }
    }

    @Test
    fun aBodyNobodyReadsIsDroppedOnlyUntilTheLingerLimitHoweverItTrickles() {
        val port = freePort()
        val timeouts = LanTimeouts(
            requestMillis = 400,
            writeIdleMillis = 2_000,
            checkEveryMillis = 50,
            headMillis = 2_000,
            lingerMillis = 500,
        )
        val server = server(listOf(port), timeouts = timeouts)
        server.start()
        Socket(loopback, port).use { socket ->
            socket.soTimeout = 5_000
            val out = socket.getOutputStream()
            // No PIN: the PIN page answers at once, and the body then keeps coming, 64 KB every 100 ms.
            out.write("GET / HTTP/1.1\r\nHost: 127.0.0.1:$port\r\nContent-Length: 999999999\r\n\r\n".toByteArray())
            val chunk = ByteArray(64 * 1024)
            val started = System.nanoTime()
            var closed = false
            while (!closed && System.nanoTime() - started < 3_000_000_000) {
                try {
                    out.write(chunk)
                    out.flush()
                } catch (e: IOException) {
                    closed = true
                }
                if (server.openConnections == 0) closed = true
                Thread.sleep(100)
            }
            assertTrue("The connection was held while the body trickled", closed)
        }
    }

    private fun uploadHead(port: Int, cookie: String, path: String, length: Long): String =
        "POST /upload?path=$path HTTP/1.1\r\nHost: 127.0.0.1:$port\r\nOrigin: http://127.0.0.1:$port\r\nCookie: $cookie\r\n" +
            "Content-Type: multipart/form-data; boundary=b0undary\r\nContent-Length: $length\r\n\r\n"

    @Test
    fun aSlowRequestHeadIsDroppedLongBeforeTheBodyDeadline() {
        val port = freePort()
        val timeouts = LanTimeouts(headMillis = 200, requestMillis = 20_000, writeIdleMillis = 20_000, checkEveryMillis = 50)
        val server = server(listOf(port), timeouts = timeouts)
        server.start()
        // assertClosedByServer gives up after 5 seconds, long before the 20-second body deadline.
        assertClosedByServer(openRequest(port, "GET / HTTP/1.1\r\nHost: 127.0.0.1:$port\r\n"))
        waitUntil { server.openConnections == 0 }
    }

    @Test
    fun stopStillStopsWhenTheLastConnectionClosesWhileItRuns() {
        val port = freePort()
        val server = server(listOf(port))
        server.start()
        val browser = openRequest(port, "GET / HTTP/1.1\r\n")
        waitUntil { server.openConnections == 1 }
        // Between stop() counting the one connection and reading it, the browser closes it and the server drops it.
        val raced = AtomicBoolean()
        whenStopReadsTheConnections(server) {
            browser.close()
            waitUntil { server.openConnections == 0 }
            raced.set(true)
        }

        server.stop()

        assertTrue("stop() never walked the swapped set", raced.get())
        assertEquals(LanServerState.Stopped(), server.state.value)
        assertThrows(ConnectException::class.java) { Socket(loopback, port).close() }
    }

    @Test
    fun stopStillRunsTheLaterStepsWhenDroppingAConnectionThrows() {
        val port = freePort()
        val goodbyes = AtomicInteger()
        val server = server(
            listOf(port),
            announcer = { _, _ -> LanAnnouncement(LanNameStatus.Announced) { goodbyes.incrementAndGet() } },
        )
        server.start()
        val browser = openRequest(port, "GET / HTTP/1.1\r\n")
        waitUntil { server.openConnections == 1 }
        val failedDrops = AtomicInteger()
        swapConnections(server) { open, stopping ->
            object : MutableSet<Any?> by open {
                override fun remove(element: Any?): Boolean {
                    if (Thread.currentThread() === stopping) {
                        failedDrops.incrementAndGet()
                        throw IllegalStateException("The drop failed")
                    }
                    return open.remove(element)
                }
            }
        }

        server.stop()

        assertEquals("stop() never dropped through the swapped set", 1, failedDrops.get())
        assertEquals(LanServerState.Stopped(), server.state.value)
        // The connection's socket is closed even though removing it from the set failed.
        assertClosedByServer(browser)
        // Closing the announcement comes after the connections: it still said goodbye.
        assertEquals(1, goodbyes.get())
        assertThrows(ConnectException::class.java) { Socket(loopback, port).close() }
    }

    @Test
    fun stopEndsTheSessionEvenWhenClosingItFailsWithAnError() {
        val port = freePort()
        val goodbyes = AtomicInteger()
        val server = server(
            listOf(port),
            announcer = { _, _ -> LanAnnouncement(LanNameStatus.Announced) { goodbyes.incrementAndGet() } },
        )
        server.start()
        // One open connection, so stop() has to read the set (an empty one is never iterated).
        val browser = openRequest(port, "GET / HTTP/1.1\r\n")
        waitUntil { server.openConnections == 1 }
        swapConnections(server) { open, stopping ->
            object : MutableSet<Any?> by open {
                override fun iterator(): MutableIterator<Any?> {
                    if (Thread.currentThread() === stopping) throw CloseFailed()
                    return open.iterator()
                }
            }
        }

        assertThrows(CloseFailed::class.java) { server.stop() }

        assertEquals(LanServerState.Stopped(), server.state.value)
        assertNull(server.boundAddress)
        // The steps after the walk still ran: the name said goodbye and the port is closed.
        assertEquals(1, goodbyes.get())
        assertThrows(ConnectException::class.java) { Socket(loopback, port).close() }
        browser.close()
    }

    private class CloseFailed : Error()

    @Test
    fun stoppingAStoppedServerIsHarmless() {
        val server = server(listOf(freePort()))
        server.stop()
        assertEquals(LanServerState.Stopped(), server.state.value)
    }

    /**
     * Replaces the running session's private set of open connections with [wrap] of it, so a test decides what happens
     * while stop() uses it. The server has no seam for this, so it swaps the set by reflection; a renamed field fails
     * here loudly. A wrapper should act only on `stopping`, the thread that calls this: the server's own threads use the
     * set too (each accept, each closing connection, the watchdog).
     */
    private fun swapConnections(server: LanFileServer, wrap: (open: MutableSet<Any?>, stopping: Thread) -> MutableSet<Any?>) {
        val session = LanFileServer::class.java.getDeclaredField("session").apply { isAccessible = true }.get(server)!!
        val field = session.javaClass.getDeclaredField("connections").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val open = field.get(session) as MutableSet<Any?>
        field.set(session, wrap(open, Thread.currentThread()))
    }

    /**
     * Runs [meanwhile] the first time stop() walks the open connections, before the walk reads any of them, so a test
     * decides what happens between stop() counting the connections and reading them.
     */
    private fun whenStopReadsTheConnections(server: LanFileServer, meanwhile: () -> Unit) =
        swapConnections(server) { open, stopping ->
            object : MutableSet<Any?> by open {
                private var pending = true

                override fun iterator(): MutableIterator<Any?> {
                    if (pending && Thread.currentThread() === stopping) {
                        pending = false
                        meanwhile()
                    }
                    return open.iterator()
                }
            }
        }

    private fun waitUntil(condition: () -> Boolean) {
        val deadline = System.nanoTime() + 5_000_000_000
        while (!condition()) {
            if (System.nanoTime() > deadline) fail("Timed out")
            Thread.sleep(10)
        }
    }
}
