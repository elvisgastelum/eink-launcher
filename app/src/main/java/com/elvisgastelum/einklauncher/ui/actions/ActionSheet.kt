package com.elvisgastelum.einklauncher.ui.actions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.elvisgastelum.einklauncher.data.settings.AddFavoriteResult
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.components.NoMotionTextField
import com.elvisgastelum.einklauncher.ui.components.Overlay
import com.elvisgastelum.einklauncher.ui.components.TextAction
import com.elvisgastelum.einklauncher.ui.components.TextActionStyle
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import kotlinx.coroutines.launch
import java.io.IOException

/** Test tag of the action sheet. */
const val ACTION_SHEET_TAG = "action_sheet"

private const val SAVE_ERROR = "Could not save. Try again."

/**
 * The long-press actions for [target]: add to or remove from favorites, rename, hide, app info,
 * uninstall (user apps only) and cancel, written through [repository] and [systemActions]. Visible
 * while [target] is not null; [onDismiss] closes it (scrim tap and Back do the same). [isFavorite]
 * tells which favorite action applies. Rename swaps the rows for a text field in place; a failed
 * action keeps the sheet open and shows a message row instead. Nothing animates.
 */
@Composable
fun ActionSheet(
    target: AppEntry?,
    isFavorite: Boolean,
    repository: SettingsRepository,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    systemActions: AppSystemActions = rememberAppSystemActions(),
) {
    var renaming by remember(target?.key) { mutableStateOf(false) }
    var message by remember(target?.key) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val currentKey by rememberUpdatedState(target?.key)

    // Runs a repository write for [forKey]. [block] returns a message to show, or null to close the
    // sheet; an IOException becomes a message instead of a crash. The outcome is dropped when the
    // sheet was closed or moved to another app while the write ran.
    fun write(forKey: AppKey, block: suspend () -> String?) {
        scope.launch {
            val outcome = try {
                block()
            } catch (e: IOException) {
                SAVE_ERROR
            }
            if (currentKey != forKey) return@launch
            if (outcome == null) onDismiss() else message = outcome
        }
    }

    Overlay(
        visible = target != null,
        onDismissRequest = onDismiss,
        modifier = modifier.testTag(ACTION_SHEET_TAG),
        dismissLabel = "Close",
    ) {
        if (target == null) return@Overlay
        val key = target.key
        Text(text = target.label, style = EInkTheme.typography.title, color = EInkTheme.colors.content)
        message?.let {
            Text(
                text = it,
                modifier = Modifier
                    .padding(vertical = EInkTheme.spacing.S)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                style = EInkTheme.typography.body,
                color = EInkTheme.colors.secondaryContent,
            )
        }
        if (renaming) {
            var text by remember(target.key) { mutableStateOf(target.label) }
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.requestFocus() }
            NoMotionTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus)
                    .semantics { contentDescription = "New name" },
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextAction("Cancel", onClick = { renaming = false })
                TextAction("Save", onClick = {
                    write(key) {
                        repository.setCustomLabel(key, text.trim())
                        null
                    }
                }, style = TextActionStyle.Main)
            }
        } else {
            if (isFavorite) {
                ActionRow("Remove from favorites") {
                    write(key) {
                        repository.removeFavorite(key)
                        null
                    }
                }
            } else {
                ActionRow("Add to favorites") {
                    write(key) {
                        when (repository.addFavorite(key)) {
                            AddFavoriteResult.ADDED, AddFavoriteResult.ALREADY_FAVORITE -> null
                            AddFavoriteResult.LIMIT_REACHED ->
                                "Favorites are full (${SettingsRepository.MAX_FAVORITES}). Remove one first."
                            AddFavoriteResult.HIDDEN -> "Hidden apps cannot be favorites."
                        }
                    }
                }
            }
            ActionRow("Rename") {
                message = null
                renaming = true
            }
            ActionRow("Hide") {
                write(key) {
                    repository.setHidden(key, true)
                    null
                }
            }
            ActionRow("App info") {
                if (systemActions.openAppInfo(key)) onDismiss() else message = "Could not open app info."
            }
            if (!target.isSystemApp) {
                ActionRow("Uninstall") {
                    if (systemActions.uninstall(key)) onDismiss() else message = "Could not start uninstall."
                }
            }
            TextAction("Cancel", onDismiss)
        }
    }
}

@Composable
private fun ActionRow(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = EInkTheme.sizes.MinTouchTarget)
            .noMotionClickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(text = text, style = EInkTheme.typography.body, color = EInkTheme.colors.content)
    }
}
