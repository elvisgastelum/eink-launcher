package com.elvisgastelum.einklauncher.data.tasks

import android.content.Context
import androidx.datastore.core.DataMigration
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File
import java.time.Clock

/**
 * Owns the single DataStore for the tasks file. DataStore forbids two active instances on
 * one file, so production code must get it only through [get].
 */
object TasksDataStore {
    /** On-disk name; renaming it would orphan every saved task. */
    const val FILE_NAME = "tasks"

    @Volatile
    private var instance: DataStore<Preferences>? = null

    fun get(context: Context): DataStore<Preferences> =
        instance ?: synchronized(this) {
            instance ?: create(
                scope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
                file = context.applicationContext.preferencesDataStoreFile(FILE_NAME),
            ).also { instance = it }
        }

    /**
     * A corrupted file is replaced with empty preferences, so the task list starts empty. [migrations] run before the
     * first read or write; the default is the one-time [InboxMove]. Tests that write the file as an older build did
     * pass none.
     */
    fun create(
        scope: CoroutineScope,
        file: File,
        migrations: List<DataMigration<Preferences>> = listOf(InboxMove(Clock.systemUTC())),
    ): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
            migrations = migrations,
            scope = scope,
            produceFile = { file },
        )
}
