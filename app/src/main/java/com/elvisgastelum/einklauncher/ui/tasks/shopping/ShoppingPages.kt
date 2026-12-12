package com.elvisgastelum.einklauncher.ui.tasks.shopping

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.shopping.ShoppingRules
import com.elvisgastelum.einklauncher.ui.components.HeavyLine
import com.elvisgastelum.einklauncher.ui.components.LocalPopUps
import com.elvisgastelum.einklauncher.ui.components.NoMotionTextField
import com.elvisgastelum.einklauncher.ui.components.TextAction
import com.elvisgastelum.einklauncher.ui.components.TextActionStyle
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.paging.PagedScreen
import com.elvisgastelum.einklauncher.ui.paging.PagedTextEndInset
import com.elvisgastelum.einklauncher.ui.paging.pagedText
import com.elvisgastelum.einklauncher.ui.tasks.ProjectPage
import com.elvisgastelum.einklauncher.ui.tasks.SectionLabel
import com.elvisgastelum.einklauncher.ui.tasks.TaskMenuItem
import com.elvisgastelum.einklauncher.ui.tasks.TasksTitleRow
import com.elvisgastelum.einklauncher.ui.tasks.showConfirmation
import com.elvisgastelum.einklauncher.ui.tasks.showTaskMenu
import com.elvisgastelum.einklauncher.ui.tasks.taskPages
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** Test tag of the amount field of the Amount page. */
internal const val SHOPPING_AMOUNT_FIELD_TAG = "amountField"

/** Test tag of the column of the Aisles, Aisle and Amount pages. */
internal const val SHOPPING_PAGE_TAG = "shoppingPage"

/** The Shopping pages, which menus open full screen. */
internal enum class ShoppingPage { NONE, AISLES, NEW_AISLE, RENAME_AISLE, ITEM_AISLE, ITEM_AMOUNT }

/**
 * Which Shopping page is open and what it holds, kept by the route so it survives a rotation: the [page], the item the
 * item pages are about, the aisle name being typed, the aisle being renamed and the amount text.
 */
@Stable
internal class ShoppingPagesState(
    private val pageState: MutableIntState,
    private val itemState: MutableState<Long?>,
    private val nameState: MutableState<String>,
    private val renamingState: MutableState<String>,
    private val amountState: MutableState<String>,
    private val aislesPageState: MutableIntState,
) {
    val page: ShoppingPage get() = ShoppingPage.entries[pageState.intValue]
    val isOpen: Boolean get() = page != ShoppingPage.NONE

    /** The item the Aisle and Amount pages are about. */
    val itemId: Long? get() = itemState.value

    /** The aisle name typed on the New aisle and Rename aisle pages. */
    var name: String
        get() = nameState.value
        set(value) { nameState.value = value }

    /** The aisle the Rename aisle page renames. */
    val renaming: String get() = renamingState.value

    /** The amount typed on the Amount page. */
    var amount: String
        get() = amountState.value
        set(value) { amountState.value = value }

    private fun open(next: ShoppingPage) {
        pageState.intValue = next.ordinal
    }

    /** The page of the Aisles list shown, kept while New aisle or Rename aisle is open. */
    var aislesPage: Int
        get() = aislesPageState.intValue
        set(value) { aislesPageState.intValue = value }

    fun openAisles() {
        aislesPage = 0
        open(ShoppingPage.AISLES)
    }

    fun openNewAisle() {
        name = ""
        open(ShoppingPage.NEW_AISLE)
    }

    fun openRenameAisle(aisle: String) {
        renamingState.value = aisle
        name = aisle
        open(ShoppingPage.RENAME_AISLE)
    }

    fun openItemAisle(id: Long) {
        itemState.value = id
        open(ShoppingPage.ITEM_AISLE)
    }

    /** Opens the Amount page of item [id], with its [current] amount in the field. */
    fun openItemAmount(id: Long, current: Int?) {
        itemState.value = id
        amount = current?.toString().orEmpty()
        open(ShoppingPage.ITEM_AMOUNT)
    }

    /** One step back: the aisle pages return to the Aisles page, every other page closes. */
    fun back() {
        when (page) {
            ShoppingPage.NEW_AISLE, ShoppingPage.RENAME_AISLE -> open(ShoppingPage.AISLES)
            else -> close()
        }
    }

    fun close() = open(ShoppingPage.NONE)
}

/** The [ShoppingPagesState] of a route; every field survives a rotation. */
@Composable
internal fun rememberShoppingPages(): ShoppingPagesState {
    val page = rememberSaveable { mutableIntStateOf(ShoppingPage.NONE.ordinal) }
    val item = rememberSaveable { mutableStateOf<Long?>(null) }
    val name = rememberSaveable { mutableStateOf("") }
    val renaming = rememberSaveable { mutableStateOf("") }
    val amount = rememberSaveable { mutableStateOf("") }
    val aislesPage = rememberSaveable { mutableIntStateOf(0) }
    return remember { ShoppingPagesState(page, item, name, renaming, amount, aislesPage) }
}

/**
 * The open Shopping page of [state], full screen, for [project] (its aisles) and its [items]. The route does the
 * writing in the callbacks: [onAddAisle], [onRenameAisle], [onMoveAisle] (by -1 or +1), [onDeleteAisle], [onSetAisle]
 * and [onSetAmount] (null clears). An Aisle or Amount page whose item is gone closes itself.
 *
 * Aisles lists the aisles in pages; a tap on one opens its menu (Rename, Move up, Move down, Delete). "Add aisle" opens
 * New aisle, Rename opens Rename aisle, both [ProjectPage]s. Aisle picks the aisle of one item (or none), Amount types
 * its amount (digits, at most three; blank clears it).
 */
@Composable
internal fun ShoppingPages(
    state: ShoppingPagesState,
    project: Project,
    items: List<Task>,
    onAddAisle: (String) -> Unit,
    onRenameAisle: (old: String, new: String) -> Unit,
    onMoveAisle: (String, Int) -> Unit,
    onDeleteAisle: (String) -> Unit,
    onSetAisle: (itemId: Long, aisle: String?) -> Unit,
    onSetAmount: (itemId: Long, amount: Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val aisles = ShoppingRules.aisles(project)
    val item = state.itemId?.let { id -> items.firstOrNull { it.id == id } }
    val itemPage = state.page == ShoppingPage.ITEM_AISLE || state.page == ShoppingPage.ITEM_AMOUNT
    LaunchedEffect(itemPage, item == null) { if (itemPage && item == null) state.close() }
    when (state.page) {
        ShoppingPage.NONE -> Unit
        ShoppingPage.AISLES -> AislesPage(state, aisles, onMoveAisle, onDeleteAisle, modifier)
        ShoppingPage.NEW_AISLE -> ProjectPage(
            title = "New aisle",
            name = state.name,
            onNameChange = { state.name = it },
            type = null,
            onTypeChange = {},
            actionLabel = "Add",
            onSubmit = {
                if (state.name.isNotBlank() && !ShoppingRules.aisleTaken(aisles, state.name)) {
                    onAddAisle(state.name)
                    state.back()
                }
            },
            onBack = state::back,
            modifier = modifier,
            // A name already listed, case ignored, would add nothing.
            actionEnabled = !ShoppingRules.aisleTaken(aisles, state.name),
        )
        ShoppingPage.RENAME_AISLE -> ProjectPage(
            title = "Rename aisle",
            name = state.name,
            onNameChange = { state.name = it },
            type = null,
            onTypeChange = {},
            actionLabel = "Save",
            onSubmit = {
                if (state.name.isNotBlank() && !ShoppingRules.aisleTaken(aisles, state.name, except = state.renaming)) {
                    onRenameAisle(state.renaming, state.name)
                    state.back()
                }
            },
            onBack = state::back,
            modifier = modifier,
            // Another aisle's name would rename nothing; the aisle's own name in another case is a rename.
            actionEnabled = !ShoppingRules.aisleTaken(aisles, state.name, except = state.renaming),
        )
        ShoppingPage.ITEM_AISLE -> if (item != null) {
            ItemAislePage(state, item, aisles, onSetAisle, modifier)
        }
        ShoppingPage.ITEM_AMOUNT -> if (item != null) {
            ItemAmountPage(state, item, onSetAmount, modifier)
        }
    }
}

@Composable
private fun AislesPage(
    state: ShoppingPagesState,
    aisles: List<String>,
    onMove: (String, Int) -> Unit,
    onDelete: (String) -> Unit,
    modifier: Modifier,
) {
    val popUps = LocalPopUps.current
    PageColumn(modifier) {
        TasksTitleRow("Aisles", "Back", onAction = state::back)
        PagedRows(
            count = aisles.size,
            page = state.aislesPage,
            onPageChange = { state.aislesPage = it },
            modifier = Modifier.weight(1f),
            empty = {
                Text("No aisles.", style = EInkTheme.typography.body, color = EInkTheme.colors.content)
            },
        ) { index ->
            val aisle = aisles[index]
            AisleRow(aisle, role = Role.Button, selected = null) {
                popUps.showTaskMenu(
                    title = aisle,
                    items = buildList {
                        add(TaskMenuItem("Rename") { state.openRenameAisle(aisle) })
                        if (index > 0) add(TaskMenuItem("Move up") { onMove(aisle, -1) })
                        if (index < aisles.lastIndex) add(TaskMenuItem("Move down") { onMove(aisle, 1) })
                        add(
                            TaskMenuItem("Delete") {
                                popUps.showConfirmation(
                                    question = "Delete this aisle?",
                                    message = "\"$aisle\" leaves the list. Its items stay, under Other.",
                                    action = "Delete",
                                    onConfirm = { onDelete(aisle) },
                                )
                            },
                        )
                    },
                )
            }
        }
        Box(Modifier.fillMaxWidth().padding(top = EInkTheme.spacing.S), contentAlignment = Alignment.Center) {
            TextAction("Add aisle", onClick = state::openNewAisle, style = TextActionStyle.Main)
        }
    }
}

@Composable
private fun ItemAislePage(
    state: ShoppingPagesState,
    item: Task,
    aisles: List<String>,
    onSetAisle: (Long, String?) -> Unit,
    modifier: Modifier,
) {
    // "No aisle" first, then every aisle; the item's own, whatever its case, is the picked one. An aisle no longer
    // listed shows as "No aisle", and the item keeps its name until another is picked.
    val choices: List<String?> = listOf<String?>(null) + aisles
    val own = aisles.firstOrNull { it.equals(item.aisle, ignoreCase = true) }
    PageColumn(modifier) {
        TasksTitleRow("Aisle", "Back", onAction = state::back)
        ItemLine(item)
        var page by rememberSaveable { mutableIntStateOf(0) }
        PagedRows(choices.size, page, { page = it }, Modifier.weight(1f), empty = {}) { index ->
            val choice = choices[index]
            val picked = choice == own
            AisleRow(choice ?: "No aisle", role = Role.RadioButton, selected = picked) {
                onSetAisle(item.id, choice)
                state.close()
            }
        }
    }
}

@Composable
private fun ItemAmountPage(
    state: ShoppingPagesState,
    item: Task,
    onSetAmount: (Long, Int?) -> Unit,
    modifier: Modifier,
) {
    val focusManager = LocalFocusManager.current
    PageColumn(modifier) {
        TasksTitleRow("Amount", "Back", onAction = state::back)
        ItemLine(item)
        SectionLabel("Amount")
        NoMotionTextField(
            value = state.amount,
            onValueChange = { state.amount = it.filter(Char::isDigit).take(MAX_AMOUNT_DIGITS) },
            modifier = Modifier
                .padding(horizontal = EInkTheme.sizes.Margin)
                .fillMaxWidth()
                .testTag(SHOPPING_AMOUNT_FIELD_TAG),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus(force = true) }),
        )
        Box(Modifier.weight(1f))
        Box(Modifier.fillMaxWidth().padding(top = EInkTheme.spacing.S), contentAlignment = Alignment.Center) {
            TextAction(
                text = "Save",
                onClick = {
                    onSetAmount(item.id, state.amount.toIntOrNull())
                    state.close()
                },
                style = TextActionStyle.Main,
            )
        }
    }
}

/** An amount has at most three digits (999). */
private const val MAX_AMOUNT_DIGITS = 3

@Composable
private fun PageColumn(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    val space = EInkTheme.sizes.Margin
    Column(modifier.fillMaxSize().testTag(SHOPPING_PAGE_TAG).padding(top = space, bottom = space)) { content() }
}

/** The item's text on a line under a page's title: the value style, at most two lines. */
@Composable
private fun ItemLine(item: Task) {
    Text(
        text = item.text,
        style = EInkTheme.typography.value,
        color = EInkTheme.colors.content,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = EInkTheme.sizes.Margin, vertical = EInkTheme.spacing.XS),
    )
}

/**
 * [count] rows of one height ([EInkTheme.spacing]'s MenuRow) in pages, as many to a page as the area holds, with the
 * page dots; [page] is the one shown (the caller keeps it, [onPageChange] turns it) and [row] draws the row at an
 * index. With no rows [empty] is centred.
 */
@Composable
private fun PagedRows(
    count: Int,
    page: Int,
    onPageChange: (Int) -> Unit,
    modifier: Modifier,
    empty: @Composable () -> Unit,
    row: @Composable (Int) -> Unit,
) {
    val rowPx = with(LocalDensity.current) { EInkTheme.spacing.MenuRow.roundToPx() }
    var area by remember { mutableStateOf(IntSize.Zero) }
    val pages = taskPages(List(count) { rowPx }, area.height)
    PagedScreen(pages.size, page, onPageChange, modifier.padding(start = EInkTheme.sizes.Margin)) { shown ->
        Box(
            Modifier
                .fillMaxSize()
                .clipToBounds()
                .padding(end = EInkTheme.sizes.Margin)
                .pagedText()
                .onSizeChanged { area = it },
        ) {
            if (count == 0) {
                Column(
                    Modifier.fillMaxSize().padding(start = PagedTextEndInset),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) { empty() }
            } else {
                Column { pages.getOrNull(shown).orEmpty().forEach { row(it) } }
            }
        }
    }
}

/**
 * One aisle: a one-line row exactly a menu row high. With [selected] set it is a radio row, the picked one underlined;
 * the underline's room is kept on every row, so the picked one does not shift the others.
 */
@Composable
private fun AisleRow(label: String, role: Role, selected: Boolean?, onClick: () -> Unit) {
    val color = EInkTheme.colors.content
    val gap = EInkTheme.spacing.XS
    Row(
        Modifier
            .fillMaxWidth()
            .height(EInkTheme.spacing.MenuRow)
            .noMotionClickable(role = role, onClick = onClick)
            .semantics { if (selected != null) this.selected = selected },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = EInkTheme.typography.appRow,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f, fill = false)
                .drawBehind {
                    if (selected == true) {
                        val bar = HeavyLine.toPx()
                        drawRect(color, topLeft = Offset(0f, size.height - bar), size = Size(size.width, bar))
                    }
                }
                .padding(bottom = gap + HeavyLine),
        )
    }
}
