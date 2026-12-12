package com.elvisgastelum.einklauncher.ui.tasks.shopping

import com.elvisgastelum.einklauncher.domain.tasks.shopping.BoughtItem
import com.elvisgastelum.einklauncher.domain.tasks.shopping.ShoppingSection
import com.elvisgastelum.einklauncher.ui.components.PopUpState
import com.elvisgastelum.einklauncher.ui.tasks.showConfirmation

/** The amount at a row's end: "×2" (U+00D7), or null without an amount. */
internal fun amountLabel(amount: Int?): String? = amount?.let { "×$it" }

/**
 * A suggestion under the add field: "Milk ×2 · Dairy", "Milk · Dairy", "Milk ×2" or "Milk". The aisle shows only while
 * it is one of [aisles] (case ignored); the item keeps it either way.
 */
internal fun suggestionLabel(item: BoughtItem, aisles: List<String>): String {
    val aisle = item.aisle?.takeIf { name -> aisles.any { it.equals(name, ignoreCase = true) } }
    return listOfNotNull(listOfNotNull(item.text, amountLabel(item.amount)).joinToString(" "), aisle).joinToString(" · ")
}

/**
 * The heading of each of [sections], by the id of its first item: the aisle's name, "In the cart" for the cart, and
 * "Other" for the items with no aisle only when an aisle section comes before them (alone, they need no heading).
 */
internal fun shoppingHeadings(sections: List<ShoppingSection>): Map<Long, String> = buildMap {
    sections.forEachIndexed { index, section ->
        val first = section.items.firstOrNull() ?: return@forEachIndexed
        val heading = when {
            section.inCart -> "In the cart"
            section.aisle != null -> section.aisle
            index > 0 -> "Other"
            else -> null
        }
        if (heading != null) put(first.id, heading)
    }
}

/** The question of the Clear checked confirmation: "Clear 1 checked item?" or "Clear 3 checked items?". */
internal fun clearCheckedQuestion(count: Int): String =
    if (count == 1) "Clear 1 checked item?" else "Clear $count checked items?"

/** The message under the Clear checked question. */
internal fun clearCheckedMessage(count: Int): String =
    if (count == 1) {
        "It leaves the list and comes back as a suggestion."
    } else {
        "They leave the list and come back as suggestions."
    }

/** Asks before the [count] ticked items leave the list; [onClear] runs only after Clear. */
internal fun PopUpState.showClearChecked(count: Int, onClear: () -> Unit) = showConfirmation(
    question = clearCheckedQuestion(count),
    message = clearCheckedMessage(count),
    action = "Clear",
    onConfirm = onClear,
)
