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
import com.elvisgastelum.einklauncher.ui.settings.sections.SettingsSection
import com.elvisgastelum.einklauncher.ui.settings.sections.SettingsSubPageScope
import com.elvisgastelum.einklauncher.ui.settings.sections.defaultSettingsSections
import com.elvisgastelum.einklauncher.ui.settings.sections.parseSettingsRoute
import com.elvisgastelum.einklauncher.ui.settings.sections.settingsRoute

/**
 * Routes the settings rows to their sub-pages. The route ("sectionId/page", null for the main list)
 * survives rotation; Back (system or the sub-page's own row) returns to the main list, and on the main
 * list leaves the back handling to the caller, which closes settings through [onClose]. A route that
 * matches no section or sub-page shows the main list. Rows and sub-pages come from [sections].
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
    var route by rememberSaveable { mutableStateOf<String?>(null) }
    // Hoisted here so the main list's page survives opening a sub-page and coming back.
    var page by rememberSaveable { mutableIntStateOf(0) }
    val subPage = route?.let(::parseSettingsRoute)?.let { (sectionId, key) ->
        sections.firstOrNull { it.id == sectionId }?.subPages?.get(key)
    }
    BackHandler(enabled = subPage != null) { route = null }
    if (subPage == null) {
        SettingsScreen(
            repository = repository,
            settings = settings,
            page = page,
            onPageChange = { page = it },
            onClose = onClose,
            sections = sections,
            onOpenSubPage = { sectionId, key -> route = settingsRoute(sectionId, key) },
            modifier = modifier,
            apps = apps,
        )
    } else {
        SettingsSubPageScope(
            repository = repository,
            settings = settings,
            apps = apps,
            onBack = { route = null },
            modifier = modifier,
        ).subPage()
    }
}
