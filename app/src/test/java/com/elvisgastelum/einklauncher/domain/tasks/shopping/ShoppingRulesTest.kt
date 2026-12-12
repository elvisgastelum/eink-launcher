package com.elvisgastelum.einklauncher.domain.tasks.shopping

import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.domain.tasks.Task
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class ShoppingRulesTest {
    private val t0 = Instant.parse("2026-12-10T10:00:00Z")
    private val aisles = listOf("Produce", "Dairy", "Bakery")

    private fun item(
        id: Long,
        text: String = "item $id",
        amount: Int? = null,
        aisle: String? = null,
        done: Long? = null,
        projectId: Long = 5,
    ) = Task(
        id = id,
        text = text,
        order = id,
        doneAt = done?.let { t0.plusSeconds(it) },
        projectId = projectId,
        amount = amount,
        aisle = aisle,
    )

    private fun project(id: Long, shopping: ShoppingData? = null) =
        Project(id, "Shop $id", ProjectType.SHOPPING, id, t0, shopping = shopping)

    private fun bought(text: String, amount: Int? = null, aisle: String? = null) = BoughtItem(text, amount, aisle)

    private fun texts(tasks: List<Task>) = tasks.map { it.text }

    @Test
    fun aislesDefaultUntilEdited() {
        assertEquals(ShoppingData.DEFAULT_AISLES, ShoppingRules.aisles(project(1)))
        assertEquals(aisles, ShoppingRules.aisles(project(1, ShoppingData(aisles = aisles))))
    }

    @Test
    fun normalizeAisleTrimsAndClearsBlank() {
        assertEquals("Dairy", ShoppingRules.normalizeAisle("  Dairy "))
        assertNull(ShoppingRules.normalizeAisle("   "))
        assertNull(ShoppingRules.normalizeAisle(null))
    }

    @Test
    fun normalizeAmountKeepsOnlyOneToMax() {
        assertEquals(1, ShoppingRules.normalizeAmount(1))
        assertEquals(999, ShoppingRules.normalizeAmount(999))
        assertNull(ShoppingRules.normalizeAmount(0))
        assertNull(ShoppingRules.normalizeAmount(-2))
        assertNull(ShoppingRules.normalizeAmount(1000))
        assertNull(ShoppingRules.normalizeAmount(null))
    }

    @Test
    fun sectionsGroupTheApprovedExample() {
        val items = listOf(
            item(1, "Bananas", 6, "Produce"),
            item(2, "Spinach", aisle = "Produce"),
            item(3, "Milk", 2, "Dairy"),
            item(4, "Eggs", 12, "Dairy"),
            item(5, "Rye bread", aisle = "Bakery"),
            item(6, "Coffee", done = 1),
            item(7, "Apples", aisle = "Produce", done = 2),
        )
        val sections = ShoppingRules.sections(items, aisles)
        assertEquals(listOf("Produce", "Dairy", "Bakery", null), sections.map { it.aisle })
        assertEquals(listOf(false, false, false, true), sections.map { it.inCart })
        assertEquals(
            listOf(
                listOf("Bananas", "Spinach"),
                listOf("Milk", "Eggs"),
                listOf("Rye bread"),
                listOf("Coffee", "Apples"),
            ),
            sections.map { texts(it.items) },
        )
    }

    @Test
    fun sectionsMatchAisleIgnoringCaseUnderListedSpelling() {
        val sections = ShoppingRules.sections(listOf(item(1, "Milk", aisle = "dairy")), aisles)
        assertEquals("Dairy", sections.single().aisle)
    }

    @Test
    fun sectionsPutUnlistedAndUnsetAislesInOther() {
        val items = listOf(item(1, "Soap", aisle = "Cleaning"), item(2, "Gum"))
        val section = ShoppingRules.sections(items, aisles).single()
        assertNull(section.aisle)
        assertEquals(false, section.inCart)
        assertEquals(listOf("Soap", "Gum"), texts(section.items))
    }

    @Test
    fun sectionsPutTickedItemsInTheCartOnly() {
        val sections = ShoppingRules.sections(listOf(item(1, "Milk", aisle = "Dairy", done = 1)), aisles)
        assertEquals(1, sections.size)
        assertEquals(true, sections.single().inCart)
        assertNull(sections.single().aisle)
    }

    @Test
    fun sectionsUseManualOrderThenId() {
        val items = listOf(item(1, "a").copy(order = 5), item(2, "b").copy(order = 5), item(3, "c").copy(order = 1))
        assertEquals(listOf("c", "a", "b"), texts(ShoppingRules.sections(items, aisles).single().items))
    }

    @Test
    fun addAisleAppendsTrimmedAndIgnoresBlankOrDuplicate() {
        assertEquals(aisles + "Frozen", ShoppingRules.addAisle(aisles, " Frozen "))
        assertSame(aisles, ShoppingRules.addAisle(aisles, "  "))
        assertSame(aisles, ShoppingRules.addAisle(aisles, "dairy"))
    }

    @Test
    fun aisleTakenMatchesAListedNameIgnoringCaseExceptTheOneBeingRenamed() {
        assertTrue(ShoppingRules.aisleTaken(aisles, " dairy "))
        assertFalse(ShoppingRules.aisleTaken(aisles, "Frozen"))
        assertFalse(ShoppingRules.aisleTaken(aisles, "  "))
        assertFalse(ShoppingRules.aisleTaken(aisles, "DAIRY", except = "Dairy"))
        assertTrue(ShoppingRules.aisleTaken(aisles, "bakery", except = "Dairy"))
    }

    @Test
    fun renameAisleReplacesInPlace() {
        assertEquals(listOf("Produce", "Milk", "Bakery"), ShoppingRules.renameAisle(aisles, "Dairy", " Milk "))
        assertEquals(listOf("Produce", "DAIRY", "Bakery"), ShoppingRules.renameAisle(aisles, "Dairy", "DAIRY"))
    }

    @Test
    fun renameAisleIgnoresBlankUnknownAndTakenNames() {
        assertSame(aisles, ShoppingRules.renameAisle(aisles, "Dairy", " "))
        assertSame(aisles, ShoppingRules.renameAisle(aisles, "Frozen", "Ice"))
        assertSame(aisles, ShoppingRules.renameAisle(aisles, "Dairy", "bakery"))
    }

    @Test
    fun moveAisleSwapsWithNeighbour() {
        assertEquals(listOf("Dairy", "Produce", "Bakery"), ShoppingRules.moveAisle(aisles, "Dairy", -1))
        assertEquals(listOf("Produce", "Bakery", "Dairy"), ShoppingRules.moveAisle(aisles, "Dairy", 1))
    }

    @Test
    fun moveAisleStopsAtEndsAndUnknown() {
        assertSame(aisles, ShoppingRules.moveAisle(aisles, "Produce", -1))
        assertSame(aisles, ShoppingRules.moveAisle(aisles, "Bakery", 1))
        assertSame(aisles, ShoppingRules.moveAisle(aisles, "Frozen", 1))
    }

    @Test
    fun deleteAisleRemovesOrKeeps() {
        assertEquals(listOf("Produce", "Bakery"), ShoppingRules.deleteAisle(aisles, "dairy"))
        assertSame(aisles, ShoppingRules.deleteAisle(aisles, "Frozen"))
    }

    @Test
    fun editAislesStoresResultAndKeepsHistory() {
        val history = listOf(bought("Milk"))
        val projects = listOf(project(1), project(2, ShoppingData(history = history)))
        val result = ShoppingRules.editAisles(projects, 2) { ShoppingRules.addAisle(it, "Toys") }
        assertEquals(ShoppingData.DEFAULT_AISLES + "Toys", result[1].shopping?.aisles)
        assertEquals(history, result[1].shopping?.history)
        assertSame(projects[0], result[0])
    }

    @Test
    fun editAislesNoOpNeverStoresDefaults() {
        val projects = listOf(project(1))
        assertSame(projects, ShoppingRules.editAisles(projects, 1) { it })
        assertSame(projects, ShoppingRules.editAisles(projects, 1) { ShoppingRules.deleteAisle(it, "Nope") })
    }

    @Test
    fun editAislesUnknownProjectIsUnchanged() {
        val projects = listOf(project(1))
        assertSame(projects, ShoppingRules.editAisles(projects, 9) { it + "X" })
    }

    @Test
    fun setAmountNormalizesAndTouchesOnlyThatTask() {
        val tasks = listOf(item(1, amount = 2, aisle = "Dairy"), item(2))
        val result = ShoppingRules.setAmount(tasks, 1, 5)
        assertEquals(tasks[0].copy(amount = 5), result[0])
        assertSame(tasks[1], result[1])
        assertNull(ShoppingRules.setAmount(tasks, 1, 0)[0].amount)
        assertNull(ShoppingRules.setAmount(tasks, 1, 1000)[0].amount)
        assertNull(ShoppingRules.setAmount(tasks, 1, null)[0].amount)
    }

    @Test
    fun setAisleNormalizesAndTouchesOnlyThatTask() {
        val tasks = listOf(item(1, amount = 3), item(2, aisle = "Dairy"))
        val result = ShoppingRules.setAisle(tasks, 1, " Bakery ")
        assertEquals(tasks[0].copy(aisle = "Bakery"), result[0])
        assertSame(tasks[1], result[1])
        assertNull(ShoppingRules.setAisle(tasks, 2, "  ")[1].aisle)
        assertNull(ShoppingRules.setAisle(tasks, 2, null)[1].aisle)
    }

    @Test
    fun renameAisleOfItemsOnlyInThatProject() {
        val tasks = listOf(
            item(1, aisle = "Dairy"),
            item(2, aisle = "dairy"),
            item(3, aisle = "Bakery"),
            item(4, aisle = "Dairy", projectId = 6),
        )
        val result = ShoppingRules.renameAisleOfItems(tasks, 5, "Dairy", "Milk")
        assertEquals(listOf("Milk", "Milk", "Bakery", "Dairy"), result.map { it.aisle })
        assertSame(tasks, ShoppingRules.renameAisleOfItems(tasks, 5, "Dairy", " "))
    }

    @Test
    fun rememberPutsNewestTickedFirstAheadOfHistory() {
        val cleared = listOf(
            item(1, "Coffee", 1, "Pantry", done = 1),
            item(2, "Tea", done = 5),
            item(3, "Open one"),
        )
        val result = ShoppingRules.remember(listOf(bought("Old")), cleared)
        assertEquals(listOf(bought("Tea"), bought("Coffee", 1, "Pantry"), bought("Old")), result)
    }

    @Test
    fun rememberDedupesIgnoringCaseNewestWins() {
        val cleared = listOf(item(1, "milk", 3, "Dairy", done = 1))
        val result = ShoppingRules.remember(listOf(bought("Eggs"), bought("MILK", 1), bought("Tea")), cleared)
        assertEquals(listOf(bought("milk", 3, "Dairy"), bought("Eggs"), bought("Tea")), result)
    }

    @Test
    fun rememberCapsAtMaxHistoryDroppingOldest() {
        val history = (1..ShoppingData.MAX_HISTORY).map { bought("old $it") }
        val result = ShoppingRules.remember(history, listOf(item(1, "New", done = 1)))
        assertEquals(ShoppingData.MAX_HISTORY, result.size)
        assertEquals("New", result.first().text)
        assertEquals("old ${ShoppingData.MAX_HISTORY - 1}", result.last().text)
    }

    @Test
    fun renameAisleInHistoryChangesMatchingEntries() {
        val history = listOf(bought("Milk", 2, "Dairy"), bought("Rye", aisle = "Bakery"), bought("Tea"))
        val result = ShoppingRules.renameAisleInHistory(history, "dairy", "Milk")
        assertEquals(listOf("Milk", "Bakery", null), result.map { it.aisle })
        assertSame(history, ShoppingRules.renameAisleInHistory(history, "Dairy", " "))
    }

    @Test
    fun suggestionsMatchPrefixIgnoringCaseWithAmountAndAisle() {
        val history = listOf(bought("Milk", 2, "Dairy"))
        assertEquals(history, ShoppingRules.suggestions("mi", emptyList(), history))
        assertEquals(history, ShoppingRules.suggestions("MI", emptyList(), history))
        assertEquals(history, ShoppingRules.suggestions("  mi ", emptyList(), history))
    }

    @Test
    fun suggestionsRankPrefixBeforeLaterWord() {
        val history = listOf(bought("Rye bread"), bought("Bread rolls"), bought("Breadsticks"))
        val result = ShoppingRules.suggestions("bread", emptyList(), history)
        assertEquals(listOf("Bread rolls", "Breadsticks", "Rye bread"), result.map { it.text })
    }

    @Test
    fun suggestionsLeaveOutNamesAlreadyOpen() {
        val items = listOf(item(1, "milk"))
        assertEquals(emptyList<BoughtItem>(), ShoppingRules.suggestions("mi", items, listOf(bought("Milk"))))
    }

    @Test
    fun suggestionsPreferNewerTickedItemOverHistory() {
        val items = listOf(item(1, "Milk", 4, "Bakery", done = 1))
        val result = ShoppingRules.suggestions("mi", items, listOf(bought("milk", 2, "Dairy")))
        assertEquals(listOf(bought("Milk", 4, "Bakery")), result)
    }

    @Test
    fun suggestionsTickedBeforeHistoryNewestFirst() {
        val items = listOf(item(1, "Mint", done = 1), item(2, "Mints", done = 9))
        val result = ShoppingRules.suggestions("mi", items, listOf(bought("Milk")))
        assertEquals(listOf("Mints", "Mint", "Milk"), result.map { it.text })
    }

    @Test
    fun suggestionsBlankQueryGivesNothing() {
        assertEquals(emptyList<BoughtItem>(), ShoppingRules.suggestions("  ", emptyList(), listOf(bought("Milk"))))
    }

    @Test
    fun suggestionsAreCappedAtThreeOrLimit() {
        val history = (1..5).map { bought("Mix $it") }
        assertEquals(3, ShoppingRules.suggestions("mi", emptyList(), history).size)
        assertEquals(5, ShoppingRules.suggestions("mi", emptyList(), history, limit = 5).size)
    }

    @Test
    fun updateShoppingStartsFromEmptyDataAndTouchesOnlyThatProject() {
        val projects = listOf(project(1), project(2, ShoppingData(aisles = aisles)))
        val result = ShoppingRules.updateShopping(projects, 1) { it.copy(history = listOf(bought("Milk"))) }
        assertEquals(ShoppingData(history = listOf(bought("Milk"))), result[0].shopping)
        assertSame(projects[1], result[1])
    }

    @Test
    fun updateShoppingUnknownProjectIsUnchanged() {
        val projects = listOf(project(1))
        assertEquals(projects, ShoppingRules.updateShopping(projects, 9) { it.copy(aisles = aisles) })
    }
}
