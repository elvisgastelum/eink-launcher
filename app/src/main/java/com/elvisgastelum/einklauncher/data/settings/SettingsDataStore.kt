package com.elvisgastelum.einklauncher.data.settings

import android.content.Context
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

/**
 * Owns the single DataStore for the settings file. DataStore forbids two active instances on
 * one file, so production code must get it only through [get].
 */
object SettingsDataStore {
    /** On-disk name; renaming it would orphan every saved setting. */
    const val FILE_NAME = "launcher_settings"

    @Volatile
    private var instance: DataStore<Preferences>? = null

    fun get(context: Context): DataStore<Preferences> =
        instance ?: synchronized(this) {
            instance ?: create(
                scope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
                file = context.applicationContext.preferencesDataStoreFile(FILE_NAME),
            ).also { instance = it }
        }

    /** A corrupted file is replaced with empty preferences, so every setting falls back to its default. */
    fun create(scope: CoroutineScope, file: File): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
            scope = scope,
            produceFile = { file },
        )
}
