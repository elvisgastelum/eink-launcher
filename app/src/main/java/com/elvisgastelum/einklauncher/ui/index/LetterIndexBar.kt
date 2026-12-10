package com.elvisgastelum.einklauncher.ui.index

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.elvisgastelum.einklauncher.R
import com.elvisgastelum.einklauncher.domain.index.LetterIndex
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/**
 * Vertical letter index for the right edge: one slot per entry of [letters], sharing the height. Tapping or sliding over
 * a slot calls [onLetterSelected] letter by letter. [currentLetter] is drawn larger and bold. Every touch on the strip is
 * consumed, so a parent `launcherGestures` neither pages nor swipes while the finger is on the index.
 */
@Composable
fun LetterIndexBar(
    letters: List<Char>,
    currentLetter: Char?,
    onLetterSelected: (Char) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (letters.isEmpty()) return
    val currentLetters by rememberUpdatedState(letters)
    val currentSelected by rememberUpdatedState(onLetterSelected)
    BoxWithConstraints(
        modifier
            .windowInsetsPadding(WindowInsets.systemGestures.only(WindowInsetsSides.Vertical + WindowInsetsSides.End))
            .width(EInkTheme.sizes.MinTouchTarget)
            .fillMaxHeight()
            .pointerInput(letters) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val count = currentLetters.size
                    var slot = LetterIndex.slotAt(down.position.y, size.height.toFloat(), count)
                    currentSelected(currentLetters[slot])
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        change.consume()
                        val next = LetterIndex.slotAt(change.position.y, size.height.toFloat(), count)
                        if (next != slot) {
                            slot = next
                            currentSelected(currentLetters[slot])
                        }
                    }
                }
            },
    ) {
        val slotHeight = maxHeight / letters.size
        val density = LocalDensity.current
        val slotPx = with(density) { slotHeight.toPx() }
        Column(Modifier.fillMaxHeight()) {
            letters.forEach { letter ->
                val isCurrent = letter == currentLetter
                val fontSize = if (isCurrent) {
                    minOf(EInkTheme.typography.appRow.fontSize, with(density) { (slotPx * 0.9f).toSp() })
                } else {
                    minOf(EInkTheme.typography.label.fontSize, with(density) { (slotPx * 0.6f).toSp() })
                }
                val description = stringResource(R.string.letter_index_jump, letter.toString())
                Box(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .semantics(mergeDescendants = true) {
                            contentDescription = description
                            role = Role.Button
                            onClick {
                                currentSelected(letter)
                                true
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = letter.toString(),
                        maxLines = 1,
                        softWrap = false,
                        color = EInkTheme.colors.content,
                        style = EInkTheme.typography.label.copy(
                            fontSize = fontSize,
                            lineHeight = fontSize,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                            letterSpacing = 0.sp,
                        ),
                    )
                }
            }
        }
    }
}

private fun minOf(a: TextUnit, b: TextUnit): TextUnit = if (a.value <= b.value) a else b

