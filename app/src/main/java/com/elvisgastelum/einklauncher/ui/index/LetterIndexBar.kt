package com.elvisgastelum.einklauncher.ui.index

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.elvisgastelum.einklauncher.R
import com.elvisgastelum.einklauncher.domain.index.LetterIndex
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/**
 * Design 03 (screens.html `.az`): an 11.5 px letter sits on a 15.5 px line with 1 px to the next, so the pitch is
 * 16.5 / 11.5 of the letter's size and follows it at every text size.
 */
private const val PITCH_PER_LETTER_SIZE = (15.5f + 1f) / 11.5f

/** Design 03 (`.az b`): the current letter is 16 px against the others' 11.5 px. */
private const val CURRENT_PER_LETTER_SIZE = 16f / 11.5f

/**
 * Vertical letter index for the right edge, drawn as design 03 draws it: a tight column of small bold letters
 * ([EInkTheme.typography] `label`, 16 Bold at M), one slot per entry of [letters] on the design's pitch (about 23 dp
 * at M), with [currentLetter] in Black and larger (about 22 sp at M; it never changes the spacing). The column starts
 * at the top; with [firstRowHeight], the height of the list's first row, the first letter is centred on that row.
 * When the column does not fit the height, the slots shrink to share it and the letters shrink with them.
 *
 * Tapping or sliding over a slot calls [onLetterSelected] letter by letter; the gap above the first letter counts as
 * the first letter. Every touch on the column is consumed, so a parent `launcherGestures` neither pages nor swipes
 * while the finger is on the index; the space below the column is left to the parent. The column keeps a 48 dp wide
 * touch target at the end edge, so it reaches past Android's Back gesture zone (about 30 dp on the HiBreak), and
 * the letters are centred one side margin (16 dp, the line the page dots end on) in from that edge, inside the
 * margin as the design draws them. It adds no insets of its own: the app shell keeps it inside the safe area.
 */
@Composable
fun LetterIndexBar(
    letters: List<Char>,
    currentLetter: Char?,
    onLetterSelected: (Char) -> Unit,
    modifier: Modifier = Modifier,
    firstRowHeight: Dp = 0.dp,
) {
    if (letters.isEmpty()) return
    val currentLetters by rememberUpdatedState(letters)
    val currentSelected by rememberUpdatedState(onLetterSelected)
    val style = EInkTheme.typography.label
    val pitch = style.fontSize * PITCH_PER_LETTER_SIZE
    val currentSize = style.fontSize * CURRENT_PER_LETTER_SIZE
    val centreInset = EInkTheme.sizes.Margin
    val density = LocalDensity.current
    BoxWithConstraints(modifier.width(EInkTheme.sizes.MinTouchTarget)) {
        val count = letters.size
        val line = with(density) { pitch.toDp() }
        val firstRowGap = ((firstRowHeight - line) / 2).coerceAtLeast(0.dp)
        val fits = !constraints.hasBoundedHeight || firstRowGap + line * count <= maxHeight
        val top = if (fits) firstRowGap else 0.dp
        val slot = if (fits) line else maxHeight / count
        // 1 while the column fits; below 1 when the slots shrink to share the height.
        val scale = (slot / line).coerceAtMost(1f)
        val topPx = with(density) { top.toPx() }
        val currentTop by rememberUpdatedState(topPx)
        Column(
            Modifier
                .fillMaxWidth()
                .pointerInput(letters) {
                    fun slotAt(y: Float): Int {
                        val column = size.height - currentTop
                        return LetterIndex.slotAt(y - currentTop, column, currentLetters.size)
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        var index = slotAt(down.position.y)
                        currentSelected(currentLetters[index])
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            change.consume()
                            val next = slotAt(change.position.y)
                            if (next != index) {
                                index = next
                                currentSelected(currentLetters[index])
                            }
                        }
                    }
                }
                .padding(top = top)
                .height(slot * count),
        ) {
            letters.forEach { letter ->
                val isCurrent = letter == currentLetter
                val fontSize = (if (isCurrent) currentSize else style.fontSize) * scale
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
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    // A box at least twice the inset wide at the end edge centres each letter on the design's line; a
                    // letter wider than that (the current one at the largest sizes) widens it and ends at the edge
                    // instead of past it. The text keeps the font's own height, centred on the slot: the current
                    // letter's box is a little taller than its slot (font padding above and below), and it is never
                    // clipped.
                    Box(Modifier.widthIn(min = centreInset * 2), contentAlignment = Alignment.Center) {
                        Text(
                            text = letter.toString(),
                            modifier = Modifier.wrapContentHeight(unbounded = true),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Visible,
                            color = EInkTheme.colors.content,
                            style = style.copy(
                                fontSize = fontSize,
                                lineHeight = fontSize,
                                fontWeight = if (isCurrent) FontWeight.Black else FontWeight.Bold,
                                letterSpacing = 0.sp,
                            ),
                        )
                    }
                }
            }
        }
    }
}
