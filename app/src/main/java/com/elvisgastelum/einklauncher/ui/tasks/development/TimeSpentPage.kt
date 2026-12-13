package com.elvisgastelum.einklauncher.ui.tasks.development

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.ui.components.NoMotionTextField
import com.elvisgastelum.einklauncher.ui.components.TextAction
import com.elvisgastelum.einklauncher.ui.components.TextActionStyle
import com.elvisgastelum.einklauncher.ui.tasks.SectionLabel
import com.elvisgastelum.einklauncher.ui.tasks.TasksTitleRow
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** Test tag of the Time spent page (MVP-129). */
internal const val TIME_SPENT_PAGE_TAG = "timeSpentPage"

/** Test tag of the minutes field of the Time spent page. */
internal const val TIME_SPENT_FIELD_TAG = "timeSpentField"

/** At most six digits: up to 999999 minutes ([com.elvisgastelum.einklauncher.domain.tasks.TimerRules.MAX_MINUTES]). */
private const val MAX_MINUTES_DIGITS = 6

/**
 * Set… on a Development task's page (MVP-129), as Shopping's Amount page: "Time spent" with Back ([onBack]), the
 * [task]'s text, then a field of whole minutes ([text], digits only, [onTextChange]). Done on the keyboard or Save
 * calls [onSave] with the minutes typed, or null when the field is blank.
 */
@Composable
internal fun TimeSpentPage(
    task: Task,
    text: String,
    onTextChange: (String) -> Unit,
    onSave: (Int?) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val space = EInkTheme.sizes.Margin
    val save = { onSave(text.toIntOrNull()) }
    Column(modifier.fillMaxSize().testTag(TIME_SPENT_PAGE_TAG).padding(top = space, bottom = space)) {
        TasksTitleRow("Time spent", "Back", onAction = onBack)
        Text(
            text = task.text,
            style = EInkTheme.typography.value,
            color = EInkTheme.colors.content,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = space, vertical = EInkTheme.spacing.XS),
        )
        SectionLabel("Minutes")
        NoMotionTextField(
            value = text,
            onValueChange = { onTextChange(it.filter(Char::isDigit).take(MAX_MINUTES_DIGITS)) },
            modifier = Modifier
                .padding(horizontal = space)
                .fillMaxWidth()
                .testTag(TIME_SPENT_FIELD_TAG),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { save() }),
        )
        Box(Modifier.weight(1f))
        Box(Modifier.fillMaxWidth().padding(top = EInkTheme.spacing.S), contentAlignment = Alignment.Center) {
            TextAction(text = "Save", onClick = save, style = TextActionStyle.Main)
        }
    }
}
