package com.elvisgastelum.einklauncher.ui.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.elvisgastelum.einklauncher.ui.components.IconAction
import com.elvisgastelum.einklauncher.ui.components.TextAction
import com.elvisgastelum.einklauncher.ui.components.TextActionStyle
import com.elvisgastelum.einklauncher.ui.gestures.launcherGestures
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.WeekFields
import java.util.Locale

/** Test tag of the [TaskDatePage] column. */
internal const val TASK_DATE_PAGE_TAG = "taskDatePage"

/**
 * Screen C3, a month page where the owner picks a due date. It opens on the month of [initial] with that day
 * chosen. The arrows and a swipe up or down change the month without changing the chosen day, and tapping a day
 * chooses it without changing the month. Today ([today]) is underlined and the chosen day is filled. The main
 * button names the date it sets: it calls [onSet] with the chosen day. "Clear" calls [onClear] and "Back"
 * calls [onBack]. Weeks start on the first day of [locale]. There is no animation and nothing scrolls.
 */
@Composable
internal fun TaskDatePage(
    initial: LocalDate,
    today: LocalDate,
    locale: Locale,
    onSet: (LocalDate) -> Unit,
    onClear: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var month by rememberSaveable { mutableStateOf(YearMonth.from(initial)) }
    var chosen by rememberSaveable { mutableStateOf(initial) }
    val firstDay = WeekFields.of(locale).firstDayOfWeek
    val space = EInkTheme.sizes.Margin
    Column(
        modifier
            .fillMaxSize()
            .testTag(TASK_DATE_PAGE_TAG)
            .launcherGestures(
                onNextPage = { month = month.plusMonths(1) },
                onPreviousPage = { month = month.minusMonths(1) },
            )
            .padding(top = space, bottom = space),
    ) {
        TasksTitleRow("Due date", "Back", onBack)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = space),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconAction(contentDescription = "Previous month", onClick = { month = month.minusMonths(1) }) {
                Text("‹", style = EInkTheme.typography.appRow, color = EInkTheme.colors.content)
            }
            Text(
                text = monthTitle(month, locale),
                style = EInkTheme.typography.appRow,
                color = EInkTheme.colors.content,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            IconAction(contentDescription = "Next month", onClick = { month = month.plusMonths(1) }) {
                Text("›", style = EInkTheme.typography.appRow, color = EInkTheme.colors.content)
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = space).clearAndSetSemantics {}) {
            weekdayLetters(firstDay, locale).forEach { letter ->
                Text(
                    text = letter,
                    style = EInkTheme.typography.sectionHeader,
                    color = EInkTheme.colors.content,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = space)) {
            monthCells(month, firstDay).chunked(DAYS_IN_WEEK).forEach { week ->
                Row(Modifier.fillMaxWidth()) {
                    week.forEach { day ->
                        val cell = Modifier.weight(1f).heightIn(min = EInkTheme.sizes.MinTouchTarget)
                        if (day == null) {
                            Box(cell)
                        } else {
                            DayCell(
                                day = day,
                                isToday = day == today,
                                isChosen = day == chosen,
                                locale = locale,
                                onChoose = { chosen = day },
                                modifier = cell,
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(EInkTheme.spacing.S, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextAction("Clear", onClick = onClear)
            TextAction(
                text = setDateLabel(chosen, today, locale),
                onClick = { onSet(chosen) },
                style = TextActionStyle.Main,
            )
        }
    }
}

/** One day of the month grid: filled when [isChosen], with its number underlined when [isToday]. */
@Composable
private fun DayCell(
    day: LocalDate,
    isToday: Boolean,
    isChosen: Boolean,
    locale: Locale,
    onChoose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = EInkTheme.colors
    val bar = EInkTheme.sizes.FocusBorder
    val description = dayDescription(day, locale)
    val underline = if (isChosen) colors.background else colors.content
    Box(
        modifier
            .noMotionClickable(role = Role.RadioButton, onClick = onChoose)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                selected = isChosen
            }
            .padding(EInkTheme.spacing.XS)
            .background(if (isChosen) colors.content else colors.background),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = day.dayOfMonth.toString(),
            style = EInkTheme.typography.settingName,
            color = if (isChosen) colors.background else colors.content,
            textAlign = TextAlign.Center,
            modifier = if (isToday) {
                Modifier.drawBehind {
                    val thickness = bar.toPx()
                    drawRect(underline, Offset(0f, size.height), Size(size.width, thickness))
                }
            } else {
                Modifier
            },
        )
    }
}
