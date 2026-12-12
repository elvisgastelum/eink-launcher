package com.elvisgastelum.einklauncher.ui.settings.sections

import com.elvisgastelum.einklauncher.data.settings.TasksOnHome
import kotlinx.coroutines.launch

private const val FOOTER_NOTE_PAGE = "footer_note"

/**
 * Home screen settings: a grey line saying the home button opens the app list (it is fixed, so it cannot be tapped),
 * the footer note with its own sub-page, and Tasks on home, the open task count at the end of the status line (a pop-up).
 */
val homeSection = SettingsSection(
    id = "home",
    header = "Home",
    rows = {
        listOf(
            SettingRow.Note("Home button \u00b7 App list"),
            SettingRow.Item(
                "Footer note",
                if (settings.footerNote.isBlank()) "Off" else settings.footerNote,
            ) { openSubPage(FOOTER_NOTE_PAGE) },
            choiceRow("Tasks on home", settings.tasksOnHome, { it.display() }) {
                scope.launch { repository.setTasksOnHome(it) }
            },
        )
    },
    subPages = mapOf(
        FOOTER_NOTE_PAGE to { FooterNoteEditor(repository, settings, onBack, modifier) },
    ),
)

private fun TasksOnHome.display() = when (this) {
    TasksOnHome.OFF -> "Off"
    TasksOnHome.ALL -> "All"
    TasksOnHome.TODAY -> "Today"
    TasksOnHome.THIS_WEEK -> "This week"
    TasksOnHome.THIS_SPRINT -> "This sprint (2 weeks)"
    TasksOnHome.THIS_MONTH -> "This month"
}
