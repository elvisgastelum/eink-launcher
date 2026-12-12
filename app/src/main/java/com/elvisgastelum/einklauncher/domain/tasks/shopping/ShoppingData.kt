package com.elvisgastelum.einklauncher.domain.tasks.shopping

/**
 * What a Shopping project stores besides its items, inside its own project entry, so deleting the project deletes it in
 * the same edit and changing the type keeps it. [aisles] is the aisle list in walking order, null until it is first
 * edited (it then reads as [DEFAULT_AISLES]). [history] holds the items cleared from the cart, newest first and one per
 * name (case ignored), at most [MAX_HISTORY]: what suggestions remember once the items themselves are gone.
 */
data class ShoppingData(
    val aisles: List<String>? = null,
    val history: List<BoughtItem> = emptyList(),
) {
    companion object {
        /** The aisles a Shopping project starts with. */
        val DEFAULT_AISLES = listOf("Produce", "Dairy", "Bakery", "Meat & fish", "Frozen", "Pantry", "Drinks", "Household")

        /** The most items [history] keeps; the oldest go first. */
        const val MAX_HISTORY = 100

        /** The largest amount an item takes. */
        const val MAX_AMOUNT = 999
    }
}

/** An item bought before: its [text] with the [amount] and [aisle] it had last, which a suggestion offers again. */
data class BoughtItem(
    val text: String,
    val amount: Int? = null,
    val aisle: String? = null,
)
