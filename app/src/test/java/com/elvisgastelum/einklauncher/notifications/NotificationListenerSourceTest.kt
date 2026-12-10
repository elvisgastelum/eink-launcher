package com.elvisgastelum.einklauncher.notifications

import com.elvisgastelum.einklauncher.domain.model.AppKey
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationListenerSourceTest {
    private val reader = NotificationApp("com.example.reader", 0)
    private val mail = NotificationApp("com.example.mail", 0)
    private val workReader = NotificationApp("com.example.reader", 10)

    private fun note(
        key: String,
        app: NotificationApp,
        ongoing: Boolean = false,
        groupSummary: Boolean = false,
    ) = ActiveNotification(key, app, ongoing, groupSummary)

    private fun run(block: suspend TestScope.(NotificationListenerSource, MutableStateFlow<Set<AppKey>>, List<NotificationStatus>) -> Unit) =
        runTest(UnconfinedTestDispatcher()) {
            val hidden = MutableStateFlow<Set<AppKey>>(emptySet())
            val source = NotificationListenerSource(hidden, backgroundScope)
            val emissions = mutableListOf<NotificationStatus>()
            backgroundScope.launch { source.status.collect { emissions += it } }
            block(source, hidden, emissions)
        }

    @Test
    fun unavailableBeforeConnect() = run { source, _, _ ->
        assertEquals(NotificationStatus.Unavailable, source.status.value)
    }

    @Test
    fun connectMakesStatusAvailable() = run { source, _, _ ->
        source.onConnected(listOf(note("a", reader), note("b", mail)))
        assertEquals(NotificationStatus.Available(2, setOf(reader, mail)), source.status.value)
    }

    @Test
    fun postAndRemoveUpdateTotalAndApps() = run { source, _, _ ->
        source.onConnected(emptyList())
        source.onPosted(note("a", reader))
        source.onPosted(note("b", reader))
        assertEquals(NotificationStatus.Available(2, setOf(reader)), source.status.value)
        source.onPosted(note("c", mail))
        assertEquals(NotificationStatus.Available(3, setOf(reader, mail)), source.status.value)
        source.onRemoved("a")
        assertEquals(NotificationStatus.Available(2, setOf(reader, mail)), source.status.value)
        source.onRemoved("c")
        assertEquals(NotificationStatus.Available(1, setOf(reader)), source.status.value)
    }

    @Test
    fun ongoingIsNotCounted() = run { source, _, _ ->
        source.onConnected(listOf(note("a", reader, ongoing = true)))
        source.onPosted(note("b", mail, ongoing = true))
        assertEquals(NotificationStatus.Available(0, emptySet()), source.status.value)
    }

    @Test
    fun groupSummaryIsNotCounted() = run { source, _, _ ->
        source.onConnected(listOf(note("a", reader, groupSummary = true)))
        source.onPosted(note("b", mail, groupSummary = true))
        assertEquals(NotificationStatus.Available(0, emptySet()), source.status.value)
    }

    @Test
    fun repostTurningOngoingRemovesIt() = run { source, _, _ ->
        source.onConnected(listOf(note("a", reader)))
        source.onPosted(note("a", reader, ongoing = true))
        assertEquals(NotificationStatus.Available(0, emptySet()), source.status.value)
    }

    @Test
    fun hiddenAppIsNotCountedAndUnhidingCountsItAgain() = run { source, hidden, _ ->
        source.onConnected(listOf(note("a", reader), note("b", mail)))
        hidden.value = setOf(AppKey("com.example.reader/.Main", 0))
        assertEquals(NotificationStatus.Available(1, setOf(mail)), source.status.value)
        hidden.value = emptySet()
        assertEquals(NotificationStatus.Available(2, setOf(reader, mail)), source.status.value)
    }

    @Test
    fun hidingOneComponentHidesThePackageOnlyForItsProfile() = run { source, hidden, _ ->
        source.onConnected(listOf(note("a", reader), note("b", workReader)))
        hidden.value = setOf(AppKey("com.example.reader/.Settings", 0))
        assertEquals(NotificationStatus.Available(1, setOf(workReader)), source.status.value)
    }

    @Test
    fun disconnectMakesStatusUnavailable() = run { source, _, _ ->
        source.onConnected(listOf(note("a", reader)))
        source.onDisconnected()
        assertEquals(NotificationStatus.Unavailable, source.status.value)
    }

    @Test
    fun postWhileUnboundIsIgnored() = run { source, _, _ ->
        source.onPosted(note("a", reader))
        assertEquals(NotificationStatus.Unavailable, source.status.value)
        source.onConnected(emptyList())
        assertEquals(NotificationStatus.Available(0, emptySet()), source.status.value)
    }

    @Test
    fun emitsOnlyWhenTotalOrAppsChange() = run { source, _, emissions ->
        source.onConnected(listOf(note("a", reader)))
        val afterConnect = emissions.size
        source.onPosted(note("a", reader))
        source.onRemoved("unknown")
        source.onPosted(note("o", mail, ongoing = true))
        assertEquals(afterConnect, emissions.size)
        source.onPosted(note("b", reader))
        assertEquals(afterConnect + 1, emissions.size)
    }

    @Test
    fun hiddenAppsFailureKeepsStatusUnavailableInsteadOfCrashing() = runTest(UnconfinedTestDispatcher()) {
        val failing = flow<Set<AppKey>> { throw IllegalStateException("settings unreadable") }
        val source = NotificationListenerSource(failing, backgroundScope)
        backgroundScope.launch { source.status.collect {} }
        source.onConnected(listOf(note("a", reader)))
        assertEquals(NotificationStatus.Unavailable, source.status.value)
    }

    @Test
    fun hiddenAppsFailureAfterAFirstSetKeepsThatSet() = runTest(UnconfinedTestDispatcher()) {
        val readerKey = AppKey("com.example.reader/.Main", 0)
        val failing = flow<Set<AppKey>> {
            emit(setOf(readerKey))
            throw IllegalStateException("settings unreadable")
        }
        val source = NotificationListenerSource(failing, backgroundScope)
        backgroundScope.launch { source.status.collect {} }
        source.onConnected(listOf(note("a", reader), note("b", mail)))
        assertEquals(NotificationStatus.Available(1, setOf(mail)), source.status.value)
    }
}
