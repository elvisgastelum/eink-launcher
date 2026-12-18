package com.elvisgastelum.einklauncher.lan

import java.io.IOException
import java.net.InetAddress
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * How the live connections of open pages are bounded. At most [perClient] from one computer (a browser opens 6
 * connections to one site, so half of them stay free for pages, uploads and downloads) and [total] in all. One lasts
 * [lifeMillis], then answers "nothing changed" and the page asks again, so a computer that vanished without a word is
 * noticed within that time. A change is answered [settleMillis] after its first signal, so a burst gives one answer, and
 * never sooner than [firstLookMillis] after the page connected, so a page refreshes about once a second at most. A
 * shown folder is glanced at every [glanceMillis]. With no page connected the thread ends after [lingerMillis]. Tests
 * shorten them.
 */
data class LiveLimits(
    val perClient: Int = 3,
    val total: Int = 8,
    val lifeMillis: Long = 20_000,
    val settleMillis: Long = 200,
    val firstLookMillis: Long = 1_000,
    val glanceMillis: Long = 2_000,
    val lingerMillis: Long = 5_000,
) {
    init {
        require(perClient in 1..total) { "Limits must leave room for a page: $this" }
        require(lifeMillis > 0 && settleMillis >= 0 && firstLookMillis >= 0 && glanceMillis > 0 && lingerMillis >= 0) {
            "Times must not be negative: $this"
        }
    }
}

/**
 * What one connected page waits for: that [revision] is no longer [known], the revision the page was drawn with.
 * [glance] is a cheap sign that a look is due, for what nothing signals (a folder changed by any app); null when every
 * change signals. [isAllowed] is the request's own check, its PIN session and Host: once it fails the connection ends.
 * All are called on [LanLive]'s thread.
 */
internal class LiveWatch(
    val known: String,
    val isAllowed: () -> Boolean,
    val glance: (() -> Long)? = null,
    val revision: () -> String,
)

/** The connection of one page, as [LanLive] uses it. */
internal interface LiveLine {
    /** Sends the only answer, the current revision. Throws [IOException] when the page is gone. */
    fun answer(revision: String)

    /** True when the page has closed its side; answers at once. Any thread. */
    fun isGone(): Boolean

    /** Closes the connection; called exactly once, answered or not. */
    fun end()
}

/**
 * The live connections of open pages: each is a request that stays open until something the page shows changes, and is
 * then answered with the new revision and nothing else, so the page fetches itself again through every usual check.
 *
 * One thread serves them all and exists only while a page is connected; a connection costs no worker thread and no
 * buffer. [subscribe] starts listening for changes when that thread starts and stops with it. [signal] only says "look
 * again": what decides is comparing revisions, so a signal too many answers nobody, and a change made before the page
 * connected is found by the first look. [nanoTime] is a monotonic clock. Any thread may call any function.
 */
internal class LanLive(
    private val limits: LiveLimits = LiveLimits(),
    private val nanoTime: () -> Long = System::nanoTime,
    private val startThread: (Runnable) -> Unit = { Thread(it, "lan-live").apply { isDaemon = true }.start() },
    private val subscribe: (signal: () -> Unit) -> AutoCloseable = { AutoCloseable {} },
) : AutoCloseable {
    /** One page's place: taken by [admit], waiting from [start] on. Everything mutable is guarded by [lock]. */
    inner class Place internal constructor(internal val client: InetAddress?, internal val watch: LiveWatch) : AutoCloseable {
        internal var line: LiveLine? = null
        internal var openedAt = 0L

        /** When the next look is due, or null. */
        internal var lookAt: Long? = null

        /** When the next glance is due, or null for a page that needs none. */
        internal var glanceAt: Long? = null

        /** The last glance; only the live thread uses it. */
        internal var glanced: Long? = null
        private val closed = AtomicBoolean(false)

        val endsAt: Long get() = openedAt + nanos(limits.lifeMillis)

        /** Gives the place back and ends its connection, if it started; again does nothing. Any thread. */
        override fun close() {
            if (!closed.compareAndSet(false, true)) return
            val open = synchronized(lock) {
                places -= this
                if (places.isEmpty()) emptySince = nanoTime()
                line
            }
            open?.end()
        }

        /** The next time this page needs the thread. */
        internal fun dueAt(): Long = listOfNotNull(lookAt, glanceAt, endsAt).minWith { a, b -> (a - b).compareTo(0) }
    }

    private val lock = Object()

    // All guarded by lock.
    private val places = mutableListOf<Place>()
    private var isClosed = false
    private var isRunning = false
    private var isRecheckDue = false
    private var emptySince = 0L

    /** What [subscribe] gave, while the thread runs; only that thread uses it. */
    private var subscription: AutoCloseable? = null

    /** How many looks at a page's revision have ended; for tests. */
    @Volatile
    var looks = 0
        private set

    /** How many places are taken. */
    val size: Int get() = synchronized(lock) { places.size }

    /**
     * Takes a place for a page of [client], or null when that computer or all of them together have their share, or
     * sharing has stopped. Places whose page is already gone, such as the page this one replaces, are freed first.
     */
    fun admit(client: InetAddress?, watch: LiveWatch): Place? {
        synchronized(lock) { if (isFull(client)) places.filter { it.line?.isGone() == true } else emptyList() }.forEach(Place::close)
        return synchronized(lock) {
            if (isClosed || isFull(client)) null else Place(client, watch).also { places += it }
        }
    }

    private fun isFull(client: InetAddress?) = places.size >= limits.total || places.count { it.client == client } >= limits.perClient

    /** From now on [place] waits on [line], which [LanLive] ends. False, with [line] untouched, once sharing stopped. */
    fun start(place: Place, line: LiveLine): Boolean {
        val launch = synchronized(lock) {
            if (isClosed || place !in places) return false
            place.line = line
            place.openedAt = nanoTime()
            place.lookAt = place.openedAt + nanos(limits.firstLookMillis)
            lock.notifyAll()
            !isRunning.also { isRunning = true }
        }
        if (launch) {
            try {
                startThread(Runnable(::run))
            } catch (e: Throwable) {
                // No thread serves them: end every page handed over, so no hold stays open, and let the next page try again.
                val open = synchronized(lock) {
                    isRunning = false
                    places.filter { it.line != null }
                }
                open.forEach(Place::close)
                throw e
            }
        }
        return true
    }

    /** Something may have changed: every page is looked at again soon. */
    fun signal() = synchronized(lock) {
        val soon = nanoTime() + nanos(limits.settleMillis)
        for (place in places) {
            if (place.line == null) continue
            val earliest = later(soon, place.openedAt + nanos(limits.firstLookMillis))
            place.lookAt = place.lookAt?.let { earlier(it, earliest) } ?: earliest
        }
        lock.notifyAll()
    }

    /** A session ended or the phone's name was lost: connections no longer allowed end now. */
    fun recheck() = synchronized(lock) {
        isRecheckDue = true
        lock.notifyAll()
    }

    /** Ends every connection, unanswered, and takes no more. */
    override fun close() {
        val open = synchronized(lock) {
            isClosed = true
            lock.notifyAll()
            places.toList()
        }
        open.forEach(Place::close)
    }

    private fun run() {
        try {
            waitAndStep()
        } catch (e: Exception) {
            // A bug must end these connections, never leave them holding sharing open or take the launcher down.
            val open = synchronized(lock) {
                isRunning = false
                subscription?.close()
                subscription = null
                places.filter { it.line != null }
            }
            open.forEach(Place::close)
        }
    }

    private fun waitAndStep() {
        while (true) {
            val wait = step() ?: return
            synchronized(lock) {
                // Asked again under the lock, so a signal that came since the step is never slept through.
                if (!isClosed && !isRecheckDue && wait > 0) untilNext().takeIf { it > 0 }?.let { TimeUnit.NANOSECONDS.timedWait(lock, it) }
            }
        }
    }

    /**
     * Does what is due now and returns the nanoseconds until the next thing, or null when the thread must end: sharing
     * stopped, or no page has been connected for a while. Only the live thread calls it; tests call it in its place.
     */
    internal fun step(): Long? {
        if (subscription == null) subscription = subscribe(::signal)
        val (recheck, due) = synchronized(lock) {
            val started = places.filter { it.line != null }
            val recheck = isRecheckDue
            isRecheckDue = false
            val now = nanoTime()
            recheck to if (recheck) started else started.filter { it.dueAt() - now <= 0 }
        }
        for (place in due) if (recheck && !isAllowed(place)) place.close() else serve(place)
        return synchronized(lock) {
            val isIdle = places.isEmpty() && nanoTime() - emptySince >= nanos(limits.lingerMillis)
            if (isClosed || isIdle) {
                isRunning = false
                // Under the lock, so a page that connects now starts a thread that subscribes again.
                subscription?.close()
                subscription = null
                null
            } else {
                untilNext()
            }
        }
    }

    private fun untilNext(): Long {
        val now = nanoTime()
        val next = places.filter { it.line != null }.minOfOrNull { it.dueAt() - now }
            // A place taken but not started yet: start() wakes the thread.
            ?: if (places.isEmpty()) emptySince + nanos(limits.lingerMillis) - now else nanos(limits.lingerMillis)
        return next.coerceAtLeast(0)
    }

    /** Glances, looks, and answers when the page is out of date or its time is up. */
    private fun serve(place: Place) {
        val watch = place.watch
        val now = nanoTime()
        val isOver = place.endsAt - now <= 0
        val (lookDue, glanceDue) = synchronized(lock) {
            val look = place.lookAt?.let { it - now <= 0 } == true
            // Taken down before looking, so a signal during the look asks for another one.
            if (look) place.lookAt = null
            val glance = place.glanceAt?.let { it - now <= 0 } == true
            if (watch.glance != null && (look || glance)) place.glanceAt = now + nanos(limits.glanceMillis)
            look to glance
        }
        // Before the look too: what changes in between differs at the next glance.
        val hasChanged = (lookDue || glanceDue) && glance(place)
        if (!lookDue && !hasChanged && !isOver) return
        if (!isAllowed(place)) return place.close()
        val revision = try {
            watch.revision()
        } catch (e: RuntimeException) {
            // Cannot be read now: the page keeps what it shows, and asks again when this connection ends.
            watch.known
        }
        looks++
        if (revision == watch.known && !isOver) return
        try {
            place.line?.answer(revision)
        } catch (e: IOException) {
            // The page is gone.
        } finally {
            place.close()
        }
    }

    /** True when the glance differs from the last one. */
    private fun glance(place: Place): Boolean {
        val glance = place.watch.glance ?: return false
        val seen = try {
            glance()
        } catch (e: RuntimeException) {
            return false
        }
        return (place.glanced != seen).also { place.glanced = seen }
    }

    private fun isAllowed(place: Place): Boolean = try {
        place.watch.isAllowed()
    } catch (e: RuntimeException) {
        false
    }

    private fun nanos(millis: Long) = TimeUnit.MILLISECONDS.toNanos(millis)

    private fun earlier(a: Long, b: Long) = if (a - b <= 0) a else b

    private fun later(a: Long, b: Long) = if (a - b >= 0) a else b
}
