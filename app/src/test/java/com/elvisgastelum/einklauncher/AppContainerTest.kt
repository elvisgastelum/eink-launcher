package com.elvisgastelum.einklauncher

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AppContainerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun settingsRepositoryIsASingleInstance() {
        val container = AppContainer(context)
        assertSame(container.settingsRepository, container.settingsRepository)
    }

    @Test
    fun appCatalogIsASingleInstance() {
        val container = AppContainer(context)
        assertSame(container.appCatalog, container.appCatalog)
    }

    @Test
    fun applicationOwnsTheContainer() {
        val container = (context as EinkLauncherApplication).container
        assertSame(container.settingsRepository, container.settingsRepository)
        assertSame(container.appCatalog, container.appCatalog)
    }

    @Test
    fun appCatalogLoadsAppsFromTheSystem() {
        val catalog = AppContainer(context).appCatalog
        try {
            // Times out unless the catalog is wired to a live source that finishes its first load.
            runBlocking { withTimeout(5_000) { catalog.apps.first { it != null } } }
        } finally {
            catalog.close()
        }
    }
}
