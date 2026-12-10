package com.elvisgastelum.einklauncher.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.theme.EInkSizes
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** Shared text action: the label in uppercase with the tracked bold action role, solid content colour, at least [EInkSizes.MinTouchTarget] in both directions, no ripple or animation. */
@Composable
fun TextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        Modifier
            .sizeIn(
                minWidth = EInkTheme.sizes.MinTouchTarget,
                minHeight = EInkTheme.sizes.MinTouchTarget,
            )
            .then(modifier)
            .sizeIn(
                minWidth = EInkTheme.sizes.MinTouchTarget,
                minHeight = EInkTheme.sizes.MinTouchTarget,
            )
            .noMotionClickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = EInkTheme.spacing.S),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text.uppercase(),
            style = EInkTheme.typography.action,
            color = EInkTheme.colors.content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            // Visible text is uppercase; expose the original casing to TalkBack.
            modifier = Modifier.clearAndSetSemantics { this.text = AnnotatedString(text) },
        )
    }
}
