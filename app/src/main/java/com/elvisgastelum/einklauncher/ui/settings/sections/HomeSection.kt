package com.elvisgastelum.einklauncher.ui.settings.sections

import com.elvisgastelum.einklauncher.data.settings.TasksOnHome
import com.elvisgastelum.einklauncher.domain.action.ActionBinding
import com.elvisgastelum.einklauncher.ui.settings.actions.ActionBindingPicker
import com.elvisgastelum.einklauncher.ui.settings.actions.displayName
import kotlinx.coroutines.launch

private const val FOOTER_NOTE_PAGE = "footer_note"

/**
 * Home screen settings: the home button's action (choosing Nothing hides the button) and the footer note,
 * each with its own sub-page, and Tasks on home, the open task count at the end of the status line (a pop-up).
 */
val homeSection = SettingsSection(
    id = "home",
    header = "Home",
    rows = {
        listOf(
            SettingRow.Item(
                ActionBinding.HOME_BUTTON.displayName(),
                settings.action(ActionBinding.HOME_BUTTON).displayName(apps),
            ) { openSubPage(ActionBinding.HOME_BUTTON.storageId) },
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
        ActionBinding.HOME_BUTTON.storageId to {
            ActionBindingPicker(ActionBinding.HOME_BUTTON, repository, settings, apps, onBack, modifier)
        },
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
