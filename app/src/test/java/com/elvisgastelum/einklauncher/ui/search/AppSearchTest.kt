package com.elvisgastelum.einklauncher.ui.search

import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSearchTest {

    private fun entry(id: String, label: String) =
        AppEntry(AppKey("com.example.$id/.Main", 0), label = label, isSystemApp = false, isHidden = false)

    private val apps = listOf(entry("calendar", "Calendar"), entry("camera", "Camera"), entry("clock", "Clock"))

    @Test
    fun blankQueryKeepsTheAppsAndShowsSettings() {
        listOf("", "  ").forEach { query ->
            val result = searchApps(query, apps)
            assertEquals(apps, result.apps)
            assertEquals(EnterAction.None, result.enter)
            assertTrue(result.showsSettings)
        }
    }

    @Test
    fun queriesMatchingTheLabelShowSettings() {
        listOf("settings", "launcher", "e-ink").forEach { query ->
            val result = searchApps(query, apps)
            assertTrue(query, result.showsSettings)
            assertTrue(query, result.apps.isEmpty())
        }
    }

    @Test
    fun queriesNotMatchingTheLabelHideSettings() {
        listOf("ca", "zzq").forEach { query ->
            assertFalse(query, searchApps(query, apps).showsSettings)
        }
    }

    @Test
    fun theLabelIsTheLauncherSettingsName() {
        assertEquals("E-Ink Launcher Settings", LAUNCHER_SETTINGS_LABEL)
    }

    @Test
    fun enterOpensSettingsForItsFullLabel() {
        assertEquals(EnterAction.OpenSettings, searchApps("e-ink launcher settings", apps).enter)
    }

    @Test
    fun anAppNamedSettingsStaysDistinctFromTheLauncherRow() {
        val settingsApp = entry("settings", "Settings")
        val result = searchApps("settings", apps + settingsApp)
        assertTrue(result.showsSettings)
        assertEquals(listOf(settingsApp), result.apps)
        assertEquals(EnterAction.Launch(settingsApp), result.enter)
    }
}
