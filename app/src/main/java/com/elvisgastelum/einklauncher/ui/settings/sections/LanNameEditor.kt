package com.elvisgastelum.einklauncher.ui.settings.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import com.elvisgastelum.einklauncher.data.settings.LanName
import com.elvisgastelum.einklauncher.data.settings.LanNameProblem
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.ui.components.NoMotionTextField
import com.elvisgastelum.einklauncher.ui.components.TextAction
import com.elvisgastelum.einklauncher.ui.components.TextActionStyle
import com.elvisgastelum.einklauncher.ui.settings.SettingsTopBar
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import kotlinx.coroutines.launch

/** Test tag of the heavy rule under the name field. */
internal const val LAN_NAME_RULE_TAG = "lan_name_rule"

/** Test tag of the line under the field: the rule for a valid name, the reason for an invalid one. */
internal const val LAN_NAME_HINT_TAG = "lan_name_hint"

/**
 * The name a computer opens as `http://<name>.local` (screen 25): a focused field prefilled with the current name,
 * Reset to put hibreak back in the field and Save to store the name and return. An invalid name keeps Save off and
 * explains why. Back discards.
 */
@Composable
internal fun LanNameEditor(
    repository: SettingsRepository,
    settings: LauncherSettings,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    // Keyed on nothing so typing is not reset when the stored settings recompose this page.
    var text by rememberSaveable { mutableStateOf(settings.lanName) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val problem = LanName.problem(text)
    // A second Save tap (or Done) while the first is storing would go back twice, past Settings.
    var saving by remember { mutableStateOf(false) }
    val save = {
        if (problem == null && !saving) {
            saving = true
            scope.launch {
                if (repository.setLanName(text)) onBack() else saving = false
            }
        }
        Unit
    }
    Column(modifier.fillMaxSize().padding(EInkTheme.spacing.M)) {
        SettingsTopBar("Name", "Back", onBack)
        Text(
            text = "The address your computer opens.",
            modifier = Modifier.padding(vertical = EInkTheme.spacing.S),
            style = EInkTheme.typography.body,
            color = EInkTheme.colors.content,
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                NoMotionTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focus)
                        .semantics { contentDescription = "Name" },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(EInkTheme.sizes.Hairline)
                        .background(EInkTheme.colors.content)
                        .testTag(LAN_NAME_RULE_TAG),
                )
            }
            Box(Modifier.heightIn(min = EInkTheme.sizes.MinTouchTarget), contentAlignment = Alignment.CenterStart) {
                Text(
                    text = LanName.SUFFIX,
                    style = EInkTheme.typography.body,
                    color = EInkTheme.colors.content,
                )
            }
        }
        Text(
            text = problem?.let(::reason) ?: "Letters, numbers and hyphens.",
            modifier = Modifier
                .padding(top = EInkTheme.spacing.S)
                .testTag(LAN_NAME_HINT_TAG)
                .semantics { liveRegion = LiveRegionMode.Polite },
            style = EInkTheme.typography.body,
            color = if (problem == null) EInkTheme.colors.divider else EInkTheme.colors.content,
        )
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = EInkTheme.spacing.S),
            horizontalArrangement = Arrangement.spacedBy(EInkTheme.spacing.S, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextAction("Reset", onClick = { text = LanName.DEFAULT })
            TextAction("Save", onClick = { save() }, style = TextActionStyle.Main, enabled = problem == null)
        }
    }
}

private fun reason(problem: LanNameProblem): String = when (problem) {
    LanNameProblem.Empty -> "Type a name."
    LanNameProblem.BadCharacter -> "Use only letters a to z, numbers and hyphens."
    LanNameProblem.TooLong -> "Use ${LanName.MAX_LENGTH} characters or fewer."
    LanNameProblem.HyphenAtEdge -> "A name can't start or end with a hyphen."
}
