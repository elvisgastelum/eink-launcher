package com.elvisgastelum.einklauncher.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.theme.EInkSizes
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/**
 * Shared outlined round button: a circle drawn with a [EInkSizes.Hairline] solid outline, no fill, no ripple or animation, at least [EInkSizes.MinTouchTarget] across
 * even when the caller's [modifier] asks for less. [content] is decorative; [contentDescription] is what is announced.
 */
@Composable
fun RoundButton(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = EInkTheme.sizes.MinTouchTarget,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val minTarget = EInkTheme.sizes.MinTouchTarget
    Box(
        Modifier
            .sizeIn(minWidth = minTarget, minHeight = minTarget)
            .then(modifier)
            .size(size.coerceAtLeast(minTarget))
            .semantics { this.contentDescription = contentDescription }
            .noMotionClickable(
                role = Role.Button,
                onLongClickLabel = onLongClickLabel,
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .border(EInkTheme.sizes.Hairline, EInkTheme.colors.content, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
            CompositionLocalProvider(LocalContentColor provides EInkTheme.colors.content) {
                content()
            }
        }
    }
}
