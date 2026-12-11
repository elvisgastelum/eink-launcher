package com.elvisgastelum.einklauncher.ui.actions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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
private const val RENAME_HINT = "Leave empty to use the app's own name."

/**
 * The long-press bottom sheet for [target]: the app name as title, then add to or remove from
 * favorites, rename, hide, app info and uninstall (user apps only), written through [repository]
 * and [systemActions]. Each item is only as wide as its text, left aligned; Cancel is plain, at the
 * right. Visible while [target] is not null; [onDismiss] closes it (a tap on the dimmed screen above and Back do
 * the same). [isFavorite] tells which favorite action applies. [onMove] is set only when the menu opens from a
 * favorite on home (screen 5b): Move then comes first, calls [onMove] and closes the sheet; from the app list
 * the menu has no Move. Rename swaps the items for a text field with a
 * rule and a hint under it, and Cancel and Save at the right; saving a blank name clears the custom
 * name. A failed action keeps the sheet open and shows a message instead. Nothing animates.
 */
@Composable
fun ActionSheet(
    target: AppEntry?,
    isFavorite: Boolean,
    repository: SettingsRepository,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    systemActions: AppSystemActions = rememberAppSystemActions(),
    onMove: (() -> Unit)? = null,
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
        // Screens 5 and 5b: the menu sits over the screen it came from, faded.
        dimmed = true,
    ) {
        if (target == null) return@Overlay
        val key = target.key
        val title = if (renaming) "Rename ${target.label}" else target.label
        Text(text = title, style = EInkTheme.typography.title, color = EInkTheme.colors.content)
        message?.let {
            Text(
                text = it,
                modifier = Modifier
                    .padding(vertical = EInkTheme.spacing.S)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                style = EInkTheme.typography.body,
                color = EInkTheme.colors.content,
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
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(EInkTheme.sizes.Hairline)
                    .background(EInkTheme.colors.content),
            )
            Text(
                text = RENAME_HINT,
                modifier = Modifier.padding(top = EInkTheme.spacing.S),
                style = EInkTheme.typography.body,
                color = EInkTheme.colors.secondaryContent,
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = EInkTheme.spacing.S),
                horizontalArrangement = Arrangement.spacedBy(EInkTheme.spacing.S, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextAction("Cancel", onClick = { renaming = false })
                TextAction("Save", onClick = {
                    write(key) {
                        repository.setCustomLabel(key, text.trim())
                        null
                    }
                }, style = TextActionStyle.Main)
            }
        } else {
            // Items render in list order.
            val items = buildList {
                if (isFavorite && onMove != null) {
                    add(SheetItem("Move") {
                        onMove()
                        onDismiss()
                    })
                }
                if (isFavorite) {
                    add(SheetItem("Remove from favorites") {
                        write(key) {
                            repository.removeFavorite(key)
                            null
                        }
                    })
                } else {
                    add(SheetItem("Add to favorites") {
                        write(key) {
                            when (repository.addFavorite(key)) {
                                AddFavoriteResult.ADDED, AddFavoriteResult.ALREADY_FAVORITE -> null
                                AddFavoriteResult.LIMIT_REACHED ->
                                    "Favorites are full (${SettingsRepository.MAX_FAVORITES}). Remove one first."
                                AddFavoriteResult.HIDDEN -> "Hidden apps cannot be favorites."
                            }
                        }
                    })
                }
                add(SheetItem("Rename") {
                    message = null
                    renaming = true
                })
                add(SheetItem("Hide") {
                    write(key) {
                        repository.setHidden(key, true)
                        null
                    }
                })
                add(SheetItem("App info") {
                    if (systemActions.openAppInfo(key)) onDismiss() else message = "Could not open app info."
                })
                if (!target.isSystemApp) {
                    add(SheetItem("Uninstall") {
                        if (systemActions.uninstall(key)) onDismiss() else message = "Could not start uninstall."
                    })
                }
            }
            items.forEach { ActionRow(it.label, it.onClick) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextAction("Cancel", onDismiss)
            }
        }
    }
}

private class SheetItem(val label: String, val onClick: () -> Unit)

@Composable
private fun ActionRow(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .heightIn(min = EInkTheme.sizes.MinTouchTarget)
            .widthIn(min = EInkTheme.sizes.MinTouchTarget)
            .noMotionClickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(text = text, style = EInkTheme.typography.appRow, color = EInkTheme.colors.content)
    }
}
