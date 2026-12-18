package com.elvisgastelum.einklauncher.lan

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.tasks.TasksDataStore
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * Live connections of real pages over real sockets: what the phone or another computer changes reaches an open page, and
 * the connection ends with the session, with sharing, and with the page. Nothing here waits a fixed time: a read blocks
 * until the server answers, and fails after [READ_MILLIS].
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LanLiveServerTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val loopback = InetAddress.getByName("127.0.0.1") as Inet4Address
    private val job = Job()
    private val sockets = mutableListOf<Socket>()
    private val now = AtomicLong()
    private val storage by lazy { temp.newFolder("storage") }
    private val phone by lazy {
        TasksRepository(TasksDataStore.create(CoroutineScope(Dispatchers.IO + job), File(temp.root, "tasks.preferences_pb")))
    }
    private var server: LanFileServer? = null
    private var port = 0

    @After
    fun tearDown() {
        sockets.forEach { it.close() }
        server?.stop()
        runBlocking { job.cancelAndJoin() }
    }

    /** Connections that live long enough to be ended only by what a test does, unless it says otherwise. */
    private fun start(limits: LiveLimits = LONG, announcer: LanNameAnnouncer = LanNameAnnouncer.None, tasks: TasksRepository? = phone): LanFileServer {
        port = ServerSocket(0, 1, loopback).use { it.localPort }
        return LanFileServer(
            storageRoot = storage,
            addressProvider = { loopback },
            ports = listOf(port),
            random = SequenceRandom(482913, 105726, 333333),
            nanoTime = now::get,
            sleep = { now.addAndGet(it) },
            announcer = announcer,
            tasks = tasks,
            liveLimits = limits,
        ).also {
            server = it
            it.start()
        }
    }

    private fun open(request: String): Socket = Socket(loopback, port).also { socket ->
        sockets += socket
        socket.soTimeout = READ_MILLIS
        socket.getOutputStream().write(request.toByteArray(Charsets.UTF_8))
    }

    private fun exchange(request: String): String = open(request).use { it.getInputStream().readBytes().toString(Charsets.UTF_8) }

    private fun get(target: String, cookie: String?, host: String = "127.0.0.1:$port") =
        "GET $target HTTP/1.1\r\nHost: $host\r\n" + cookie?.let { "Cookie: $it\r\n" }.orEmpty() + "\r\n"

    private fun post(target: String, cookie: String?, vararg fields: Pair<String, String>): String {
        val body = TasksSite.form(*fields)
        return "POST $target HTTP/1.1\r\nHost: 127.0.0.1:$port\r\nOrigin: http://127.0.0.1:$port\r\n" + cookie?.let { "Cookie: $it\r\n" }.orEmpty() +
            "Content-Type: application/x-www-form-urlencoded\r\nContent-Length: ${body.length}\r\n\r\n$body"
    }

    private fun signIn(): String =
        Regex("Set-Cookie: (${LanRouter.SESSION_COOKIE}=[^;]+);").find(exchange(post("/signin", null, "pin" to PIN, "next" to "/")))!!.groupValues[1]

    /** A page as a browser has it: where its script connects, and the revision it was drawn with. */
    private inner class OpenPage(target: String, val cookie: String) {
        val html = exchange(get(target, cookie))
        val address = Regex("data-live=\"([^\"]*)\"").find(html)!!.groupValues[1].replace("&amp;", "&")
        val revision = Regex("data-rev=\"([^\"]*)\"").find(html)!!.groupValues[1]

        fun connect(known: String = revision, host: String = "127.0.0.1:$port"): Connection = Connection(get("$address&rev=$known", cookie, host))

        /** [connect], once the first look has found the page up to date: from then on only a signal or a glance can end it. */
        fun wait(host: String = "127.0.0.1:$port"): Connection {
            val looks = server!!.liveLooks
            return connect(host = host).also { eventually("the first look") { server!!.liveLooks > looks } }
        }
    }

    /** One live connection, read up to its head. */
    private inner class Connection(request: String) {
        val socket = open(request)
        private val input = socket.getInputStream()
        val head: String = buildString {
            while (!endsWith("\r\n\r\n")) append(readByte().also { check(it >= 0) { "Closed after: $this" } }.toChar())
        }
        val status = head.substringAfter(' ').substringBefore(' ').toInt()

        private fun readByte() = input.read()

        /** The whole body, once the server ends it; null when it was cut off without an answer. */
        fun answer(): String? {
            val body = try {
                input.readBytes().toString(Charsets.US_ASCII)
            } catch (e: java.net.SocketTimeoutException) {
                throw AssertionError("The server kept the connection open")
            } catch (e: IOException) {
                return null
            }
            if (!body.endsWith("\r\n0\r\n\r\n")) return null
            // The empty line sent at once, then one chunk: its size and the revision.
            return body.removePrefix("1\r\n\n\r\n").removeSuffix("\r\n0\r\n\r\n").substringAfter("\r\n")
        }
    }

    /** Waits for something another thread is about to do; fails after [READ_MILLIS]. */
    private fun eventually(what: String, isSo: () -> Boolean) {
        val giveUpAt = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(READ_MILLIS.toLong())
        while (!isSo()) {
            if (System.nanoTime() - giveUpAt > 0) fail("Never happened: $what")
            Thread.yield()
        }
    }

    private fun minutes(count: Long) = TimeUnit.MINUTES.toNanos(count)

    // A change on either side reaches the other.

    @Test
    fun aTaskChangedOnThePhoneReachesTheOpenPage() {
        val work = runBlocking { phone.createProject(name = "Work", type = ProjectType.DEVELOPMENT)!! }
        start()
        val page = OpenPage("/tasks?project=$work", signIn())
        val connection = page.wait()
        assertEquals(200, connection.status)

        runBlocking { phone.add(text = "Secret plans", projectId = work) }

        val answer = connection.answer()
        assertNotEquals(page.revision, answer)
        assertFalse("only that something changed, never what: $answer", answer!!.contains("Secret"))
        val refreshed = OpenPage("/tasks?project=$work", page.cookie)
        assertTrue(refreshed.html.contains("Secret plans"))
        assertEquals("the refreshed page is up to date, so it waits", answer, refreshed.revision)
    }

    @Test
    fun aTaskChangedByOneComputerReachesAnotherAndThePhone() {
        val home = runBlocking { phone.createProject(name = "Home", type = ProjectType.SIMPLE_LIST)!! }
        start()
        val other = OpenPage("/tasks?project=$home", signIn())
        now.addAndGet(minutes(1))
        val changing = signIn()
        val connection = other.wait()

        runBlocking {
            // What a phone screen does: it collects the repository's tasks while it shows.
            val onPhone = async(Dispatchers.Default) {
                withTimeout(READ_MILLIS.toLong()) { phone.tasks.first { tasks -> tasks.any { it.text == "Water plants" } } }
            }
            val added = exchange(post("/tasks/add?project=$home", changing, "text" to "Water plants"))
            assertTrue(added, added.startsWith("HTTP/1.1 303"))
            onPhone.await()
        }

        assertNotEquals(other.revision, connection.answer())
    }

    @Test
    fun aHabitTrackerAProjectAndAnEpicChangedOnThePhoneReachTheOpenHub() {
        val work = runBlocking { phone.createProject(name = "Work", type = ProjectType.DEVELOPMENT)!! }
        start()
        val cookie = signIn()
        val changes = listOf<suspend () -> Any?>(
            { phone.createProject(name = "Garden", type = ProjectType.HABIT_TRACKER) },
            { phone.renameProject(work, "Office") },
            { phone.createEpic(work, "Hub launch") },
            { phone.deleteProject(work) },
        )
        for (change in changes) {
            val page = OpenPage("/", cookie)
            val connection = page.wait()
            runBlocking { change() }
            assertNotEquals(page.revision, connection.answer())
        }
    }

    @Test
    fun anEpicChangedOnThePhoneReachesTheOpenEpicsPage() {
        val work = runBlocking { phone.createProject(name = "Work", type = ProjectType.DEVELOPMENT)!! }
        val epic = runBlocking { phone.createEpic(work, "Hub launch")!! }
        start()
        val page = OpenPage("/tasks?project=$work&view=epics", signIn())
        assertTrue(page.html.contains("Hub launch"))
        val connection = page.wait()

        runBlocking { phone.editEpic(work, epic, "Hub release", goal = "Ship it") }

        assertNotEquals(page.revision, connection.answer())
        assertTrue(OpenPage("/tasks?project=$work&view=epics", page.cookie).html.contains("Hub release"))
    }

    @Test
    fun aFolderMadeByOneComputerReachesAnotherPageOfThatFolder() {
        // Without glances or tasks, only the server's own signal can end the connection.
        start(LONG.copy(glanceMillis = HOUR_MILLIS), tasks = null)
        val page = OpenPage("/files", signIn())
        val connection = page.wait()

        assertTrue(exchange(post("/new-folder?path=", page.cookie, "name" to "Books")).startsWith("HTTP/1.1 303"))

        assertNotEquals(page.revision, connection.answer())
        assertTrue(OpenPage("/files", page.cookie).html.contains("Books"))
    }

    @Test
    fun aFileAddedOnThePhoneByAnotherAppReachesTheOpenFolder() {
        val books = File(storage, "Books").apply { mkdirs() }
        // A date of its own, so the new file's date always differs.
        assertTrue(books.setLastModified(1_000_000_000_000))
        start(LONG.copy(glanceMillis = 5), tasks = null)
        val page = OpenPage("/files?path=Books", signIn())
        val connection = page.wait()

        File(books, "Dune.epub").writeText("sand")

        assertNotEquals(page.revision, connection.answer())
    }

    @Test
    fun aChangeBetweenTheLoadAndTheConnectionIsNotLost() {
        val home = runBlocking { phone.createProject(name = "Home", type = ProjectType.SIMPLE_LIST)!! }
        start()
        val page = OpenPage("/tasks?project=$home", signIn())
        runBlocking { phone.add(text = "In between", projectId = home) }

        assertNotEquals(page.revision, page.connect().answer())
    }

    // The session and sharing.

    @Test
    fun aSignedOutPageGetsNoConnectionAndDoesNotKeepSharingAlive() {
        val server = start()
        now.addAndGet(minutes(10))
        repeat(3) {
            assertEquals(403, Connection(get("/live?page=tasks&rev=x", "${LanRouter.SESSION_COOKIE}=${"A".repeat(43)}")).status)
            assertEquals(403, Connection(get("/live?page=hub&rev=x", null)).status)
            assertEquals(400, Connection(get("/live?page=hub&rev=x", null, host = "evil.example")).status)
        }

        assertEquals(TimeUnit.MINUTES.toMillis(10), server.activity.idleMillis())
    }

    @Test
    fun theLockoutCutsTheConnectionOff() {
        start()
        val connection = OpenPage("/tasks", signIn()).connect()
        repeat(LanAuth.MAX_WRONG_PINS_PER_SESSION) {
            now.addAndGet(LanAuth.MIN_CHECK_INTERVAL_NANOS)
            exchange(post("/signin", null, "pin" to "000000", "next" to "/"))
        }

        assertEquals(null, connection.answer())
        eventually("sharing stopped") { server!!.state.value is LanServerState.Stopped }
    }

    @Test
    fun stoppingSharingCutsTheConnectionOffAndClosesItsHold() {
        val server = start()
        val connection = OpenPage("/tasks", signIn()).connect()
        eventually("only the page is connected") { server.openConnections == 1 }
        server.stop()

        assertEquals(null, connection.answer())
        now.addAndGet(minutes(7))
        assertEquals(TimeUnit.MINUTES.toMillis(7), server.activity.idleMillis())
    }

    @Test
    fun aPageOpenedByTheNameIsCutOffWhenTheNameIsLostAndOneByTheAddressIsNot() {
        lateinit var announcement: LanAnnouncement
        start(LONG.copy(glanceMillis = HOUR_MILLIS), tasks = null, announcer = { _, _ -> LanAnnouncement(LanNameStatus.Announced).also { announcement = it } })
        val page = OpenPage("/files", signIn())
        val byName = page.wait(host = "eink-launcher.local:$port")
        val byAddress = page.wait()
        announcement.lost(LanNameStatus.Unavailable)

        assertEquals(null, byName.answer())
        exchange(post("/new-folder?path=", page.cookie, "name" to "Books"))
        assertNotEquals("still live", null, byAddress.answer())
    }

    // Room for everything else, and the idle stop.

    @Test
    fun livePagesLeaveABrowserAllItsOrdinaryConnections() {
        val server = start()
        val page = OpenPage("/tasks", signIn())
        val live = List(LONG.perClient) { page.connect() }
        assertEquals(List(LONG.perClient) { 200 }, live.map { it.status })
        assertEquals("one page too many works, but is not live", 503, page.connect().status)
        eventually("the refused one is closed") { server.openConnections == LONG.perClient }

        // As many half-sent requests as a computer may have, then finished: none was refused for the live pages.
        val halves = List(LanFileServer.MAX_CONNECTIONS_PER_CLIENT) { open("GET / HTTP/1.1\r\n") }
        for (socket in halves) {
            socket.getOutputStream().write("Host: 127.0.0.1:$port\r\nCookie: ${page.cookie}\r\n\r\n".toByteArray())
            assertTrue(socket.getInputStream().readBytes().toString(Charsets.UTF_8).startsWith("HTTP/1.1 200"))
        }
        assertEquals(LONG.perClient, server.openConnections)
    }

    @Test
    fun aClosedPageFreesItsPlaceForTheNext() {
        start()
        val page = OpenPage("/tasks", signIn())
        val live = List(LONG.perClient) { page.connect() }
        live.first().socket.close()

        eventually("the next page gets the place") { page.connect().status == 200 }
    }

    @Test
    fun anOpenPageIsActivityAndClosingItLetsTheIdleTimeRun() {
        val server = start(LiveLimits(lifeMillis = 300, firstLookMillis = 0))
        val page = OpenPage("/tasks", signIn())
        val connection = page.connect()
        now.addAndGet(minutes(60))
        assertEquals("an hour with only an open page", 0L, server.activity.idleMillis())

        // The computer goes away without another word: nothing closes the socket.
        eventually("the connection's life ended") { server.openConnections == 0 }
        eventually("its hold closed") {
            val before = server.activity.idleMillis()
            now.addAndGet(minutes(1))
            server.activity.idleMillis() == before + TimeUnit.MINUTES.toMillis(1)
        }
        assertEquals("the page that still listened learned that nothing changed", page.revision, connection.answer())
    }

    private companion object {
        const val PIN = "482913"
        const val READ_MILLIS = 20_000
        const val HOUR_MILLIS = 3_600_000L
        val LONG = LiveLimits(lifeMillis = HOUR_MILLIS, settleMillis = 10, firstLookMillis = 50, glanceMillis = 50)
    }
}
