package com.elvisgastelum.einklauncher.ui.tasks

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority
import com.elvisgastelum.einklauncher.domain.tasks.shopping.ShoppingRules
import com.elvisgastelum.einklauncher.ui.paging.assertTextClearsPageDots
import com.elvisgastelum.einklauncher.ui.paging.hasPageDot
import com.elvisgastelum.einklauncher.ui.paging.hasPageDots
import com.elvisgastelum.einklauncher.ui.paging.pageDotsPosition
import com.elvisgastelum.einklauncher.ui.paging.tapPageDots
import com.elvisgastelum.einklauncher.ui.tasks.shopping.shoppingHeadings
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w600dp-h1400dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TaskPagedListTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var widthDp by mutableStateOf(WIDE_DP)
    private var heightDp by mutableStateOf(AREA_HEIGHT_DP)
    private var textSize by mutableStateOf(TextSize.DEFAULT)

    private val tasks = (0 until 12).map { i ->
        Task(id = i.toLong(), text = "Book the dentist visit $i", order = i.toLong())
    }

    private fun show() {
        compose.setContent {
            EInkTheme(textSize = textSize) {
                Box(Modifier.width(widthDp.dp).height(heightDp.dp)) {
                    TaskPagedList(
                        tasks = tasks,
                        title = ::taskTitle,
                        subtitle = { null },
                        page = 0,
                        onPageChange = {},
                        modifier = Modifier.fillMaxSize(),
                    ) { task ->
                        TaskRow(taskTitle(task), null, checked = false, onToggle = {})
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun hasDots(): Boolean = compose.hasPageDots()

    @Test
    fun `the empty note is centred on the screen though the task area ends where the page dots begin`() {
        compose.setContent {
            EInkTheme {
                Box(Modifier.width(WIDE_DP.dp).height(AREA_HEIGHT_DP.dp).testTag("screen")) {
                    TaskPagedList(
                        tasks = emptyList(),
                        title = ::taskTitle,
                        subtitle = { null },
                        page = 0,
                        onPageChange = {},
                        // As TasksScreen places it: the start margin outside, the end margin inside.
                        modifier = Modifier.fillMaxSize().padding(start = 16.dp),
                        empty = { Text("Nothing to do.", Modifier.testTag("empty")) },
                    ) {}
                }
            }
        }
        compose.waitForIdle()
        val screen = compose.onNodeWithTag("screen").getUnclippedBoundsInRoot()
        val note = compose.onNodeWithTag("empty").getUnclippedBoundsInRoot()
        assertEquals(((screen.left + screen.right) / 2).value, ((note.left + note.right) / 2).value, 0.5f)
    }

    private fun hasDot(index: Int): Boolean =
        compose.hasPageDot(index)

    @Test
    fun `narrowing the area in the same composition adds pages`() {
        show()
        assertTrue("rows should fit one page at the wide width", !hasDots())

        compose.runOnIdle { widthDp = NARROW_DP }
        compose.waitForIdle()

        assertTrue("rows should wrap into more than one page at the narrow width", hasDots())
        assertTrue(hasDot(1))
    }

    @Test
    fun `a larger text size in the same composition adds pages`() {
        show()
        assertTrue("rows should fit one page at the default text size", !hasDots())

        compose.runOnIdle { textSize = TextSize.XL }
        compose.waitForIdle()

        assertTrue("rows should overflow into more than one page at the largest text size", hasDots())
        assertTrue(hasDot(1))
    }

    @Test
    fun `task text ends clear of the page dots on every page at every text size`() {
        var page by mutableStateOf(0)
        compose.setContent {
            EInkTheme(textSize = textSize) {
                Box(Modifier.width(NARROW_DP.dp).height(SHORT_DP.dp)) {
                    TaskPagedList(
                        tasks = tasks,
                        title = ::taskTitle,
                        subtitle = { null },
                        page = page,
                        onPageChange = { page = it },
                        modifier = Modifier.fillMaxSize(),
                    ) { task ->
                        TaskRow(taskTitle(task), null, checked = false, onToggle = {})
                    }
                }
            }
        }
        compose.waitForIdle()
        for (size in TextSize.entries) {
            compose.runOnIdle {
                textSize = size
                page = 0
            }
            compose.waitForIdle()
            assertTrue("$size: the list shows page dots", hasDots())
            val pages = compose.pageDotsPosition().second
            assertTrue("$size: at least two pages, not $pages", pages >= 2)
            repeat(pages) {
                compose.assertTextClearsPageDots()
                compose.tapPageDots(compose::waitForIdle)
            }
        }
    }

    private fun shows(text: String): Boolean = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun `a followed task that moves onto another page brings that page into view`() {
        var list by mutableStateOf((1..30).map { Task(id = it.toLong(), text = "Task %02d".format(it), order = it.toLong()) })
        var page by mutableStateOf(0)
        compose.setContent {
            EInkTheme {
                Box(Modifier.width(WIDE_DP.dp).height(SHORT_DP.dp)) {
                    TaskPagedList(
                        tasks = list,
                        title = ::taskTitle,
                        subtitle = { null },
                        page = page,
                        onPageChange = { page = it },
                        modifier = Modifier.fillMaxSize(),
                        followId = 1L,
                    ) { task ->
                        TaskRow(taskTitle(task), null, checked = false, onToggle = {})
                    }
                }
            }
        }
        compose.waitForIdle()
        assertTrue(shows("Task 01"))
        assertTrue("30 rows should not fit one short page", hasDots())

        // The followed task moves to the end, as repeated Down steps would take it.
        compose.runOnIdle { list = list.drop(1) + list.first() }
        compose.waitForIdle()
        assertTrue("the page holding the moved task should show", shows("Task 01"))
        assertTrue(!shows("Task 02"))
        assertTrue("the new page should be reported", page > 0)

        // Between moves the pages still turn as usual.
        compose.runOnIdle { page = 0 }
        compose.waitForIdle()
        assertEquals(0, page)
        assertTrue(shows("Task 02"))
        assertTrue(!shows("Task 01"))
    }

    /** Shows [list] on one tall page, each task under the header [header] gives it, rows tagged by their task's text. */
    private fun showStacked(list: () -> List<Task>, header: (Task) -> String?) {
        compose.setContent {
            EInkTheme {
                Box(Modifier.width(WIDE_DP.dp).height(AREA_HEIGHT_DP.dp)) {
                    TaskPagedList(
                        tasks = list(),
                        title = ::taskTitle,
                        subtitle = { null },
                        page = 0,
                        onPageChange = {},
                        modifier = Modifier.fillMaxSize(),
                        header = header,
                    ) { task ->
                        TaskRow(taskTitle(task), null, checked = false, onToggle = {}, modifier = Modifier.testTag(task.text))
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun bounds(tag: String) = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot()

    @Test
    fun `a header that appears over a shown row pushes that row and the rows under it down`() {
        val list = listOf(Task(id = 1, text = "Passport", order = 1), Task(id = 2, text = "Charger", order = 2))
        var grouped by mutableStateOf(false)
        showStacked({ list }, { task -> if (grouped && task.id == 1L) "Pack" else null })
        assertEquals(bounds("Passport").bottom, bounds("Charger").top)

        compose.runOnIdle { grouped = true }
        compose.waitForIdle()
        val header = compose.onNodeWithText("PACK").getUnclippedBoundsInRoot()
        assertTrue("the header ($header) should stand above Passport (${bounds("Passport")})", header.bottom <= bounds("Passport").top)
        assertEquals(bounds("Passport").bottom, bounds("Charger").top)
    }

    @Test
    fun `a row that grows in place pushes the rows under it down`() {
        var list by mutableStateOf(listOf(Task(id = 1, text = "Passport", order = 1), Task(id = 2, text = "Charger", order = 2)))
        showStacked({ list }, { null })
        val before = bounds("Passport")

        val long = "Passport, and the copy of it, the visa letter and the two photos the embassy asked for last week"
        compose.runOnIdle { list = listOf(list[0].copy(text = long), list[1]) }
        compose.waitForIdle()
        val grown = bounds(long)
        assertTrue("the row should wrap onto more lines ($before, then $grown)", grown.bottom - grown.top > before.bottom - before.top)
        assertEquals(grown.bottom, bounds("Charger").top)
    }

    /**
     * Checks [entries] stand under each other in this order, none overlapping: a "#" entry is a header by its shown text,
     * any other a row by its tag, which keeps its height from [rowHeights].
     */
    private fun assertStackedRows(rowHeights: Map<String, Float>, vararg entries: String) {
        val shown = entries.map { entry ->
            entry to if (entry.startsWith("#")) {
                compose.onNodeWithText(entry.drop(1)).getUnclippedBoundsInRoot()
            } else {
                bounds(entry)
            }
        }
        shown.zipWithNext().forEach { (upper, lower) ->
            assertTrue("${upper.first} (${upper.second}) should end above ${lower.first} (${lower.second})", upper.second.bottom <= lower.second.top)
        }
        shown.filter { !it.first.startsWith("#") }.forEach { (tag, rect) ->
            assertEquals("$tag should keep its height", rowHeights.getValue(tag), (rect.bottom - rect.top).value, 0.01f)
        }
        assertEquals(entries.count { it.startsWith("#") }, compose.onAllNodes(hasTestTag(TASK_HEADER_TAG)).fetchSemanticsNodes().size)
    }

    @Test
    fun `a Shopping header that appears or vanishes over a shown row as items are ticked never overlaps or squeezes it`() {
        val aisles = listOf("Dairy")
        var list by mutableStateOf(
            listOf(Task(id = 1, text = "Milk", order = 1, aisle = "Dairy"), Task(id = 2, text = "Cheese", order = 2, aisle = "Dairy")),
        )
        showStacked(
            { ShoppingRules.sections(list, aisles).flatMap { it.items } },
            { task -> shoppingHeadings(ShoppingRules.sections(list, aisles))[task.id] },
        )
        val heights = listOf("Milk", "Cheese").associateWith { bounds(it).let { rect -> (rect.bottom - rect.top).value } }
        assertStackedRows(heights, "#DAIRY", "Milk", "Cheese")

        fun tick(id: Long, done: Boolean) {
            compose.runOnIdle { list = list.map { if (it.id == id) it.copy(doneAt = if (done) Instant.EPOCH else null) else it } }
            compose.waitForIdle()
        }
        // The first into the cart: IN THE CART appears over Cheese, in its place.
        tick(2, true)
        assertStackedRows(heights, "#DAIRY", "Milk", "#IN THE CART", "Cheese")
        // The last of Dairy: DAIRY vanishes over Milk, and so does the header that stood over Cheese.
        tick(1, true)
        assertStackedRows(heights, "#IN THE CART", "Milk", "Cheese")
        tick(1, false)
        assertStackedRows(heights, "#DAIRY", "Milk", "#IN THE CART", "Cheese")
    }

    /**
     * Shows [list] on a short screen, its rows tagged "row:<id>", and returns every page as shown: each row's task id
     * with its bounds, top to bottom. The last page stays shown.
     */
    private fun walkPages(
        list: () -> List<Task>,
        subtitle: (Task) -> String?,
        row: @Composable (Task, Modifier) -> Unit,
    ): List<List<Pair<Long, DpRect>>> {
        var page by mutableStateOf(0)
        compose.setContent {
            EInkTheme {
                Box(Modifier.width(WIDE_DP.dp).height(SHORT_DP.dp)) {
                    TaskPagedList(
                        tasks = list(),
                        title = ::taskTitle,
                        subtitle = subtitle,
                        page = page,
                        onPageChange = { page = it },
                        modifier = Modifier.fillMaxSize(),
                    ) { task -> row(task, Modifier.testTag("row:${task.id}")) }
                }
            }
        }
        compose.waitForIdle()
        val (_, count) = compose.pageDotsPosition()
        return (0 until count).map { shown ->
            compose.runOnIdle { page = shown }
            compose.waitForIdle()
            shownRows()
        }
    }

    private val isRow = SemanticsMatcher("a task row") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("row:") == true }

    private fun shownRows(): List<Pair<Long, DpRect>> {
        val rows = compose.onAllNodes(isRow)
        return rows.fetchSemanticsNodes().indices
            .map { rows[it].fetchSemanticsNode().config[SemanticsProperties.TestTag].removePrefix("row:").toLong() to rows[it].getUnclippedBoundsInRoot() }
            .sortedBy { it.second.top }
    }

    /**
     * Every task shows once, in order, and each page holds every row that fits: the pages split as they always have.
     * Each page's rows also stack from the top with no gap or overlap, after every page turn.
     */
    private fun assertPagesFilledInOrder(list: List<Task>, pages: List<List<Pair<Long, DpRect>>>) {
        assertTrue("the list should take several pages, not ${pages.size}", pages.size > 2)
        assertEquals(list.map { it.id }, pages.flatten().map { it.first })
        pages.forEachIndexed { index, rows ->
            assertEquals("page ${index + 1} should start at the top", 0.dp, rows.first().second.top)
            rows.zipWithNext().forEach { (above, below) ->
                assertEquals("page ${index + 1}: ${below.first} should stand under ${above.first}", above.second.bottom, below.second.top)
            }
            pages.getOrNull(index + 1)?.first()?.second?.let { next ->
                assertTrue("page ${index + 1} should hold every row that fits", rows.last().second.bottom + (next.bottom - next.top) > SHORT_DP.dp)
            }
        }
    }

    @Test
    fun `a To-do list fills each page in order and its rows stand under each other after every page turn`() {
        // Before rows were keyed on their heights, a turn to a page whose rows differ in height (a due line, a long
        // text) kept the previous page's row places, so rows overlapped; the pages themselves split the same.
        val list = (1..30).map { i ->
            Task(
                id = i.toLong(),
                text = if (i % 4 == 0) "Call the bank about the card that never came in the post last month $i" else "Task $i",
                priority = when (i % 5) { 0 -> TaskPriority.LOW; 1 -> TaskPriority.HIGH; else -> TaskPriority.DEFAULT },
                order = i.toLong(),
            )
        }
        val due: (Task) -> String? = { if (it.id % 3 == 0L) "Today" else null }
        val pages = walkPages({ list }, due) { task, modifier ->
            TaskRow(taskTitle(task), due(task), checked = false, onToggle = {}, modifier = modifier, grey = task.priority == TaskPriority.LOW)
        }
        assertPagesFilledInOrder(list, pages)
    }

    @Test
    fun `a Simple list fills each page in order and ticking an item moves nothing`() {
        var list by mutableStateOf(
            (1..30).map { i ->
                Task(
                    id = i.toLong(),
                    text = if (i % 4 == 0) "Oat milk, the one in the blue carton from the shop on the corner $i" else "Item $i",
                    order = i.toLong(),
                    doneAt = if (i % 3 == 0) Instant.EPOCH else null,
                )
            },
        )
        val pages = walkPages({ list }, { null }) { task, modifier ->
            TaskRow(taskTitle(task), null, checked = task.isDone, onToggle = {}, modifier = modifier, grey = task.isDone, struck = task.isDone)
        }
        assertPagesFilledInOrder(list, pages)

        // On the last page shown, ticking an open item strikes it through in place.
        val before = shownRows()
        val ticked = before.map { it.first }.first { id -> list.first { it.id == id }.doneAt == null }
        compose.runOnIdle { list = list.map { if (it.id == ticked) it.copy(doneAt = Instant.EPOCH.plusSeconds(1)) else it } }
        compose.waitForIdle()
        assertEquals(before, shownRows())
    }

    @Test
    fun `headers are measured again at every text size, so each page still holds exactly the rows that fit`() {
        // Every step opens a group, so every page holds several headers: a header height kept from another text size
        // would add up to more than a page's slack.
        val list = (1..24).map { Task(id = it.toLong(), text = "Step $it", order = it.toLong()) }
        var page by mutableStateOf(0)
        compose.setContent {
            EInkTheme(textSize = textSize) {
                Box(Modifier.width(WIDE_DP.dp).height(SHORT_DP.dp)) {
                    TaskPagedList(
                        tasks = list,
                        title = ::taskTitle,
                        subtitle = { null },
                        page = page,
                        onPageChange = { page = it },
                        modifier = Modifier.fillMaxSize(),
                        header = { task -> "Group ${task.id}" },
                    ) { task ->
                        TaskRow(taskTitle(task), null, checked = false, onToggle = {}, modifier = Modifier.testTag("row:${task.id}"))
                    }
                }
            }
        }
        // Larger, then smaller than the first size: a header kept at an old height would over- or under-fill a page.
        for (size in listOf(TextSize.DEFAULT, TextSize.XL, TextSize.S, TextSize.L)) {
            compose.runOnIdle {
                textSize = size
                page = 0
            }
            compose.waitForIdle()
            val (_, count) = compose.pageDotsPosition()
            val pages = (0 until count).map { shown ->
                compose.runOnIdle { page = shown }
                compose.waitForIdle()
                shownRows()
            }
            assertEquals("$size: every step once, in order", list.map { it.id }, pages.flatten().map { it.first })
            // Every step is one line, so every row is as tall as the first; a page given more than fits squeezes its last.
            val rowHeight = pages.first().first().second.let { it.bottom - it.top }
            pages.forEachIndexed { index, rows ->
                rows.forEach { (id, bounds) ->
                    assertEquals("$size: step $id on page ${index + 1} should not be squeezed", rowHeight, bounds.bottom - bounds.top)
                }
                val bottom = rows.last().second.bottom
                assertTrue("$size: page ${index + 1} should end inside the screen, not at $bottom", bottom <= SHORT_DP.dp)
                // The next page's first row ends where its header and itself end: the room it needs.
                pages.getOrNull(index + 1)?.first()?.second?.let { next ->
                    assertTrue("$size: page ${index + 1} should hold every row that fits", bottom + next.bottom > SHORT_DP.dp)
                }
            }
        }
    }

    @Test
    fun `a header is drawn above its row and never ends a page alone`() {
        var page by mutableStateOf(0)
        compose.setContent {
            EInkTheme {
                Box(Modifier.width(WIDE_DP.dp).height(SHORT_DP.dp).testTag("area")) {
                    TaskPagedList(
                        tasks = tasks,
                        title = ::taskTitle,
                        subtitle = { null },
                        page = page,
                        onPageChange = { page = it },
                        modifier = Modifier.fillMaxSize(),
                        header = { if (it.id % 2 == 0L) "Aisle ${it.id}" else null },
                    ) { task ->
                        TaskRow(taskTitle(task), null, checked = false, onToggle = {})
                    }
                }
            }
        }
        compose.waitForIdle()
        val pages = compose.pageDotsPosition().second
        assertTrue("headers make the rows overflow into pages, not $pages", pages >= 2)
        val area = compose.onNodeWithTag("area").fetchSemanticsNode().boundsInRoot
        var headers = 0
        repeat(pages) {
            val shown = compose.onAllNodes(hasTestTag(TASK_HEADER_TAG) or hasTestTag(TASK_ROW_TAG))
                .fetchSemanticsNodes()
            val isHeader = shown.map { node -> node.config.getOrNull(SemanticsProperties.Heading) != null }
            assertTrue("the page shows rows", isHeader.any { !it })
            assertTrue("a page never ends on a header", !isHeader.last())
            isHeader.forEachIndexed { index, header ->
                if (header) {
                    headers++
                    assertTrue("a row follows the header", !isHeader[index + 1])
                    assertTrue(
                        "the header is above its row",
                        shown[index].boundsInRoot.bottom <= shown[index + 1].boundsInRoot.top + 1f,
                    )
                    assertTrue(shown[index].config[SemanticsProperties.Text].single().text.startsWith("AISLE "))
                }
            }
            assertTrue("the page fits the area", shown.last().boundsInRoot.bottom <= area.bottom + 1f)
            compose.tapPageDots(compose::waitForIdle)
        }
        assertEquals("every header is drawn on some page", 6, headers)
    }

    private companion object {
        const val WIDE_DP = 480
        const val NARROW_DP = 200
        const val AREA_HEIGHT_DP = 1200
        const val SHORT_DP = 300
    }
}
