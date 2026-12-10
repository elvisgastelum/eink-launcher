package com.elvisgastelum.einklauncher.ui.settings.sections

import com.elvisgastelum.einklauncher.data.settings.AppRowLayout
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** App row layout: left aligned with monogram circles (default) or centered without circles. */
val layoutSection = SettingsSection(
    id = "layout",
    rows = {
        listOf(
            SettingRow.Item("Layout: ${settings.appRowLayout.display()}") {
                scope.launch { repository.setAppRowLayout(repository.settings.first().appRowLayout.next()) }
            },
        )
    },
)

private fun AppRowLayout.display() = when (this) {
    AppRowLayout.LEFT_WITH_CIRCLES -> "Left with circles"
    AppRowLayout.CENTERED -> "Centered"
}

/** The next value in declaration order, wrapping from the last back to the first. */
private inline fun <reified E : Enum<E>> E.next(): E = enumValues<E>().let { it[(ordinal + 1) % it.size] }
