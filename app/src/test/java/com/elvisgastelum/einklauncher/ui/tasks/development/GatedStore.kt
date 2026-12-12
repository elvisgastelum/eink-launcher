package com.elvisgastelum.einklauncher.ui.tasks.development

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onEach

/**
 * The tasks store, whose writes wait while [gate] is set and not completed, so a test can act before one lands. While
 * [shown] is set and not completed, the screen is not told about new data yet, so a test can act after a write
 * returns and before the list shows it.
 */
internal class GatedStore(private val inner: DataStore<Preferences>) : DataStore<Preferences> {
    @Volatile
    var gate: CompletableDeferred<Unit>? = null

    @Volatile
    var shown: CompletableDeferred<Unit>? = null

    private val started = AtomicInteger()
    private val ended = AtomicInteger()

    /** True when every write started so far has returned. */
    val settled: Boolean get() = started.get() == ended.get()

    /** How many writes have started. */
    val writes: Int get() = started.get()

    override val data: Flow<Preferences> = inner.data.onEach { shown?.await() }

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
        started.incrementAndGet()
        try {
            gate?.await()
            return inner.updateData(transform)
        } finally {
            ended.incrementAndGet()
        }
    }
}
