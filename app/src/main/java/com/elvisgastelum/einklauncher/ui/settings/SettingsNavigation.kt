package com.elvisgastelum.einklauncher.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.ui.gestures.GestureScreen
import com.elvisgastelum.einklauncher.ui.gestures.ProvideScreenGestures
import com.elvisgastelum.einklauncher.ui.gestures.ScreenGestures
import com.elvisgastelum.einklauncher.ui.settings.sections.SettingsSection
import com.elvisgastelum.einklauncher.ui.settings.sections.SettingsSubPageScope
import com.elvisgastelum.einklauncher.ui.settings.sections.defaultSettingsSections
import com.elvisgastelum.einklauncher.ui.settings.sections.parseSettingsRoute
import com.elvisgastelum.einklauncher.ui.settings.sections.settingsRoute

/**
 * Routes settings through three levels: the main list of sections, a section's sub-screen with its rows, and the
 * sub-page a row opens. The open section (its header, null for the main list), the open sub-page ("sectionId/page",
 * null for none) and each list's page survive rotation, and the launcher's nav host keeps them while a screen opened
 * from Settings is on top, so Back and Close return here as it was left. Back (system or the screen's own action) on a
 * sub-page returns to the list it was opened from, on the same page; on a section's sub-screen it returns to the main
 * list; on the main list it is left to the caller, which closes settings through [onClose]. A section or route that
 * matches nothing shows the level above it. Rows and sub-pages come from [sections].
 *
 * A long-press on empty space of any Settings page opens the main list of sections, on the page it was left on.
 */
@Composable
fun SettingsNavigation(
    repository: SettingsRepository,
    settings: LauncherSettings,
    apps: List<AppEntry>,
    onClose: () -> Unit,
    sections: List<SettingsSection> = defaultSettingsSections,
    modifier: Modifier = Modifier,
) {
    var openSection by rememberSaveable { mutableStateOf<String?>(null) }
    var route by rememberSaveable { mutableStateOf<String?>(null) }
    // Hoisted here so each list keeps its page while a screen opened from it is shown.
    var mainPage by rememberSaveable { mutableIntStateOf(0) }
    var sectionPage by rememberSaveable { mutableIntStateOf(0) }
    val section = openSection?.takeIf { header -> sections.any { it.header == header } }
    val subPage = route?.let(::parseSettingsRoute)?.let { (sectionId, key) ->
        sections.firstOrNull { it.id == sectionId }?.subPages?.get(key)
    }
    BackHandler(enabled = subPage != null || section != null) {
        if (subPage != null) route = null else openSection = null
    }
    val openSubPage = { sectionId: String, key: String -> route = settingsRoute(sectionId, key) }
    val gestures = ScreenGestures(
        GestureScreen.Other,
        onLongPress = {
            route = null
            openSection = null
        },
    )
    ProvideScreenGestures(gestures) {
        when {
            subPage != null -> SettingsSubPageScope(
                repository = repository,
                settings = settings,
                apps = apps,
                onBack = { route = null },
                modifier = modifier,
            ).subPage()
            section != null -> SettingsSectionScreen(
                header = section,
                repository = repository,
                settings = settings,
                page = sectionPage,
                onPageChange = { sectionPage = it },
                onBack = { openSection = null },
                sections = sections,
                onOpenSubPage = openSubPage,
                modifier = modifier,
                apps = apps,
            )
            else -> SettingsScreen(
                repository = repository,
                settings = settings,
                page = mainPage,
                onPageChange = { mainPage = it },
                onClose = onClose,
                sections = sections,
                onOpenSection = {
                    sectionPage = 0
                    openSection = it
                },
                onOpenSubPage = openSubPage,
                modifier = modifier,
                apps = apps,
            )
        }
    }
}
