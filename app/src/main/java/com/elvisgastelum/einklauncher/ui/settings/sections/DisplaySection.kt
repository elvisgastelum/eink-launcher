package com.elvisgastelum.einklauncher.ui.settings.sections

import com.elvisgastelum.einklauncher.data.settings.ClockFormat
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings.Companion.FLASH_EVERY_N_FLIPS_RANGE
import com.elvisgastelum.einklauncher.data.settings.LauncherTypeface
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.data.settings.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** How the launcher looks: text size, theme, typeface, clock, date and the refresh flash. */
val displaySection = SettingsSection(
    id = "display",
    rows = {
        val flashN = settings.flashEveryNFlips
        listOf(
            SettingRow.Item("Text size: ${settings.textSize.display()}") {
                scope.launch { repository.setTextSize(repository.settings.first().textSize.next()) }
            },
            SettingRow.Item("Theme: ${settings.theme.display()}") {
                scope.launch { repository.setTheme(repository.settings.first().theme.next()) }
            },
            SettingRow.Item("Typeface: ${settings.typeface.display()}") {
                scope.launch { repository.setTypeface(repository.settings.first().typeface.next()) }
            },
            SettingRow.Item("Clock: ${settings.clockFormat.display()}") {
                scope.launch { repository.setClockFormat(repository.settings.first().clockFormat.next()) }
            },
            SettingRow.Item("Date: ${onOff(settings.showDate)}") {
                scope.launch { repository.setShowDate(!repository.settings.first().showDate) }
            },
            SettingRow.Item("Refresh flash: ${onOff(settings.refreshFlash)}") {
                scope.launch { repository.setRefreshFlash(!repository.settings.first().refreshFlash) }
            },
            SettingRow.Stepper(
                label = "Flash every N: $flashN" + if (settings.flashEveryNFlipsOverride == null) " (default)" else "",
                onMinus = { scope.launch { repository.setFlashEveryNFlips((repository.settings.first().flashEveryNFlips - 1).coerceIn(FLASH_EVERY_N_FLIPS_RANGE)) } },
                onPlus = { scope.launch { repository.setFlashEveryNFlips((repository.settings.first().flashEveryNFlips + 1).coerceIn(FLASH_EVERY_N_FLIPS_RANGE)) } },
            ),
        )
    },
)

private fun onOff(value: Boolean) = if (value) "On" else "Off"

private fun TextSize.display() = name

private fun ThemeMode.display() = when (this) {
    ThemeMode.LIGHT -> "Light"
    ThemeMode.DARK -> "Dark"
}

private fun LauncherTypeface.display() = when (this) {
    LauncherTypeface.INTER -> "Inter"
    LauncherTypeface.PUBLIC_SANS -> "Public Sans"
    LauncherTypeface.ATKINSON_HYPERLEGIBLE -> "Atkinson Hyperlegible"
    LauncherTypeface.SYSTEM -> "System"
}

private fun ClockFormat.display() = when (this) {
    ClockFormat.AUTOMATIC -> "Automatic"
    ClockFormat.H12 -> "12 h"
    ClockFormat.H24 -> "24 h"
}

/** The next value in declaration order, wrapping from the last back to the first. */
private inline fun <reified E : Enum<E>> E.next(): E = enumValues<E>().let { it[(ordinal + 1) % it.size] }
