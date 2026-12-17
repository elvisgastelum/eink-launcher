package com.elvisgastelum.einklauncher.ui.tasks

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.ui.components.HeavyLine
import com.elvisgastelum.einklauncher.ui.components.NoMotionTextField
import com.elvisgastelum.einklauncher.ui.components.TextAction
import com.elvisgastelum.einklauncher.ui.components.TextActionStyle
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** Test tag of the [ProjectPage] column. */
internal const val PROJECT_PAGE_TAG = "projectPage"

/** Test tag of the project name field. */
internal const val PROJECT_NAME_FIELD_TAG = "projectNameField"

/**
 * The New project page, or the Rename page when [type] is null: the [title] with "Back" ([onBack], which changes
 * nothing), a "Name" label over the one-line name field ([name], [onNameChange]; the keyboard's Done only clears the
 * focus), and, for a new project, a "Type" label over the six types in enum order (the picked one underlined and
 * selected, [onTypeChange]) with the one-line description of the picked type under them. The main action at the bottom
 * centre, [actionLabel] (Create or Save), calls [onSubmit] and is greyed while [name] is blank or [actionEnabled] is
 * false. The caller owns the name and the type, so they outlive this page, and does the writing. [extra] goes under the name
 * and has the height left over the action, which it never pushes off the screen (an epic's goal).
 */
@Composable
internal fun ProjectPage(
    title: String,
    name: String,
    onNameChange: (String) -> Unit,
    type: ProjectType?,
    onTypeChange: (ProjectType) -> Unit,
    actionLabel: String,
    onSubmit: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    // Shopping (MVP-132): a caller's own condition, such as an aisle name that is not taken yet.
    actionEnabled: Boolean = true,
    extra: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val space = EInkTheme.sizes.Margin
    val focusManager = LocalFocusManager.current
    Column(
        modifier
            .fillMaxSize()
            .testTag(PROJECT_PAGE_TAG)
            .padding(top = space, bottom = space),
    ) {
        TasksTitleRow(title, "Back", onBack)
        SectionLabel("Name")
        NoMotionTextField(
            value = name,
            onValueChange = onNameChange,
            modifier = Modifier.padding(horizontal = space).fillMaxWidth().testTag(PROJECT_NAME_FIELD_TAG),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus(force = true) }),
        )
        if (type != null) {
            SectionLabel("Type")
            ProjectType.entries.forEach { entry -> TypeRow(entry, entry == type) { onTypeChange(entry) } }
            Text(
                text = type.description(),
                style = EInkTheme.typography.body,
                color = EInkTheme.colors.content,
                modifier = Modifier.padding(horizontal = space, vertical = EInkTheme.spacing.XS),
            )
        }
        if (extra != null) Column(Modifier.weight(1f), content = extra) else Spacer(Modifier.weight(1f))
        Box(Modifier.fillMaxWidth().padding(top = EInkTheme.spacing.S), contentAlignment = Alignment.Center) {
            TextAction(actionLabel, onClick = onSubmit, style = TextActionStyle.Main, enabled = name.isNotBlank() && actionEnabled)
        }
    }
}

/** An uppercase section label, as the pop-ups' headers are; Shopping's Amount page uses it too. */
@Composable
internal fun SectionLabel(text: String) {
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

/** One type to pick: a radio row at least a menu row high, the picked one underlined and selected. */
@Composable
private fun TypeRow(type: ProjectType, picked: Boolean, onPick: () -> Unit) {
    val color = EInkTheme.colors.content
    val gap = EInkTheme.spacing.XS
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = EInkTheme.spacing.MenuRow)
            .noMotionClickable(role = Role.RadioButton, onClick = onPick)
            .semantics { selected = picked }
            .padding(horizontal = EInkTheme.sizes.Margin),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = type.label(),
            style = EInkTheme.typography.appRow,
            color = color,
            // Every row keeps room for the underline, so the picked one does not shift the others.
            modifier = Modifier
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
