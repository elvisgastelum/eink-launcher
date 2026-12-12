package com.elvisgastelum.einklauncher.ui.tasks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.elvisgastelum.einklauncher.domain.tasks.AutoClearDelay
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority
import com.elvisgastelum.einklauncher.ui.components.PopUpState
import com.elvisgastelum.einklauncher.ui.components.TextAction
import com.elvisgastelum.einklauncher.ui.components.TextActionStyle
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import java.time.LocalDate

/** One entry of a task menu: its [label] and what choosing it does. */
internal class TaskMenuItem(val label: String, val onChoose: () -> Unit)

/**
 * Shows a task's long-press menu (screen C) as the shared sheet drawn at the app shell, over the dimmed screen: [title]
 * (the task's text, at most three lines), one row per item in order, and a plain Cancel at the bottom right. Choosing an
 * item closes the menu first, so the item may open the next pop-up. Cancel, Back or a tap on the dimmed screen closes
 * it without a choice. The Completed page's menu (screen F2) uses it with its own items.
 */
internal fun PopUpState.showTaskMenu(title: String, items: List<TaskMenuItem>) {
    showSheet {
        Text(
            text = title,
            style = EInkTheme.typography.title,
            color = EInkTheme.colors.content,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() }.padding(bottom = EInkTheme.spacing.XS),
        )
        items.forEach { item ->
            MenuRow(item.label) {
                dismiss()
                item.onChoose()
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextAction("Cancel", onClick = ::dismiss)
        }
    }
}

/**
 * Shows a confirmation (as screen F1): [question], [message] under it, then a plain Cancel and [action] as the main
 * button at the right. [onConfirm] runs after the pop-up closes; Cancel, Back or a tap on the veil close it without.
 */
internal fun PopUpState.showConfirmation(question: String, message: String, action: String, onConfirm: () -> Unit) {
    show {
        Text(
            text = question,
            style = EInkTheme.typography.appRow,
            color = EInkTheme.colors.content,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = message,
            style = EInkTheme.typography.body,
            color = EInkTheme.colors.content,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = EInkTheme.spacing.XS),
        )
        Row(
            Modifier.fillMaxWidth().padding(top = EInkTheme.spacing.S),
            horizontalArrangement = Arrangement.spacedBy(EInkTheme.spacing.S, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextAction("Cancel", onClick = ::dismiss)
            TextAction(action, onClick = {
                dismiss()
                onConfirm()
            }, style = TextActionStyle.Main)
        }
    }
}

/** Asks before [task] is deleted from the phone; [onDelete] runs only after Delete. */
internal fun PopUpState.showDeleteTask(task: Task, onDelete: () -> Unit) = showConfirmation(
    question = "Delete this task?",
    message = "\"${task.text}\" is deleted from the phone.",
    action = "Delete",
    onConfirm = onDelete,
)

/**
 * Screen G: how long a task stays done before auto clear deletes it, with [current] underlined; [onDelay] gets the one
 * chosen (the caller also turns auto clear on).
 */
internal fun PopUpState.showAutoClearDelayChoice(current: AutoClearDelay, onDelay: (AutoClearDelay) -> Unit) {
    val delays = AutoClearDelay.entries
    showChoice(
        title = "Clear completed tasks after",
        options = delays.map(::autoClearDelayLabel),
        current = current.ordinal,
        onChoose = { onDelay(delays[it]) },
    )
}

/** Screen F1: asks before the [count] done tasks are all deleted; [onClear] runs only after Clear. */
internal fun PopUpState.showClearList(count: Int, onClear: () -> Unit) = showConfirmation(
    question = clearListQuestion(count),
    message = clearListMessage(count),
    action = "Clear",
    onConfirm = onClear,
)

/**
 * Screen C2: the due date choices for [task], counted from [today], with its current one underlined. A fixed choice
 * calls [onDate] with its date (null for No date); Pick a date… calls [onPick] to open the month page.
 */
internal fun PopUpState.showDueDateChoice(task: Task, today: LocalDate, onDate: (LocalDate?) -> Unit, onPick: () -> Unit) =
    showDateChoice("Due date", task.dueDate, today, onDate, onPick)

/**
 * The screen C2 choices titled [title] for [date] (null for none), counted from [today], with the current one
 * underlined. A fixed choice calls [onDate] with its date (null for No date); Pick a date… calls [onPick].
 */
internal fun PopUpState.showDateChoice(
    title: String,
    date: LocalDate?,
    today: LocalDate,
    onDate: (LocalDate?) -> Unit,
    onPick: () -> Unit,
) {
    val choices = DueDateChoice.entries
    showChoice(
        title = title,
        options = choices.map { it.label },
        current = currentDueDateChoice(date, today).ordinal,
        onChoose = { index ->
            when (val choice = choices[index]) {
                DueDateChoice.PICK -> onPick()
                else -> onDate(choice.dateFrom(today))
            }
        },
    )
}

/**
 * Screen C4: High, Medium and Low (in grey, as Low tasks are drawn), with [task]'s priority underlined; [onPriority]
 * gets the one chosen.
 */
internal fun PopUpState.showPriorityChoice(task: Task, onPriority: (TaskPriority) -> Unit) {
    val priorities = TaskPriority.entries
    showChoice(
        title = "Priority",
        options = priorities.map { it.choiceLabel() },
        current = task.priority.ordinal,
        greyed = setOf(TaskPriority.LOW.ordinal),
        onChoose = { onPriority(priorities[it]) },
    )
}

/**
 * A menu row as wide as its [label], left aligned, as in the app menu; the label uses the app menu's size and line
 * height (appRow) in SemiBold.
 */
@Composable
private fun MenuRow(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .heightIn(min = EInkTheme.spacing.MenuRow)
            .widthIn(min = EInkTheme.sizes.MinTouchTarget)
            .noMotionClickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = label,
            style = EInkTheme.typography.appRow.copy(fontWeight = FontWeight.SemiBold),
            color = EInkTheme.colors.content,
        )
    }
}
