package com.elvisgastelum.einklauncher.ui.tasks.development

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentStateRules
import com.elvisgastelum.einklauncher.domain.tasks.EffortRules
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TaskCalendar
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority
import com.elvisgastelum.einklauncher.ui.components.TextAction
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.tasks.dueLabel
import com.elvisgastelum.einklauncher.ui.theme.EInkRadii
import com.elvisgastelum.einklauncher.ui.theme.EInkSizes
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import java.util.Locale

/**
 * A Development task's page (MVP-128), shown instead of the list: the [projectName] with Back ([onBack]), the task's
 * text, its five state boxes (tap one to call [onSetState]), the planned effort chips 1 2 3 5 8 13 (a tap calls
 * [onSetEffort] with the points, a tap on the chosen one with null), and the due date ([onPickDueDate]) and priority
 * ([onPickPriority]) values. The optional [bottomBar] (the Undo bar) ends the page. Nothing scrolls or animates.
 */
@Composable
internal fun DevelopmentTaskPage(
    task: Task,
    projectName: String,
    calendar: TaskCalendar,
    locale: Locale,
    onSetState: (DevelopmentState) -> Unit,
    onSetEffort: (Int?) -> Unit,
    onPickDueDate: () -> Unit,
    onPickPriority: () -> Unit,
    onBack: () -> Unit,
    bottomBar: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val space = EInkTheme.sizes.Margin
    val content = EInkTheme.colors.content
    Column(
        modifier
            .fillMaxSize()
            .testTag(TASK_PAGE_TAG)
            .padding(top = space, bottom = space),
    ) {
        Column(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = space),
            verticalArrangement = Arrangement.spacedBy(EInkTheme.spacing.M),
        ) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = EInkTheme.sizes.MinTouchTarget),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Epics come later (MVP-131): the "project › epic" line is the project for now.
                Text(
                    text = projectName,
                    style = EInkTheme.typography.sectionHeader,
                    color = content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextAction("Back", onClick = onBack)
            }
            Text(
                text = task.text,
                style = EInkTheme.typography.title,
                color = content,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            SectionHeader("STATE")
            val shown = DevelopmentStateRules.stateOf(task)
            Row(Modifier.fillMaxWidth()) {
                DevelopmentState.entries.forEach { state ->
                    StateCell(state, selected = state == shown, onClick = { onSetState(state) }, modifier = Modifier.weight(1f))
                }
            }
            SectionHeader("PLANNED EFFORT")
            Row(Modifier.fillMaxWidth()) {
                EffortRules.SCALE.forEach { points ->
                    EffortChip(
                        points = points,
                        selected = points == task.effort,
                        onClick = { onSetEffort(if (points == task.effort) null else points) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            SectionHeader("DUE · PRIORITY")
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                ValueButton(dueLabel(task, calendar, locale) ?: "No date", onPickDueDate)
                Text(" · ", style = EInkTheme.typography.value, color = content)
                ValueButton(priorityWord(task.priority), onPickPriority)
            }
        }
        bottomBar?.invoke()
    }
}

private fun priorityWord(priority: TaskPriority): String = when (priority) {
    TaskPriority.HIGH -> "High"
    TaskPriority.MEDIUM -> "Medium"
    TaskPriority.LOW -> "Low"
}

@Composable
private fun SectionHeader(text: String) {
    Text(text = text, style = EInkTheme.typography.sectionHeader, color = EInkTheme.colors.content)
}

/** One state's cell: its [StateBox] with the short label under it, a 48 dp radio target. */
@Composable
private fun StateCell(state: DevelopmentState, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier
            .heightIn(min = EInkTheme.sizes.MinTouchTarget)
            .noMotionClickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        StateBox(state)
        Text(
            text = state.shortLabel(),
            style = EInkTheme.typography.label,
            color = EInkTheme.colors.content,
            textAlign = TextAlign.Center,
            maxLines = 1,
            textDecoration = if (selected) TextDecoration.Underline else null,
        )
    }
}

/** One planned effort chip in a 48 dp radio target: filled when chosen, outlined otherwise. */
@Composable
private fun EffortChip(points: Int, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = EInkTheme.colors
    val shape = RoundedCornerShape(EInkRadii.S)
    Box(
        modifier
            .heightIn(min = EInkTheme.sizes.MinTouchTarget)
            .testTag(EFFORT_CHIP_TAG)
            .noMotionClickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = points.toString(),
            style = EInkTheme.typography.action,
            color = if (selected) colors.background else colors.content,
            maxLines = 1,
            modifier = Modifier
                .background(if (selected) colors.content else colors.background, shape)
                .border(EInkSizes.Hairline, colors.content, shape)
                .padding(horizontal = EInkTheme.spacing.S, vertical = EInkTheme.spacing.XS),
        )
    }
}

@Composable
private fun ValueButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .heightIn(min = EInkTheme.sizes.MinTouchTarget)
            .noMotionClickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(text = text, style = EInkTheme.typography.value, color = EInkTheme.colors.content)
    }
}
