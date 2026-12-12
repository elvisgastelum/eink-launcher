package com.elvisgastelum.einklauncher.ui.tasks.shopping

import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.ui.components.PopUpState
import com.elvisgastelum.einklauncher.ui.tasks.TaskMenuItem

/**
 * Shopping's entries of the project's ⋯ menu, between Change type and Delete: Clear checked (only while
 * [checkedCount] items are ticked; it asks first, then calls [onClear]) and Aisles (opens the Aisles page of [pages]).
 */
internal fun PopUpState.shoppingProjectMenuItems(
    pages: ShoppingPagesState,
    checkedCount: Int,
    onClear: () -> Unit,
): List<TaskMenuItem> = buildList {
    if (checkedCount > 0) add(TaskMenuItem("Clear checked") { showClearChecked(checkedCount, onClear) })
    add(TaskMenuItem("Aisles", pages::openAisles))
}

/**
 * Shopping's entries of an item's long-press menu, between Edit and Delete: Amount and Aisle open their pages, after
 * [onOpen] (the route keeps the item's page to come back to).
 */
internal fun shoppingItemMenuItems(pages: ShoppingPagesState, task: Task, onOpen: () -> Unit = {}): List<TaskMenuItem> =
    listOf(
        TaskMenuItem("Amount") {
            onOpen()
            pages.openItemAmount(task.id, task.amount)
        },
        TaskMenuItem("Aisle") {
            onOpen()
            pages.openItemAisle(task.id)
        },
    )
