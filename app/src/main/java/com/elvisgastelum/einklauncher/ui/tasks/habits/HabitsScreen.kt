package com.elvisgastelum.einklauncher.ui.tasks.habits

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import com.elvisgastelum.einklauncher.domain.habits.Habit
import com.elvisgastelum.einklauncher.domain.habits.HabitBox
import com.elvisgastelum.einklauncher.domain.habits.HabitGroup
import com.elvisgastelum.einklauncher.domain.habits.HabitHistory
import com.elvisgastelum.einklauncher.domain.habits.HabitKind
import com.elvisgastelum.einklauncher.domain.habits.HabitStats
import com.elvisgastelum.einklauncher.domain.paging.Paging
import com.elvisgastelum.einklauncher.domain.tasks.TaskCalendar
import com.elvisgastelum.einklauncher.ui.gestures.GestureScreen
import com.elvisgastelum.einklauncher.ui.gestures.ProvideScreenGestures
import com.elvisgastelum.einklauncher.ui.gestures.ScreenGestures
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.paging.PagedScreen
import com.elvisgastelum.einklauncher.ui.paging.PagedTextEndInset
import com.elvisgastelum.einklauncher.ui.paging.pagedText
import com.elvisgastelum.einklauncher.ui.tasks.AddTaskRow
import com.elvisgastelum.einklauncher.ui.tasks.TasksTitleRow
import com.elvisgastelum.einklauncher.ui.tasks.taskPages
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import java.util.Locale

/** Test tag of the [HabitsScreen] column. */
internal const val HABITS_SCREEN_TAG = "habitsScreen"

/** One line of the paged list: the hidden list items' line, a group's header, or a habit. */
private sealed interface HabitItem {
    data class Hidden(val count: Int) : HabitItem
    data class Header(val group: HabitGroup) : HabitItem
    data class Row(val habit: Habit) : HabitItem
}

/**
 * [habits] (already in list order) with a header before the first habit of each group (none when no habit has a group),
 * after the [hiddenItemsLine] when the project stores [hiddenItems] list items.
 */
private fun habitItems(habits: List<Habit>, hiddenItems: Int): List<HabitItem> {
    val items = mutableListOf<HabitItem>()
    if (hiddenItems > 0) items += HabitItem.Hidden(hiddenItems)
    var group: HabitGroup? = null
    habits.forEach { habit ->
        if (habit.group != null && habit.group != group) items += HabitItem.Header(habit.group)
        group = habit.group
        items += HabitItem.Row(habit)
    }
    return items
}

/**
 * Splits the list's items into pages as [taskPages] does, as item indexes, but keeps each header ([headers]) on the page
 * of the habit after it, so a group's header never ends a page. A header and habit too tall for one page together (a
 * very short area) stay apart, so neither is cut off.
 */
internal fun habitPages(headers: List<Boolean>, heightsPx: List<Int>, areaHeightPx: Int): List<List<Int>> {
    fun joins(index: Int) = headers[index] && index + 1 < heightsPx.size &&
        (areaHeightPx <= 0 || heightsPx[index] + heightsPx[index + 1] <= areaHeightPx)
    val blocks = buildList {
        var index = 0
        while (index < heightsPx.size) {
            val size = if (joins(index)) 2 else 1
            add((index until index + size).toList())
            index += size
        }
    }
    return taskPages(blocks.map { block -> block.sumOf { heightsPx[it] } }, areaHeightPx)
        .map { page -> page.flatMap { blocks[it] } }
}

/**
 * The list of a Habit tracker project: the [title] (a button when [onTitleClick] is set) with "⋯" ([onMenu]) and Close, the
 * add field with its Add action, the line of today ([todayLine]), and the [habits] (list order, [HabitRules.ofProject]) in
 * pages with a header before each group. When the project still stores [hiddenItems] list items, the first page starts
 * with the [hiddenItemsLine], text only. Add, the keyboard's Done and a hardware Enter pass the typed [text], trimmed, to
 * [onAdd], which opens the New habit page; blank text only closes the keyboard. While the field has a focus it got in
 * touch mode, Close and "⋯" hide and Back only clears that focus, as on the Tasks screen. A tap on a habit's box calls
 * [onTick], and a tap on the rest of its row opens its page through [onOpen]. The list's [page] is owned by the caller,
 * so it is kept while a habit's page is open; [onPageChange] reports another. When the habit [followId] (the one just created) lands on another page, that page is shown, as the Tasks
 * screen does for a task just added.
 * The typed [text] is owned by the caller. Swipe down on the first page focuses the field and opens the keyboard, and right
 * to left goes home through [onGoHome], as on the Tasks screen.
 */
@Composable
internal fun HabitsScreen(
    title: String,
    onTitleClick: (() -> Unit)?,
    onMenu: (() -> Unit)?,
    onClose: () -> Unit,
    onGoHome: () -> Unit,
    text: String,
    onTextChange: (String) -> Unit,
    onAdd: (String) -> Unit,
    habits: List<Habit>,
    history: HabitHistory,
    calendar: TaskCalendar,
    locale: Locale,
    onTick: (Habit) -> Unit,
    modifier: Modifier = Modifier,
    hiddenItems: Int = 0,
    followId: Long? = null,
    onOpen: (Habit) -> Unit = {},
    page: Int = 0,
    onPageChange: (Int) -> Unit = {},
) {
    val space = EInkTheme.sizes.Margin
    val field = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val inputModes = LocalInputModeManager.current
    // While the field has a focus it got in touch mode, as on the Tasks screen: Close and "⋯" hide and Back only ends it.
    var adding by remember { mutableStateOf(false) }
    BackHandler(enabled = adding) { focusManager.clearFocus(force = true) }
    val submit: (String) -> Unit = {
        onAdd(it.trim())
        focusManager.clearFocus(force = true)
    }
    val gestures = ScreenGestures(
        GestureScreen.Tasks,
        onGoHome = onGoHome,
        onFocusField = {
            field.requestFocus()
            keyboard?.show()
        },
    )
    Column(
        modifier
            .fillMaxSize()
            .testTag(HABITS_SCREEN_TAG)
            .focusGroup()
            .padding(top = space, bottom = space),
    ) {
        TasksTitleRow(
            title = title,
            actionLabel = if (adding) null else "Close",
            onAction = onClose,
            onTitleClick = onTitleClick,
            onMenu = if (adding) null else onMenu,
        )
        AddTaskRow(
            text = text,
            onTextChange = onTextChange,
            onSubmit = submit,
            onBlankDone = { focusManager.clearFocus(force = true) },
            onEnterKey = submit,
            onFocusChange = { focused -> adding = focused && inputModes.inputMode == InputMode.Touch },
            actionLabel = "Add",
            hint = "Add a habit",
            focus = field,
            modifier = Modifier.padding(horizontal = space),
        )
        if (habits.isNotEmpty()) {
            Text(
                text = todayLine(habits, history, calendar, locale),
                style = EInkTheme.typography.value,
                color = EInkTheme.colors.content,
                modifier = Modifier.padding(horizontal = space, vertical = EInkTheme.spacing.XS),
            )
        }
        ProvideScreenGestures(gestures) {
            HabitPagedList(
                habits = habits,
                history = history,
                calendar = calendar,
                locale = locale,
                page = page,
                onPageChange = onPageChange,
                onTick = onTick,
                hiddenItems = hiddenItems,
                followId = followId,
                onOpen = onOpen,
                modifier = Modifier.weight(1f).padding(start = space),
            )
        }
    }
}

/**
 * The paged list: the heights of the headers and rows are measured, [habitPages] splits them to fit the area, and only
 * the items of the current [page] are composed. With no [habits] a note is centred in the area. The habit [followId] is
 * followed as [com.elvisgastelum.einklauncher.ui.tasks.TaskPagedList] follows a task: when it changes place or lands on
 * another page, the page that now holds it is shown at once and reported through [onPageChange].
 */
@Composable
private fun HabitPagedList(
    habits: List<Habit>,
    history: HabitHistory,
    calendar: TaskCalendar,
    locale: Locale,
    page: Int,
    onPageChange: (Int) -> Unit,
    onTick: (Habit) -> Unit,
    modifier: Modifier = Modifier,
    hiddenItems: Int = 0,
    followId: Long? = null,
    onOpen: (Habit) -> Unit = {},
) {
    val items = habitItems(habits, hiddenItems)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val rowStyle = EInkTheme.typography.appRow
    val lineStyle = EInkTheme.typography.value
    val headerStyle = EInkTheme.typography.sectionHeader
    val spacing = EInkTheme.spacing
    val minHeight = EInkTheme.sizes.MinTouchTarget
    var area by remember { mutableStateOf(IntSize.Zero) }
    // Every row is one line of name and one of text, so the heights depend on the styles only.
    val (rowHeight, headerHeight) = remember(measurer, density, rowStyle, lineStyle, headerStyle, spacing, minHeight) {
        with(density) {
            val name = measurer.measure("Ag", rowStyle, maxLines = 1).size.height
            val line = measurer.measure("Ag", lineStyle, maxLines = 1).size.height
            val header = measurer.measure("MORNING", headerStyle, maxLines = 1).size.height
            maxOf(minHeight.roundToPx(), name + line + 2 * spacing.S.roundToPx()) to
                header + spacing.S.roundToPx() + spacing.XS.roundToPx()
        }
    }
    // The hidden items' line may wrap, so it is measured at the area's width.
    val hiddenHeight = remember(hiddenItems, area.width, measurer, lineStyle, spacing, density) {
        val text = hiddenItemsLine(hiddenItems)
        val width = Constraints(maxWidth = area.width.coerceAtLeast(1))
        measurer.measure(text, lineStyle, constraints = width).size.height + with(density) { spacing.XS.roundToPx() * 2 }
    }
    val heights = items.map {
        when (it) {
            is HabitItem.Hidden -> hiddenHeight
            is HabitItem.Header -> headerHeight
            is HabitItem.Row -> rowHeight
        }
    }
    val pages = habitPages(items.map { it is HabitItem.Header }, heights, area.height)
    val followIndex = followId?.let { id ->
        items.indexOfFirst { it is HabitItem.Row && it.habit.id == id }.takeIf { it >= 0 }
    }
    val followPage = followIndex?.let { index -> pages.indexOfFirst { index in it }.takeIf { it >= 0 } }
    // Where the followed habit was when its page was last shown: a new place or page means it has to be shown again.
    val place = followIndex to followPage
    var followed by remember { mutableStateOf(place) }
    val current = followPage?.takeIf { place != followed } ?: Paging.clampPage(page, pages.size)
    SideEffect {
        if (place != followed) {
            followed = place
            if (followPage != null && followPage != page) onPageChange(followPage)
        }
    }
    PagedScreen(pages.size, current, onPageChange, modifier) { shown ->
        Box(
            Modifier
                .fillMaxSize()
                .clipToBounds()
                .padding(end = EInkTheme.sizes.Margin)
                .pagedText()
                .onSizeChanged { area = it },
        ) {
            if (habits.isEmpty()) {
                Column(Modifier.fillMaxSize()) {
                    if (hiddenItems > 0) HiddenItemsLine(hiddenItems)
                    // Gives up the dots' width at the start too, so the note stays centred on the screen.
                    Column(
                        Modifier.weight(1f).fillMaxWidth().padding(start = PagedTextEndInset),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("No habits yet.", style = EInkTheme.typography.body, color = EInkTheme.colors.content)
                        Text("Type above to add a habit.", style = EInkTheme.typography.body, color = EInkTheme.colors.divider)
                    }
                }
            } else {
                Column {
                    pages.getOrNull(shown).orEmpty().forEach { index ->
                        when (val item = items[index]) {
                            is HabitItem.Hidden -> HiddenItemsLine(item.count)
                            is HabitItem.Header -> GroupHeader(item.group)
                            is HabitItem.Row -> HabitRow(item.habit, history, calendar, locale, onTick, onOpen)
                        }
                    }
                }
            }
        }
    }
}

/** The [hiddenItemsLine] in the due lines' style: plain text, with no action. */
@Composable
private fun HiddenItemsLine(count: Int) {
    Text(
        text = hiddenItemsLine(count),
        style = EInkTheme.typography.value,
        color = EInkTheme.colors.content,
        modifier = Modifier.padding(vertical = EInkTheme.spacing.XS),
    )
}

@Composable
private fun GroupHeader(group: HabitGroup) {
    Text(
        text = groupLabel(group).uppercase(),
        style = EInkTheme.typography.sectionHeader,
        color = EInkTheme.colors.content,
        modifier = Modifier
            .semantics { heading() }
            .padding(top = EInkTheme.spacing.S, bottom = EInkTheme.spacing.XS),
    )
}

/**
 * One habit: today's box in a 48 dp touch target, the name (with "count/target" after it for a count habit), the last 7
 * days as squares, and the [habitLine] under the name. The box ticks today ([onTick]); the rest of the row opens the
 * habit's page ([onOpen]).
 */
@Composable
private fun HabitRow(
    habit: Habit,
    history: HabitHistory,
    calendar: TaskCalendar,
    locale: Locale,
    onTick: (Habit) -> Unit,
    onOpen: (Habit) -> Unit,
) {
    val days = history.of(habit.id)
    val count = history.count(habit.id, calendar.today)
    val box = HabitStats.box(habit, count)
    val isCount = habit.kind == HabitKind.COUNT
    val touch = EInkTheme.sizes.MinTouchTarget
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = touch)
            .testTag(HABIT_ROW_TAG),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(touch)
                .noMotionClickable(role = Role.Checkbox) { onTick(habit) }
                .semantics {
                    contentDescription = habit.name
                    toggleableState = when (box) {
                        HabitBox.FULL -> ToggleableState.On
                        HabitBox.PARTIAL -> ToggleableState.Indeterminate
                        HabitBox.EMPTY -> ToggleableState.Off
                    }
                    if (isCount) stateDescription = "$count of ${habit.target}"
                }
                .testTag(HABIT_BOX_TAG),
            contentAlignment = Alignment.CenterStart,
        ) {
            HabitBoxDrawing(box)
        }
        Column(
            Modifier
                .weight(1f)
                .noMotionClickable(onClickLabel = "Open", role = Role.Button) { onOpen(habit) }
                .padding(vertical = EInkTheme.spacing.S),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = habit.name,
                    style = EInkTheme.typography.appRow,
                    color = EInkTheme.colors.content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (isCount) {
                    Text(
                        text = "$count/${habit.target}",
                        style = EInkTheme.typography.value,
                        color = EInkTheme.colors.content,
                        modifier = Modifier.padding(start = EInkTheme.spacing.S),
                    )
                }
                Spacer(Modifier.width(EInkTheme.spacing.M))
                HabitSquares(HabitStats.lastDays(habit, days, calendar.today))
            }
            Text(
                text = habitLine(habit, days, calendar, locale),
                style = EInkTheme.typography.value,
                color = EInkTheme.colors.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
