package com.elvisgastelum.einklauncher.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** Test tag of a pop-up: the bordered box of a framed pop-up, or the whole screen a [PopUpSheet] covers. */
const val POP_UP_TAG = "pop_up"

/** Test tag of the veil behind a pop-up, which covers the whole screen. */
const val POP_UP_VEIL_TAG = "pop_up_veil"

/** The most options a choice pop-up lists; longer lists open as a page. */
const val MAX_POP_UP_CHOICES = 6

/** The design's heavy line: the pop-up's border, the sheet's top rule and the underline under the current choice. */
internal val HeavyLine = 4.dp

/** How much of the background colour the veil behind a pop-up or a dimmed [Overlay] lays over the screen. */
internal const val VEIL_ALPHA = 0.55f

/**
 * The one pop-up drawn over the whole screen by [PopUpHost]; showing another replaces it. Screens open pop-ups
 * through [LocalPopUps], so the pop-up is never confined to a padded screen.
 */
@Stable
class PopUpState {
    private var content by mutableStateOf<(@Composable () -> Unit)?>(null)

    /** Whether a pop-up is showing. */
    val isVisible: Boolean get() = content != null

    /**
     * Shows a choice pop-up titled [title] (drawn uppercase) listing [options], 1 to [MAX_POP_UP_CHOICES] short labels,
     * with the option at [current] underlined (null underlines none). Tapping an option closes the pop-up, then calls
     * [onChoose] with its index. Cancel, Back or a tap on the veil closes it without calling [onChoose].
     */
    fun showChoice(title: String, options: List<String>, current: Int?, onChoose: (Int) -> Unit) =
        showChoice(title, options, current, greyed = emptySet(), onChoose = onChoose)

    /**
     * As the other [showChoice], with the options whose index is in [greyed] drawn in grey (as Low is in the Priority
     * pop-up, screen C4). Greyed options stay choosable.
     */
    fun showChoice(title: String, options: List<String>, current: Int?, greyed: Set<Int>, onChoose: (Int) -> Unit) {
        require(options.size in 1..MAX_POP_UP_CHOICES) {
            "A choice pop-up lists 1 to $MAX_POP_UP_CHOICES options, not ${options.size}"
        }
        require(current == null || current in options.indices) {
            "current $current is not an index of the ${options.size} options"
        }
        require(greyed.all { it in options.indices }) {
            "greyed $greyed are not all indices of the ${options.size} options"
        }
        content = {
            ChoicePopUp(title, options, current, greyed, onChoose = { dismiss(); onChoose(it) }, onCancel = ::dismiss)
        }
    }

    /**
     * Shows [content] inside the shared [PopUpFrame], replacing any pop-up already shown. Back or a tap on the veil
     * closes it; the caller closes it with [dismiss] from its own buttons (for example a main action and a plain
     * Cancel).
     */
    fun show(content: @Composable ColumnScope.() -> Unit) {
        this.content = { PopUpFrame(onDismiss = ::dismiss, content = content) }
    }

    /**
     * Shows [content] in a [PopUpSheet] at the bottom of the screen, replacing any pop-up already shown: the look of the
     * app menu (screen 5) over a dimmed screen, as the task menu (screen C) has. Back or a tap on the dimmed screen
     * closes it; the caller closes it with [dismiss] from its own rows and its Cancel.
     */
    fun showSheet(content: @Composable ColumnScope.() -> Unit) {
        this.content = { PopUpSheet(onDismiss = ::dismiss, content = content) }
    }

    /** Closes the pop-up, if any, without a choice. */
    fun dismiss() {
        content = null
    }

    @Composable
    internal fun Content() {
        content?.invoke()
    }
}

/** The [PopUpState] of the nearest [PopUpHost]. Reading it outside one fails, so no screen opens a pop-up nobody draws. */
val LocalPopUps = staticCompositionLocalOf<PopUpState> { error("No PopUpHost: wrap the screens in PopUpHost { }") }

/**
 * Provides [state] as [LocalPopUps] to [content] and draws its pop-up over [content]. Put it at the app shell, outside
 * the safe-area padding, so the veil covers the whole screen. While a pop-up shows, [content] is hidden from
 * accessibility and gets no taps.
 */
@Composable
fun PopUpHost(
    modifier: Modifier = Modifier,
    state: PopUpState = remember { PopUpState() },
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalPopUps provides state) {
        Box(modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().then(if (state.isVisible) Modifier.clearAndSetSemantics {} else Modifier)) {
                content()
            }
            state.Content()
        }
    }
}

/**
 * The frame every pop-up shares (screen 8): a veil of the background colour at 55 % over the whole screen, which
 * closes the pop-up through [onDismiss] when tapped, and a centred box with a heavy border holding [content]. Back
 * also calls [onDismiss]. Confirmation pop-ups reuse it with a main action and a plain Cancel. Nothing animates.
 */
@Composable
fun PopUpFrame(onDismiss: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = onDismiss)
    val colors = EInkTheme.colors
    Box(modifier.fillMaxSize()) {
        Box(
            // Hidden from accessibility (it has no name); the tap still closes the pop-up, Back and Cancel are the
            // accessible ways out.
            Modifier.fillMaxSize()
                .clearAndSetSemantics { testTag = POP_UP_VEIL_TAG }
                .background(colors.background.copy(alpha = VEIL_ALPHA))
                .noMotionClickable(onClickLabel = "Cancel", onClick = onDismiss),
        )
        Column(
            Modifier.align(Alignment.Center)
                .padding(horizontal = EInkTheme.sizes.PopUpMargin)
                .fillMaxWidth()
                .testTag(POP_UP_TAG)
                .background(colors.background)
                .border(HeavyLine, colors.content)
                .pointerInput(Unit) {} // taps inside the box never reach the veil
                .padding(EInkTheme.spacing.M),
            content = content,
        )
    }
}

/**
 * The sheet a pop-up can be instead of a centred box (screen C): the app menu's [Overlay] (a black rule above a panel
 * at the bottom holding [content]) over the screen dimmed as behind [PopUpFrame], whose veil is likewise hidden from
 * accessibility. A tap on the dimmed screen or Back calls [onDismiss]. Nothing animates.
 */
@Composable
fun PopUpSheet(onDismiss: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Overlay(
        visible = true,
        onDismissRequest = onDismiss,
        modifier = modifier.testTag(POP_UP_TAG),
        dimmed = true,
        content = content,
    )
}

/**
 * Screen 8: [title] in uppercase, one row per option (the [current] one underlined and selected, those in [greyed]
 * drawn in grey), and Cancel.
 */
@Composable
internal fun ChoicePopUp(
    title: String,
    options: List<String>,
    current: Int?,
    greyed: Set<Int>,
    onChoose: (Int) -> Unit,
    onCancel: () -> Unit,
) {
    val colors = EInkTheme.colors
    PopUpFrame(onDismiss = onCancel) {
        Text(
            title.uppercase(),
            style = EInkTheme.typography.sectionHeader,
            color = colors.content,
            modifier = Modifier.semantics { heading() }.padding(bottom = EInkTheme.spacing.XS),
        )
        options.forEachIndexed { index, label ->
            val selected = index == current
            val color = if (index in greyed) colors.divider else colors.content
            Box(
                Modifier.fillMaxWidth().heightIn(min = EInkTheme.sizes.MinTouchTarget)
                    .noMotionClickable(role = Role.RadioButton) { onChoose(index) }
                    .semantics { this.selected = selected },
                contentAlignment = Alignment.CenterStart,
            ) {
                // Every option keeps room for the underline, so the current one does not shift the others.
                Text(
                    label,
                    style = EInkTheme.typography.appRow,
                    color = color,
                    modifier = Modifier.underline(if (selected) color else null, EInkTheme.spacing.XS),
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextAction("Cancel", onClick = onCancel)
        }
    }
}

/** Leaves a [gap] and a [HeavyLine] bar below the text, drawing the bar in [color] (none when null). */
private fun Modifier.underline(color: Color?, gap: Dp): Modifier = drawBehind {
    if (color != null) {
        val bar = HeavyLine.toPx()
        drawRect(color, topLeft = Offset(0f, size.height - bar), size = Size(size.width, bar))
    }
}.padding(bottom = gap + HeavyLine)
