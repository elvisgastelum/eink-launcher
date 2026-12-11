package com.elvisgastelum.einklauncher.ui.settings.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.ui.components.NoMotionTextField
import com.elvisgastelum.einklauncher.ui.components.TextAction
import com.elvisgastelum.einklauncher.ui.components.TextActionStyle
import com.elvisgastelum.einklauncher.ui.settings.SettingsTopBar
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import kotlinx.coroutines.launch

/** Test tag of the heavy rule under the footer note field. */
internal const val FOOTER_NOTE_RULE_TAG = "footer_note_rule"

/**
 * The one-line note at the bottom of home: a focused field prefilled with the current note, Clear to empty
 * the field and Save to store the trimmed text (an empty note hides the line) and return. Back discards.
 */
@Composable
internal fun FooterNoteEditor(
    repository: SettingsRepository,
    settings: LauncherSettings,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    // Keyed on nothing so typing is not reset when the stored settings recompose this page.
    var text by rememberSaveable { mutableStateOf(settings.footerNote) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val save = {
        scope.launch {
            repository.setFooterNote(text.trim())
            onBack()
        }
        Unit
    }
    Column(modifier.fillMaxSize().padding(EInkTheme.spacing.M)) {
        SettingsTopBar("Footer note", "Back", onBack)
        Text(
            text = "One line at the bottom of home. Leave empty to hide it.",
            modifier = Modifier.padding(vertical = EInkTheme.spacing.S),
            style = EInkTheme.typography.body,
            color = EInkTheme.colors.content,
        )
        NoMotionTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focus)
                .semantics { contentDescription = "Footer note" },
            singleLine = true,
            placeholder = "Empty",
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { save() }),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(EInkTheme.sizes.Hairline)
                .background(EInkTheme.colors.content)
                .testTag(FOOTER_NOTE_RULE_TAG),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = EInkTheme.spacing.S),
            horizontalArrangement = Arrangement.spacedBy(EInkTheme.spacing.S, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextAction("Clear", onClick = { text = "" })
            TextAction("Save", onClick = { save() }, style = TextActionStyle.Main)
        }
    }
}
