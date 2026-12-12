package com.elvisgastelum.einklauncher.ui.tasks.shopping

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.swipe
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextDecoration
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.tasks.TasksDataStore
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.ui.components.POP_UP_TAG
import com.elvisgastelum.einklauncher.ui.components.PopUpHost
import com.elvisgastelum.einklauncher.ui.tasks.TASK_FIELD_TAG
import com.elvisgastelum.einklauncher.ui.tasks.TASK_ROW_TAG
import com.elvisgastelum.einklauncher.ui.tasks.TasksRoute
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val HEADING_TAG = "taskHeader"
private const val SUGGESTION_TAG = "fieldSuggestion"
private const val AMOUNT_FIELD_TAG = "amountField"

/**
 * The Shopping project type on the Tasks route (MVP-132): items grouped by aisle with amounts, ticking into In the
 * cart, Clear checked, suggestions, the item menu and the Aisles pages. A tall screen holds every page whole.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class ShoppingRouteTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tmp = TemporaryFolder()

    private class TestClock(var now: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = fixed(now, zone)
        override fun instant(): Instant = now
    }

    private val clock = TestClock(Instant.parse("2026-12-10T10:00:00Z"))
    private val zone: ZoneId = ZoneOffset.UTC
    private val job = Job()
    private lateinit var repository: TasksRepository

    @Before
    fun setUp() {
        val store = TasksDataStore.create(CoroutineScope(Dispatchers.IO + job), File(tmp.root, "tasks.preferences_pb"))
        repository = TasksRepository(store, clock, { zone }, { Locale.US })
    }

    @After
    fun tearDown() {
        runBlocking { job.cancelAndJoin() }
    }

    private fun show(title: String = "Inbox ▾") {
        compose.setContent {
            EInkTheme {
                PopUpHost { TasksRoute(repository, onClose = {}, locale = Locale.US, zone = zone) }
            }
        }
        waitForText(title)
    }

    private fun waitForText(text: String) = compose.waitUntil(timeoutMillis = 5_000) { exists(text) }

    private fun waitForGone(text: String) = compose.waitUntil(timeoutMillis = 5_000) { !exists(text) }

    private fun exists(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun inPopUp(label: String) = hasText(label) and hasAnyAncestor(hasTestTag(POP_UP_TAG))

    private fun popUpAction(label: String) = compose.onNode(inPopUp(label) and hasClickAction())

    private fun popUpOpen() = compose.onAllNodes(hasTestTag(POP_UP_TAG)).fetchSemanticsNodes().isNotEmpty()

    private fun action(label: String) = compose.onNode(hasText(label) and hasClickAction())

    private fun row(text: String) = compose.onNode(hasTestTag(TASK_ROW_TAG) and hasText(text))

    private fun headings(): List<String> = compose.onAllNodesWithTag(HEADING_TAG).fetchSemanticsNodes()
        .map { it.config[SemanticsProperties.Text].joinToString("") }

    private fun projects() = runBlocking { repository.projects.first() }

    private fun tasks() = runBlocking { repository.tasks.first() }

    private fun stored(text: String, projectId: Long? = null): Task? =
        tasks().firstOrNull { it.text == text && (projectId == null || it.projectId == projectId) }

    private fun makeProject(name: String, type: ProjectType): Long =
        runBlocking { repository.createProject(name, type)!! }

    /** Adds an item to [projectId] with its [amount] and [aisle], ticked when [done]. */
    private fun item(
        text: String,
        projectId: Long,
        amount: Int? = null,
        aisle: String? = null,
        done: Boolean = false,
    ): Long = runBlocking {
        val id = repository.add(text, projectId = projectId, amount = amount, aisle = aisle)!!
        if (done) repository.setDone(id, true)
        id
    }

    /** The design's Groceries phone (docs/design/tasks/01-picks-and-types.html), made in this order. */
    private fun groceries(): Long {
        val id = makeProject("Groceries", ProjectType.SHOPPING)
        item("Bananas", id, 6, "Produce")
        item("Spinach", id, aisle = "Produce")
        item("Milk", id, 2, "Dairy")
        item("Eggs", id, 12, "Dairy")
        item("Rye bread", id, aisle = "Bakery")
        item("Coffee", id, aisle = "Pantry", done = true)
        item("Apples", id, 3, "Produce", done = true)
        return id
    }

    private fun switchTo(name: String, from: String = "Inbox ▾") {
        compose.onNodeWithText(from).performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        popUpAction(name).performClick()
        waitForText("$name ▾")
    }

    private fun openMenuSheet() {
        action("⋯").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
    }

    private fun openMenu(item: String) {
        openMenuSheet()
        popUpAction(item).performClick()
    }

    private fun closePopUp() {
        popUpAction("Cancel").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { !popUpOpen() }
    }

    private fun longPress(text: String) {
        row(text).performTouchInput { longClick() }
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
    }

    /**
     * The headings ("#DAIRY") and the rows (their text) in the order the list lays them out. The semantics tree order
     * is the layout order and, unlike a node's bounds, never reads a position that is one frame behind.
     */
    private fun layout(): List<String> =
        compose.onAllNodes(hasTestTag(HEADING_TAG) or hasTestTag(TASK_ROW_TAG)).fetchSemanticsNodes().map {
            val texts = it.config[SemanticsProperties.Text].map { text -> text.text }
            val heading = it.config.getOrNull(SemanticsProperties.Heading) != null
            if (heading) "#" + texts.joinToString("") else texts.first()
        }

    private fun position(entry: String): Int =
        layout().indexOf(entry).also { assertTrue("$entry in ${layout()}", it >= 0) }

    private fun assertAbove(upper: String, lower: String) {
        assertTrue("$upper above $lower in ${layout()}", position(upper) < position(lower))
    }

    private fun popUpTop(label: String) = popUpAction(label).fetchSemanticsNode().positionInRoot.y

    private fun aislesOf(name: String) = projects().first { it.name == name }.shopping?.aisles

    private fun fieldText(tag: String): String =
        compose.onNodeWithTag(tag).fetchSemanticsNode().config
            .getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()

    /** Robolectric starts outside touch mode, where adding mode never starts; a phone is in touch mode once touched. */
    private fun enterTouchMode() = compose.runOnUiThread {
        val root: Any = compose.activity.window.decorView.parent
        root.javaClass.getDeclaredMethod("ensureTouchModeLocally", Boolean::class.javaPrimitiveType)
            .apply { isAccessible = true }
            .invoke(root, true)
    }

    private fun isStruck(text: String): Boolean {
        val node = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.single().layoutInput.style.textDecoration?.contains(TextDecoration.LineThrough) == true
    }

    @Test
    fun theGroceriesListGroupsItemsByAisleWithAmountsAndTheCartLast() {
        groceries()
        show()
        switchTo("Groceries")
        waitForText("Bananas")
        assertEquals(listOf("PRODUCE", "DAIRY", "BAKERY", "IN THE CART"), headings())
        assertAbove("#PRODUCE", "Bananas")
        assertAbove("Spinach", "#DAIRY")
        assertAbove("#DAIRY", "Milk")
        assertAbove("Eggs", "#BAKERY")
        assertAbove("#BAKERY", "Rye bread")
        assertAbove("Rye bread", "#IN THE CART")
        assertAbove("#IN THE CART", "Coffee")
        assertAbove("Coffee", "Apples")
        row("Bananas").assert(hasText("×6"))
        row("Milk").assert(hasText("×2"))
        row("Eggs").assert(hasText("×12"))
        row("Apples").assert(hasText("×3"))
        assertTrue(!exists("OTHER"))
    }

    /** The headers ("#DAIRY") and rows (their text) in layout order, each with its bounds. */
    private fun stack(): List<Pair<String, Rect>> =
        compose.onAllNodes(hasTestTag(HEADING_TAG) or hasTestTag(TASK_ROW_TAG)).fetchSemanticsNodes().map {
            val texts = it.config[SemanticsProperties.Text].map { text -> text.text }
            val heading = it.config.getOrNull(SemanticsProperties.Heading) != null
            (if (heading) "#" + texts.joinToString("") else texts.first()) to it.boundsInRoot
        }

    /** Waits for [expected], then checks that nothing overlaps and that every row kept its height in [rowHeights]. */
    private fun assertStacked(expected: List<String>, rowHeights: Map<String, Float>) {
        compose.waitUntil(timeoutMillis = 5_000) { stack().map { it.first } == expected }
        compose.waitForIdle()
        val shown = stack()
        assertEquals(expected, shown.map { it.first })
        shown.zipWithNext().forEach { (upper, lower) ->
            assertTrue(
                "${upper.first} (${upper.second}) should end above ${lower.first} (${lower.second})",
                upper.second.bottom <= lower.second.top + 0.5f,
            )
        }
        shown.filter { !it.first.startsWith("#") }.forEach { (text, bounds) ->
            assertEquals("$text should keep its height", rowHeights.getValue(text), bounds.height, 0.5f)
        }
    }

    @Test
    fun aHeaderThatAppearsOrVanishesOverAShownRowNeverOverlapsOrSqueezesIt() {
        val id = makeProject("Groceries", ProjectType.SHOPPING)
        item("Milk", id, 2, "Dairy")
        item("Cheese", id, aisle = "Dairy")
        show()
        switchTo("Groceries")
        waitForText("Cheese")
        compose.waitUntil(timeoutMillis = 5_000) { stack().map { it.first } == listOf("#DAIRY", "Milk", "Cheese") }
        val heights = stack().filter { !it.first.startsWith("#") }.associate { it.first to it.second.height }
        assertStacked(listOf("#DAIRY", "Milk", "Cheese"), heights)
        // Ticking Cheese: IN THE CART appears over it, in its place.
        row("Cheese").performClick()
        assertStacked(listOf("#DAIRY", "Milk", "#IN THE CART", "Cheese"), heights)
        // Ticking Milk, the last of Dairy: DAIRY vanishes, and so does the header over Cheese.
        row("Milk").performClick()
        assertStacked(listOf("#IN THE CART", "Milk", "Cheese"), heights)
        // Unticking Milk brings both back.
        row("Milk").performClick()
        assertStacked(listOf("#DAIRY", "Milk", "#IN THE CART", "Cheese"), heights)
    }

    @Test
    fun itemsWithoutAnAisleSitUnderOtherAfterTheAislesAndAloneTheyHaveNoHeading() {
        val id = makeProject("Groceries", ProjectType.SHOPPING)
        item("Milk", id, aisle = "Dairy")
        item("Napkins", id)
        item("Candles", id, aisle = "Nowhere")
        val odds = makeProject("Odds", ProjectType.SHOPPING)
        item("Batteries", odds)
        item("Tape", odds)
        show()
        switchTo("Groceries")
        waitForText("Napkins")
        assertEquals(listOf("DAIRY", "OTHER"), headings())
        assertAbove("Milk", "#OTHER")
        assertAbove("#OTHER", "Napkins")
        assertAbove("#OTHER", "Candles")
        switchTo("Odds", "Groceries ▾")
        waitForText("Batteries")
        assertTrue(headings().isEmpty())
        assertTrue(exists("Tape"))
    }

    @Test
    fun tickingAnItemMovesItIntoTheCartStruckAndUntickingBringsItBack() {
        val id = groceries()
        show()
        switchTo("Groceries")
        waitForText("Milk")
        row("Milk").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { stored("Milk", id)!!.isDone }
        compose.waitUntil(timeoutMillis = 5_000) { layout().indexOf("Milk") > layout().indexOf("#IN THE CART") }
        row("Milk").assertIsOn()
        assertTrue(isStruck("Milk"))
        row("Milk").assert(hasText("×2"))
        row("Milk").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { !stored("Milk", id)!!.isDone }
        compose.waitUntil(timeoutMillis = 5_000) { layout().indexOf("Milk") < layout().indexOf("#IN THE CART") }
        assertAbove("#DAIRY", "Milk")
        assertTrue(!isStruck("Milk"))
    }

    @Test
    fun clearCheckedAsksThenRemovesOnlyThisListsTickedItems() {
        val id = groceries()
        val other = makeProject("Hardware", ProjectType.SHOPPING)
        item("Nails", other, done = true)
        show()
        switchTo("Groceries")
        waitForText("Bananas")
        openMenuSheet()
        popUpAction("Clear checked").assertExists()
        popUpAction("Aisles").assertExists()
        // The type's own entries sit between Change type and Delete, as a Checklist's do.
        assertTrue(popUpTop("Change type") < popUpTop("Clear checked"))
        assertTrue(popUpTop("Clear checked") < popUpTop("Aisles"))
        assertTrue(popUpTop("Aisles") < popUpTop("Delete"))
        popUpAction("Clear checked").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { exists("Clear 2 checked items?") }
        assertTrue(exists("They leave the list and come back as suggestions."))
        popUpAction("Cancel").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { !popUpOpen() }
        assertEquals(2, tasks().count { it.projectId == id && it.isDone })
        openMenu("Clear checked")
        compose.waitUntil(timeoutMillis = 5_000) { exists("Clear 2 checked items?") }
        popUpAction("Clear").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { tasks().none { it.projectId == id && it.isDone } }
        waitForGone("Coffee")
        assertTrue(!exists("IN THE CART"))
        assertEquals(6, tasks().size)
        assertTrue(stored("Nails", other)!!.isDone)
        // Nothing ticked now: no Clear checked.
        openMenuSheet()
        popUpAction("Rename").assertExists()
        assertTrue(!exists("Clear checked"))
        closePopUp()
    }

    @Test
    fun typingSuggestsItemsBoughtBeforeWithTheirLastAmountAndAisle() {
        val id = makeProject("Groceries", ProjectType.SHOPPING)
        item("Milk", id, 2, "Dairy", done = true)
        item("Mint", id, done = true)
        runBlocking { repository.clearChecked(id) }
        item("Mint", id)
        show()
        switchTo("Groceries")
        enterTouchMode()
        compose.onNodeWithTag(TASK_FIELD_TAG).performSemanticsAction(SemanticsActions.RequestFocus)
        compose.onNodeWithTag(TASK_FIELD_TAG).performTextInput("mi")
        waitForText("Milk ×2 · Dairy")
        // Mint is already open, so only Milk is offered.
        compose.onAllNodesWithTag(SUGGESTION_TAG).assertCountEquals(1)
        compose.onNodeWithTag(SUGGESTION_TAG).performClick()
        compose.waitUntil(timeoutMillis = 5_000) { stored("Milk", id) != null }
        assertEquals(2, stored("Milk", id)!!.amount)
        assertEquals("Dairy", stored("Milk", id)!!.aisle)
        compose.waitUntil(timeoutMillis = 5_000) { exists("DAIRY") }
        compose.onAllNodesWithTag(SUGGESTION_TAG).assertCountEquals(0)
        assertEquals("", fieldText(TASK_FIELD_TAG))
        // Picking ended adding, as Add does: Close and ⋯ are back.
        waitForText("Close")
        assertTrue(exists("⋯"))
        row("Milk").assert(hasText("×2"))
        assertAbove("#DAIRY", "Milk")
    }

    @Test
    fun pickingTheSuggestionOfAnItemInTheCartUnticksIt() {
        val id = makeProject("Groceries", ProjectType.SHOPPING)
        item("Rye bread", id, aisle = "Bakery")
        item("Milk", id, 2, "Dairy", done = true)
        show()
        switchTo("Groceries")
        waitForText("IN THE CART")
        enterTouchMode()
        compose.onNodeWithTag(TASK_FIELD_TAG).performSemanticsAction(SemanticsActions.RequestFocus)
        compose.onNodeWithTag(TASK_FIELD_TAG).performTextInput("mi")
        waitForText("Milk ×2 · Dairy")
        compose.onNodeWithTag(SUGGESTION_TAG).performClick()
        compose.waitUntil(timeoutMillis = 5_000) { stored("Milk", id)?.isDone == false }
        // The one in the cart is back in its aisle with its amount; no second Milk is added.
        assertEquals(1, tasks().count { it.text == "Milk" })
        assertEquals(2, stored("Milk", id)!!.amount)
        waitForGone("IN THE CART")
        assertEquals(listOf("DAIRY", "BAKERY"), headings())
        assertAbove("#DAIRY", "Milk")
        row("Milk").assert(hasText("×2"))
        assertEquals("", fieldText(TASK_FIELD_TAG))
    }

    @Test
    fun theItemMenuSetsTheAmountAndTheAisle() {
        val id = groceries()
        item("Napkins", id)
        show()
        switchTo("Groceries")
        waitForText("Napkins")
        longPress("Milk")
        popUpAction("Edit").assertExists()
        popUpAction("Amount").assertExists()
        popUpAction("Aisle").assertExists()
        popUpAction("Delete").assertExists()
        assertTrue(!exists("Move"))
        popUpAction("Amount").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { onAmountPage() }
        assertEquals("2", fieldText(AMOUNT_FIELD_TAG))
        // Digits only, at most three of them.
        compose.onNodeWithTag(AMOUNT_FIELD_TAG).performTextReplacement("1x2345")
        assertEquals("123", fieldText(AMOUNT_FIELD_TAG))
        compose.onNodeWithTag(AMOUNT_FIELD_TAG).performTextReplacement("12")
        action("Save").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { stored("Milk", id)!!.amount == 12 }
        waitForText("Milk")
        row("Milk").assert(hasText("×12"))
        // A blank amount clears it.
        longPress("Milk")
        popUpAction("Amount").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { onAmountPage() }
        compose.onNodeWithTag(AMOUNT_FIELD_TAG).performTextReplacement("")
        action("Save").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { stored("Milk", id)!!.amount == null }
        compose.waitUntil(timeoutMillis = 5_000) { !row("Milk").fetchSemanticsNode().config[SemanticsProperties.Text]
            .any { it.text == "×12" } }
        // Aisle: the item moves under Dairy.
        longPress("Napkins")
        popUpAction("Aisle").performClick()
        waitForText("No aisle")
        action("No aisle").assertIsSelected()
        action("Dairy").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { stored("Napkins", id)!!.aisle == "Dairy" }
        waitForText("Napkins")
        assertTrue(!exists("OTHER"))
        assertAbove("#DAIRY", "Napkins")
        assertAbove("Napkins", "#BAKERY")
        longPress("Napkins")
        popUpAction("Aisle").performClick()
        waitForText("No aisle")
        action("Dairy").assertIsSelected()
        action("No aisle").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { stored("Napkins", id)!!.aisle == null }
        waitForText("OTHER")
    }

    private fun onAmountPage() = compose.onAllNodesWithTag(AMOUNT_FIELD_TAG).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun theAislesPageAddsRenamesMovesAndDeletesAisles() {
        val id = makeProject("Groceries", ProjectType.SHOPPING)
        item("Milk", id, aisle = "Dairy")
        item("Dog food", id, aisle = "Pet food")
        show()
        switchTo("Groceries")
        waitForText("Milk")
        openMenu("Aisles")
        waitForText("Add aisle")
        assertTrue(exists("Produce") && exists("Household"))
        action("Add aisle").performClick()
        waitForText("New aisle")
        compose.onNodeWithTag("projectNameField").performTextInput("Pet food")
        action("Add").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { aislesOf("Groceries")?.lastOrNull() == "Pet food" }
        waitForText("Add aisle")
        assertTrue(exists("Pet food"))
        // Rename it.
        action("Pet food").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        popUpAction("Rename").assertExists()
        popUpAction("Move up").assertExists()
        assertTrue(!exists("Move down"))
        popUpAction("Delete").assertExists()
        popUpAction("Rename").performClick()
        waitForText("Rename aisle")
        assertEquals("Pet food", fieldText("projectNameField"))
        compose.onNodeWithTag("projectNameField").performTextReplacement("Pets")
        action("Save").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { aislesOf("Groceries")?.lastOrNull() == "Pets" }
        waitForText("Add aisle")
        assertEquals("Pets", stored("Dog food", id)!!.aisle)
        // Move it up.
        action("Pets").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        popUpAction("Move up").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { aislesOf("Groceries")!!.let { it.indexOf("Pets") == it.size - 2 } }
        // Delete it, after its question.
        action("Pets").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        popUpAction("Move down").assertExists()
        popUpAction("Delete").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { exists("Delete this aisle?") }
        assertTrue(exists("\"Pets\" leaves the list. Its items stay, under Other."))
        popUpAction("Delete").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { aislesOf("Groceries")?.contains("Pets") == false }
        assertEquals("Pets", stored("Dog food", id)!!.aisle)
        // Back closes the page; the item of the deleted aisle is under Other.
        action("Back").performClick()
        waitForText("Dog food")
        assertEquals(listOf("DAIRY", "OTHER"), headings())
        assertAbove("#OTHER", "Dog food")
    }

    @Test
    fun anAisleNameAlreadyListedGreysAddAndSave() {
        val id = makeProject("Groceries", ProjectType.SHOPPING)
        item("Milk", id, aisle = "Dairy")
        show()
        switchTo("Groceries")
        waitForText("Milk")
        openMenu("Aisles")
        waitForText("Add aisle")
        action("Add aisle").performClick()
        waitForText("New aisle")
        compose.onNodeWithTag("projectNameField").performTextInput(" dairy ")
        action("Add").assertIsNotEnabled()
        compose.onNodeWithTag("projectNameField").performTextReplacement("Deli")
        action("Add").assertIsEnabled()
        action("Back").performClick()
        waitForText("Add aisle")
        // Rename: another aisle's name greys Save; the aisle's own name in another case does not.
        action("Dairy").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        popUpAction("Rename").performClick()
        waitForText("Rename aisle")
        compose.onNodeWithTag("projectNameField").performTextReplacement("PRODUCE")
        action("Save").assertIsNotEnabled()
        action("Save").performClick()
        assertTrue(exists("Rename aisle"))
        compose.onNodeWithTag("projectNameField").performTextReplacement("DAIRY")
        action("Save").assertIsEnabled()
        assertEquals(null, aislesOf("Groceries"))
    }

    @Test
    fun anAisleNoLongerListedLeavesTheSuggestionAndThePickerShowsNoAisle() {
        val id = makeProject("Groceries", ProjectType.SHOPPING)
        runBlocking { repository.addAisle(id, "Pet food") }
        item("Dog food", id, 2, "Pet food", done = true)
        item("Napkins", id, aisle = "Pet food")
        runBlocking { repository.deleteAisle(id, "Pet food") }
        show()
        switchTo("Groceries")
        waitForText("Napkins")
        // The items keep the name; the picker shows it as No aisle.
        assertEquals("Pet food", stored("Napkins", id)!!.aisle)
        longPress("Napkins")
        popUpAction("Aisle").performClick()
        waitForText("No aisle")
        action("No aisle").assertIsSelected()
        action("Back").performClick()
        waitForText("Napkins")
        assertEquals("Pet food", stored("Napkins", id)!!.aisle)
        // The suggestion leaves the aisle out while it is not listed, and shows it again once it is.
        enterTouchMode()
        compose.onNodeWithTag(TASK_FIELD_TAG).performSemanticsAction(SemanticsActions.RequestFocus)
        compose.onNodeWithTag(TASK_FIELD_TAG).performTextInput("do")
        waitForText("Dog food ×2")
        assertTrue(!exists("Dog food ×2 · Pet food"))
        runBlocking { repository.addAisle(id, "Pet food") }
        waitForText("Dog food ×2 · Pet food")
    }

    @Test
    fun changingTheTypeAwayAndBackKeepsTheAislesAndAmounts() {
        groceries()
        show()
        switchTo("Groceries")
        waitForText("Bananas")
        openMenu("Change type")
        compose.waitUntil(timeoutMillis = 5_000) { exists("Simple list") }
        popUpAction("Simple list").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { headings().isEmpty() }
        assertTrue(!exists("×6") && !exists("×2"))
        assertTrue(exists("Bananas"))
        openMenu("Change type")
        compose.waitUntil(timeoutMillis = 5_000) { exists("Shopping") }
        popUpAction("Shopping").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { headings().isNotEmpty() }
        assertEquals(listOf("PRODUCE", "DAIRY", "BAKERY", "IN THE CART"), headings())
        row("Bananas").assert(hasText("×6"))
        row("Eggs").assert(hasText("×12"))
    }

    @Test
    fun otherTypesShowNoAislesAmountsOrShoppingMenuEntries() {
        val ideas = makeProject("Ideas", ProjectType.SIMPLE_LIST)
        item("Spark", ideas, 3, "Dairy")
        item("Done idea", ideas, 4, "Dairy", done = true)
        val work = makeProject("Work", ProjectType.TO_DO)
        item("Report", work, 5, "Dairy")
        show()
        switchTo("Ideas")
        waitForText("Spark")
        assertTrue(headings().isEmpty())
        assertTrue(!exists("×3") && !exists("×4"))
        openMenuSheet()
        popUpAction("Rename").assertExists()
        assertTrue(!exists("Clear checked") && !exists("Aisles"))
        closePopUp()
        longPress("Spark")
        assertTrue(!exists("Amount") && !exists("Aisle"))
        closePopUp()
        switchTo("Work", "Ideas ▾")
        waitForText("Report")
        assertTrue(headings().isEmpty() && !exists("×5"))
        openMenuSheet()
        assertTrue(!exists("Clear checked") && !exists("Aisles"))
    }

    private fun waitForAmountField() = compose.waitUntil(timeoutMillis = 5_000) {
        compose.onAllNodesWithTag(AMOUNT_FIELD_TAG).fetchSemanticsNodes().isNotEmpty()
    }

    private fun pressBack() = compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

    @Test
    fun systemBackStepsBackThroughTheShoppingPages() {
        groceries()
        show()
        switchTo("Groceries")
        openMenuSheet()
        popUpAction("Aisles").performClick()
        waitForText("Add aisle")
        action("Add aisle").performClick()
        waitForText("New aisle")
        pressBack()
        waitForText("Add aisle")
        assertTrue(!exists("New aisle"))
        pressBack()
        waitForText("Groceries ▾")
        longPress("Milk")
        popUpAction("Amount").performClick()
        waitForAmountField()
        pressBack()
        waitForText("Groceries ▾")
        assertEquals(2, stored("Milk")!!.amount)
    }

    @Test
    fun leavingTheAmountPageOfALaterItemComesBackToItsPage() {
        val id = makeProject("Groceries", ProjectType.SHOPPING)
        for (n in 1..30) item("Item %02d".format(n), id)
        show()
        switchTo("Groceries")
        waitForText("Item 01")
        compose.onNodeWithTag("pagedScreen").performTouchInput {
            swipe(Offset(width / 2f, height * 0.7f), Offset(width / 2f, height * 0.3f), durationMillis = 200)
        }
        waitForGone("Item 01")
        val later = layout().first()
        // Back from the Amount page comes back to the item's page too.
        longPress(later)
        popUpAction("Amount").performClick()
        waitForAmountField()
        pressBack()
        waitForText("Groceries ▾")
        compose.waitUntil(timeoutMillis = 5_000) { exists(later) }
        assertTrue(!exists("Item 01"))
        longPress(later)
        popUpAction("Amount").performClick()
        waitForAmountField()
        compose.onNodeWithTag(AMOUNT_FIELD_TAG).performTextInput("3")
        action("Save").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { stored(later)?.amount == 3 }
        waitForText("Groceries ▾")
        compose.waitUntil(timeoutMillis = 5_000) { exists(later) }
        assertTrue(!exists("Item 01"))
    }
}
