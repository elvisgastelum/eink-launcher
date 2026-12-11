package com.elvisgastelum.einklauncher.ui.settings.sections

import com.elvisgastelum.einklauncher.domain.action.ActionBinding
import com.elvisgastelum.einklauncher.ui.settings.actions.ActionBindingPicker
import com.elvisgastelum.einklauncher.ui.settings.actions.displayName

private const val FOOTER_NOTE_PAGE = "footer_note"

/**
 * Home screen settings: the home button's action (choosing Nothing hides the button) and the footer note,
 * each with its own sub-page.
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
        )
    },
    subPages = mapOf(
        ActionBinding.HOME_BUTTON.storageId to {
            ActionBindingPicker(ActionBinding.HOME_BUTTON, repository, settings, apps, onBack, modifier)
        },
        FOOTER_NOTE_PAGE to { FooterNoteEditor(repository, settings, onBack, modifier) },
    ),
)
