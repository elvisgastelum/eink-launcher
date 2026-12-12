package com.elvisgastelum.einklauncher.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.testTag
import com.elvisgastelum.einklauncher.ui.nomotion.imeFinalAndNavigationBarsPadding
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/**
 * In-layout replacement for platform dialogs and sheets. Place it as the last child of a screen Box.
 * It appears and disappears in a single frame: no scrim fade and no slide.
 *
 * Callers should pass a localized [dismissLabel] for the scrim's accessibility click action, and hide
 * the screen content beneath the overlay from accessibility (for example with
 * `Modifier.clearAndSetSemantics {}` on it) while the overlay is visible.
 *
 * The scrim is the solid background colour, hiding the screen beneath; with [dimmed] it is the pop-up veil instead:
 * the background colour at 55 %, so the screen beneath shows through faded (as screen C shows), hidden from
 * accessibility as behind a pop-up frame (Back and the caller's Cancel are the accessible ways out; [dismissLabel] is
 * then unused) and tagged [POP_UP_VEIL_TAG]. A tap on it still calls [onDismissRequest].
 */
@Composable
fun Overlay(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    dismissLabel: String? = null,
    dimmed: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!visible) return
    BackHandler(enabled = visible, onBack = onDismissRequest)
    val colors = EInkTheme.colors
    Box(modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .then(if (dimmed) Modifier.clearAndSetSemantics { testTag = POP_UP_VEIL_TAG } else Modifier)
                .background(if (dimmed) colors.background.copy(alpha = VEIL_ALPHA) else colors.background)
                .noMotionClickable(onClickLabel = dismissLabel, onClick = onDismissRequest),
        )
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(colors.background)
                .pointerInput(Unit) {}
                .imeFinalAndNavigationBarsPadding(),
        ) {
            // Screen 5's heavy top rule: as heavy as a pop-up's border.
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(HeavyLine)
                    .background(colors.content),
            )
            Column(Modifier.fillMaxWidth().padding(horizontal = EInkTheme.sizes.Margin, vertical = EInkTheme.spacing.M)) {
                content()
            }
        }
    }
}
