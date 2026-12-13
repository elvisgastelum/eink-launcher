package com.elvisgastelum.einklauncher.lan

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.elvisgastelum.einklauncher.data.tasks.TasksDataStore
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.lan.http.HttpResponse
import com.elvisgastelum.einklauncher.lan.http.UrlCoding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

/**
 * A LAN site over a real tasks file in [folder], as the phone has it: the one [TasksRepository] the router changes,
 * the router itself, and helpers that sign in and send the browser's requests. "Now" is Thursday 2026-12-10, 12:00
 * UTC, with UK weeks (Monday to Sunday), so Today is Dec 10 and This week ends Sunday Dec 13.
 *
 * Call [close] after each test (an `@After`), which stops the store's scope.
 */
internal class TasksSite(folder: File, val store: DataStore<Preferences>? = null) {
    private val job = Job()

    /** The clock the repository stamps done times with; tests may move it. */
    val clock = MutableClock(Instant.parse(NOW))

    val dataStore: DataStore<Preferences> =
        store ?: TasksDataStore.create(CoroutineScope(Dispatchers.IO + job), File(folder, "tasks.preferences_pb"))

    val repository = TasksRepository(dataStore, clock, { ZoneOffset.UTC }, { Locale.UK })

    private var now = 0L
    val auth = LanAuth(SequenceRandom(PIN_VALUE, 105726), nanoTime = { now }, sleep = { now += it })

    val router = LanRouter(
        SharedStorage(File(folder, "storage").apply { mkdirs() }),
        auth,
        LanPages("E-Ink Launcher", Clock.fixed(Instant.parse(NOW), ZoneOffset.UTC)),
        tasks = repository,
    ) { it == HOST }

    fun close() = runBlocking { job.cancelAndJoin() }

    // Requests, as a browser on this site sends them.

    fun send(
        method: String,
        target: String,
        cookie: String? = null,
        body: String = "",
        headers: List<Pair<String, String>> = emptyList(),
        host: String = HOST,
    ): HttpResponse = router.handle(rawRequest(method, target, host, listOfNotNull(cookie?.let { "Cookie" to it }) + headers, body), {}, onActive = {})

    fun get(target: String, cookie: String? = null, host: String = HOST): HttpResponse = send("GET", target, cookie, host = host)

    /** A same-origin form POST, as the site's own pages send it. [fields] are url-encoded here. */
    fun post(target: String, cookie: String?, vararg fields: Pair<String, String>, origin: String? = "http://$HOST"): HttpResponse =
        send(
            "POST",
            target,
            cookie,
            form(*fields),
            listOfNotNull("Content-Type" to "application/x-www-form-urlencoded", origin?.let { "Origin" to it }),
        )

    /** Signs in with the PIN and returns the session cookie as `lan_session=…`. */
    fun signIn(): String {
        now += LanAuth.MIN_CHECK_INTERVAL_NANOS
        val response = post("/signin", null, "pin" to PIN, "next" to "/")
        return response.headerValues("Set-Cookie").first { it.startsWith("${LanRouter.SESSION_COOKIE}=") }.substringBefore(';')
    }

    // The store, read and seeded through the same repository the router uses.

    fun projects(): List<Project> = runBlocking { repository.projects.first() }

    fun tasks(): List<Task> = runBlocking { repository.tasks.first() }

    fun task(id: Long): Task? = tasks().firstOrNull { it.id == id }

    fun project(id: Long): Project = projects().single { it.id == id }

    fun <T> seed(block: suspend TasksRepository.() -> T): T = runBlocking { repository.block() }

    companion object {
        const val HOST = "192.168.1.5:8080"
        const val NOW = "2026-12-10T12:00:00Z"
        const val PIN = "482913"
        private const val PIN_VALUE = 482913

        fun form(vararg fields: Pair<String, String>): String =
            fields.joinToString("&") { (key, value) -> UrlCoding.encode(key, keepSlash = false) + "=" + UrlCoding.encode(value, keepSlash = false) }
    }
}

/** A clock tests can move; its zone is UTC. */
internal class MutableClock(var now: Instant) : Clock() {
    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId): Clock = fixed(now, zone)

    override fun instant(): Instant = now
}

/** The real tasks file; [phoneEdit] runs just before the computer's next edit, as if the phone saved first. */
internal class PhoneFirstStore(private val real: DataStore<Preferences>) : DataStore<Preferences> {
    var phoneEdit: (suspend () -> Unit)? = null

    /** How many edits reached the file through this store, the phone's own [phoneEdit] included. */
    var edits = 0

    override val data: Flow<Preferences> = real.data

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
        edits++
        phoneEdit?.let { edit ->
            phoneEdit = null
            edit()
        }
        return real.updateData(transform)
    }
}
