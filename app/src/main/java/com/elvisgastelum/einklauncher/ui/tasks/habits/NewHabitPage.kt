package com.elvisgastelum.einklauncher.ui.tasks.habits

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import com.elvisgastelum.einklauncher.domain.habits.HabitGroup
import com.elvisgastelum.einklauncher.domain.habits.HabitKind
import com.elvisgastelum.einklauncher.domain.habits.HabitSchedule
import com.elvisgastelum.einklauncher.domain.tasks.TaskCalendar
import com.elvisgastelum.einklauncher.ui.components.HeavyLine
import com.elvisgastelum.einklauncher.ui.components.LocalPopUps
import com.elvisgastelum.einklauncher.ui.components.NoMotionTextField
import com.elvisgastelum.einklauncher.ui.components.TextAction
import com.elvisgastelum.einklauncher.ui.components.TextActionStyle
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.tasks.TasksTitleRow
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

/** Test tag of the New habit page's name field. */
internal const val NEW_HABIT_NAME_TAG = "newHabitName"

/** Test tag of the New habit page's daily target field. */
internal const val NEW_HABIT_TARGET_TAG = "newHabitTarget"

/** The "How often" choices, in the order the pop-up lists them. */
internal enum class HowOften(val label: String) {
    EVERY_DAY("Every day"),
    DAYS("Days"),
    TIMES_A_WEEK("Times a week"),
}

/** The most times a week the pop-up offers. */
internal const val MAX_TIMES_CHOICE = 6

/**
 * The New habit page: the [name] field, the [kind] (a count habit also has the [targetText] field), how often
 * ([schedule], with the weekday toggles for Days), the [group], and Create at the bottom centre, greyed unless
 * [canCreate]. Each setting is a row with its value below that opens a pop-up; the caller owns every value, so they
 * outlive this page, and does the writing. "Back" ([onBack]) makes nothing. [onHowOften] gets the picked choice; the
 * page itself asks for the times after "Times a week", with the current [times] underlined, and reports them through
 * [onTimes].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NewHabitPage(
    name: String,
    onNameChange: (String) -> Unit,
    kind: HabitKind,
    onKindChange: (HabitKind) -> Unit,
    targetText: String,
    onTargetChange: (String) -> Unit,
    schedule: HabitSchedule,
    times: Int,
    onHowOften: (HowOften) -> Unit,
    onTimes: (Int) -> Unit,
    onToggleDay: (DayOfWeek) -> Unit,
    group: HabitGroup?,
    onGroupChange: (HabitGroup?) -> Unit,
    canCreate: Boolean,
    onCreate: () -> Unit,
    onBack: () -> Unit,
    calendar: TaskCalendar,
    locale: Locale,
    modifier: Modifier = Modifier,
) {
    val space = EInkTheme.sizes.Margin
    val focusManager = LocalFocusManager.current
    val popUps = LocalPopUps.current
    val done = KeyboardActions(onDone = { focusManager.clearFocus(force = true) })
    Column(
        modifier
            .fillMaxSize()
            .testTag(NEW_HABIT_PAGE_TAG)
            .padding(top = space, bottom = space),
    ) {
        TasksTitleRow("New habit", actionLabel = "Back", onAction = onBack)
        SectionLabel("Name")
        NoMotionTextField(
            value = name,
            onValueChange = onNameChange,
            modifier = Modifier.padding(horizontal = space).fillMaxWidth().testTag(NEW_HABIT_NAME_TAG),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = done,
        )
        SettingRow("Kind", if (kind == HabitKind.COUNT) "Count" else "Yes or no") {
            popUps.showChoice("Kind", listOf("Yes or no", "Count"), kind.ordinal) { onKindChange(HabitKind.entries[it]) }
        }
        if (kind == HabitKind.COUNT) {
            SectionLabel("Target a day")
            NoMotionTextField(
                value = targetText,
                onValueChange = onTargetChange,
                modifier = Modifier.padding(horizontal = space).fillMaxWidth().testTag(NEW_HABIT_TARGET_TAG),
                placeholder = "How many",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = done,
            )
        }
        SettingRow("How often", howOftenLabel(schedule, calendar, locale)) {
            val current = when (schedule) {
                HabitSchedule.EveryDay -> HowOften.EVERY_DAY
                is HabitSchedule.Days -> HowOften.DAYS
                is HabitSchedule.TimesAWeek -> HowOften.TIMES_A_WEEK
            }
            popUps.showChoice("How often", HowOften.entries.map { it.label }, current.ordinal) { index ->
                val picked = HowOften.entries[index]
                onHowOften(picked)
                if (picked == HowOften.TIMES_A_WEEK) {
                    // The times the schedule now holds are underlined, so Cancel visibly keeps them.
                    popUps.showChoice(
                        "Times a week",
                        (1..MAX_TIMES_CHOICE).map { if (it == 1) "1 time" else "$it times" },
                        current = times - 1,
                    ) { onTimes(it + 1) }
                }
            }
        }
        if (schedule is HabitSchedule.Days) {
            FlowRow(Modifier.padding(horizontal = space)) {
                weekDaysOf(calendar).forEach { day -> DayToggle(day, day in schedule.days, locale) { onToggleDay(day) } }
            }
        }
        SettingRow("Group", groupLabel(group)) {
            val options = listOf(null, HabitGroup.MORNING, HabitGroup.EVENING)
            popUps.showChoice("Group", options.map(::groupLabel), options.indexOf(group)) { onGroupChange(options[it]) }
        }
        Spacer(Modifier.weight(1f))
        Box(Modifier.fillMaxWidth().padding(top = EInkTheme.spacing.S), contentAlignment = Alignment.Center) {
            TextAction("Create", onClick = onCreate, style = TextActionStyle.Main, enabled = canCreate)
        }
    }
}

/** Test tag of the New habit page's column. */
internal const val NEW_HABIT_PAGE_TAG = "newHabitPage"

/** An uppercase section label, as the New project page has. */
@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = EInkTheme.typography.sectionHeader,
        color = EInkTheme.colors.content,
        modifier = Modifier
            .semantics { heading() }
            .padding(horizontal = EInkTheme.sizes.Margin)
            .padding(top = EInkTheme.spacing.S, bottom = EInkTheme.spacing.XS),
    )
}

/** A setting: its [name] with its [value] below, the whole row a button at least 48 dp high that calls [onClick]. */
@Composable
private fun SettingRow(name: String, value: String, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = EInkTheme.sizes.MinTouchTarget)
            .noMotionClickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = EInkTheme.sizes.Margin),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(name, style = EInkTheme.typography.settingName, color = EInkTheme.colors.content)
        Text(value, style = EInkTheme.typography.value, color = EInkTheme.colors.content)
    }
}

/**
 * One weekday of the Days choice: its one-letter name in a 48 dp target, underlined by a heavy bar while [picked]. It
 * reads as the day's full name, and as a checkbox that is on or off.
 */
@Composable
private fun DayToggle(day: DayOfWeek, picked: Boolean, locale: Locale, onClick: () -> Unit) {
    val color = EInkTheme.colors.content
    val gap = EInkTheme.spacing.XS
    Box(
        Modifier
            .size(EInkTheme.sizes.MinTouchTarget)
            .noMotionClickable(role = Role.Checkbox, onClick = onClick)
            .semantics {
                contentDescription = day.getDisplayName(TextStyle.FULL, locale)
                toggleableState = if (picked) ToggleableState.On else ToggleableState.Off
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = day.getDisplayName(TextStyle.NARROW, locale),
            style = EInkTheme.typography.settingName,
            color = color,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .clearAndSetSemantics {}
                .drawBehind {
                    if (picked) {
                        val bar = HeavyLine.toPx()
                        drawRect(color, topLeft = Offset(0f, size.height - bar), size = Size(size.width, bar))
                    }
                }
                .padding(bottom = gap + HeavyLine),
        )
    }
}
