package com.elvisgastelum.einklauncher.ui.tasks

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.tasks.TasksDataStore
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority
import com.elvisgastelum.einklauncher.ui.components.POP_UP_TAG
import com.elvisgastelum.einklauncher.ui.components.PopUpHost
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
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

/**
 * The projects on the Tasks route: the title's project pop-up, New project, the ⋯ menu (Rename, Change type, Delete),
 * the Simple list screen and All projects. A tall screen holds the whole New project page.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class ProjectsRouteTest {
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
    private lateinit var store: GatedStore
    private lateinit var repository: TasksRepository
    private var closes = 0

    @Before
    fun setUp() {
        store = GatedStore(TasksDataStore.create(CoroutineScope(Dispatchers.IO + job), File(tmp.root, "tasks.preferences_pb")))
        repository = TasksRepository(store, clock, { zone }, { Locale.US })
    }

    @After
    fun tearDown() {
        store.gate?.complete(Unit)
        runBlocking { job.cancelAndJoin() }
    }

    /** The tasks store, whose writes wait while [gate] is set and not completed, so a test can act before one lands. */
    private class GatedStore(private val inner: DataStore<Preferences>) : DataStore<Preferences> {
        @Volatile
        var gate: CompletableDeferred<Unit>? = null

        override val data: Flow<Preferences> = inner.data

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            gate?.await()
            return inner.updateData(transform)
        }
    }

    /** Shows the route and waits for [title], the title of the project it opens on. */
    private fun show(title: String = "Inbox ▾") {
        compose.setContent {
            EInkTheme {
                PopUpHost {
                    TasksRoute(repository, onClose = { closes++ }, locale = Locale.US, zone = zone)
                }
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

    private fun tabsExist() = compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
        .fetchSemanticsNodes().isNotEmpty()

    private fun barExists() = compose.onAllNodesWithTag(COMPLETED_BAR_TAG).fetchSemanticsNodes().isNotEmpty()

    private fun projects() = runBlocking { repository.projects.first() }

    private fun tasks() = runBlocking { repository.tasks.first() }

    private fun project(name: String) = projects().first { it.name == name }

    private fun makeProject(name: String, type: ProjectType): Long = runBlocking { repository.createProject(name, type)!! }

    /** Adds an open item to [projectId], done when [done]. */
    private fun item(
        text: String,
        projectId: Long = Project.INBOX_ID,
        done: Boolean = false,
        due: LocalDate? = null,
    ): Long = runBlocking {
        val id = repository.add(text, due, projectId = projectId)!!
        if (done) repository.setDone(id, true)
        id
    }

    private fun openSwitcher(title: String) {
        compose.onNodeWithText(title).performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
    }

    private fun switchTo(from: String, name: String) {
        openSwitcher(from)
        popUpAction(name).performClick()
        waitForText("$name ▾")
    }

    private fun openMenu(item: String) {
        action("⋯").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        popUpAction(item).performClick()
    }

    private fun typeName(name: String) = compose.onNodeWithTag("projectNameField").performTextInput(name)

    private fun longPress(text: String) {
        row(text).performTouchInput { longClick() }
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
    }

    @Test
    fun theTitlePopUpListsAllProjectsEachWithItsOpenCountAndNewProject() {
        item("Milk")
        item("Eggs")
        item("Bread", done = true)
        val ideas = makeProject("Ideas", ProjectType.SIMPLE_LIST)
        item("Spark", ideas)
        makeProject("Groceries", ProjectType.SHOPPING)
        show()
        openSwitcher("Inbox ▾")
        compose.onNode(inPopUp("PROJECT")).assertExists()
        popUpAction("All projects").assert(hasText("3"))
        popUpAction("Inbox").assert(hasText("2")).assertIsSelected()
        popUpAction("Ideas").assert(hasText("1")).assertIsNotSelected()
        popUpAction("Groceries").assert(hasText("0")).assertIsNotSelected()
        popUpAction("All projects").assertIsNotSelected()
        popUpAction("+ New project").assertExists()
        assertTrue(!exists("More"))
        popUpAction("Cancel").assertExists()
        // Cancel closes it without a change.
        val before = projects() to tasks()
        popUpAction("Cancel").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { !popUpOpen() }
        compose.onNodeWithText("Inbox ▾").assertExists()
        assertEquals(before, projects() to tasks())
        // Tapping a project shows it.
        openSwitcher("Inbox ▾")
        popUpAction("Ideas").performClick()
        waitForText("Ideas ▾")
        assertTrue(!popUpOpen())
        waitForText("Spark")
        assertTrue(!exists("Milk"))
        openSwitcher("Ideas ▾")
        popUpAction("Ideas").assertIsSelected()
        popUpAction("Inbox").assertIsNotSelected()
    }

    @Test
    fun theSwitcherOpensOnAllProjectsAndMarksItWhenItIsShown() {
        item("Milk")
        show()
        openSwitcher("Inbox ▾")
        popUpAction("All projects").performClick()
        waitForText("All projects ▾")
        openSwitcher("All projects ▾")
        popUpAction("All projects").assertIsSelected()
        popUpAction("Inbox").assertIsNotSelected()
    }

    @Test
    fun newProjectCreatesEachOfTheSixTypes() {
        val labels = listOf("Simple list", "Shopping", "Checklist", "Habit tracker", "To-do", "Development project")
        val descriptions = listOf(
            "Simple list: just items with a box.",
            "Shopping: items by aisle, an amount, and Clear checked.",
            "Checklist: steps in groups, a date, and Reset.",
            "Habit tracker: habits by day, with streaks and a heat map.",
            "To-do: due dates, priority, and the Today and This week tabs.",
            "Development project: epics, five states, effort and a timer.",
        )
        show()
        var title = "Inbox ▾"
        ProjectType.entries.forEachIndexed { index, type ->
            val name = "Made ${labels[index]}"
            openSwitcher(title)
            popUpAction("+ New project").performClick()
            waitForText("New project")
            action("Create").assertIsNotEnabled()
            // The default pick is Simple list.
            compose.onNode(hasText("Simple list") and hasClickAction()).assertIsSelected()
            typeName("   ")
            action("Create").assertIsNotEnabled()
            compose.onNodeWithTag("projectNameField").performTextReplacement(name)
            action("Create").assertIsEnabled()
            compose.onNode(hasText(labels[index]) and hasClickAction()).performClick()
            compose.onNode(hasText(labels[index]) and hasClickAction()).assertIsSelected()
            labels.filterIndexed { i, _ -> i != index }.forEach {
                compose.onNode(hasText(it) and hasClickAction()).assertIsNotSelected()
            }
            compose.onNodeWithText(descriptions[index]).assertExists()
            descriptions.filterIndexed { i, _ -> i != index }.forEach { assertTrue(!exists(it)) }
            action("Create").performClick()
            title = "$name ▾"
            waitForText(title)
            assertTrue(!exists("New project"))
            val created = projects().last()
            assertEquals(name, created.name)
            assertEquals(type, created.type)
            assertEquals(index + 2, projects().size)
        }
    }

    @Test
    fun backOnTheNewProjectPageCreatesNothing() {
        show()
        openSwitcher("Inbox ▾")
        popUpAction("+ New project").performClick()
        waitForText("New project")
        typeName("Dropped")
        action("Back").performClick()
        waitForText("Inbox ▾")
        assertTrue(!exists("New project"))
        assertEquals(listOf("Inbox"), projects().map { it.name })
        // The page opens fresh the next time.
        openSwitcher("Inbox ▾")
        popUpAction("+ New project").performClick()
        waitForText("New project")
        assertTrue(!exists("Dropped"))
    }

    @Test
    fun aRenamePageWhoseProjectIsDeletedClosesAndRenamesNothing() {
        val errands = makeProject("Errands", ProjectType.TO_DO)
        show()
        switchTo("Inbox ▾", "Errands")
        openMenu("Rename")
        waitForText("Rename project")
        runBlocking { repository.deleteProject(errands) }
        waitForGone("Rename project")
        waitForText("Inbox ▾")
        assertEquals(listOf("Inbox"), projects().map { it.name })
    }

    @Test
    fun deletingTheFirstToDoProjectShowsTheNextOneAtOnceSoNothingIsAddedToTheDeletedOne() {
        item("Milk")
        val later = makeProject("Later", ProjectType.TO_DO)
        show()
        val hold = CompletableDeferred<Unit>()
        store.gate = hold
        openMenu("Delete")
        popUpAction("Delete").performClick()
        // The delete is not stored yet, yet the title and the add field already belong to Later.
        compose.onNodeWithText("Later ▾").assertExists()
        assertEquals(listOf("Inbox", "Later"), projects().map { it.name })
        compose.onNodeWithTag(TASK_FIELD_TAG).performTextInput("Oops")
        action("Add").performClick()
        hold.complete(Unit)
        compose.waitUntil(timeoutMillis = 5_000) { projects().size == 1 && tasks().any { it.text == "Oops" } }
        assertEquals(listOf("Later"), projects().map { it.name })
        assertEquals(listOf("Oops" to later), tasks().map { it.text to it.projectId })
    }

    @Test
    fun theTitleIsAButtonNamedForSwitchingProjects() {
        show()
        compose.onNode(hasText("Inbox ▾") and hasClickAction())
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assert(SemanticsMatcher("click label is Switch project") { it.config[SemanticsActions.OnClick].label == "Switch project" })
    }

    @Test
    fun theMenuActionIsNamedForScreenReaders() {
        show()
        compose.onNode(hasContentDescription("Project menu") and hasClickAction()).assertExists()
    }

    @Test
    fun aLongProjectNameIsCutBeforeTheMarkerSoTheMarkerStaysInView() {
        val long = "A project name far too long to ever fit on one line of the title"
        makeProject(long, ProjectType.TO_DO)
        show()
        switchTo("Inbox ▾", long)
        val marker = compose.onNodeWithTag(PROJECT_TITLE_MARKER_TAG, useUnmergedTree = true)
        marker.assertIsDisplayed()
        val title = compose.onNode(hasText("$long ▾") and hasClickAction()).getUnclippedBoundsInRoot()
        val bounds = marker.getUnclippedBoundsInRoot()
        assertTrue("the marker ends inside the title", bounds.right <= title.right && bounds.left < bounds.right)
    }

    @Test
    fun switchingProjectsDuringAnEditCancelsItAndKeepsTheTask() {
        item("Milk")
        makeProject("Ideas", ProjectType.SIMPLE_LIST)
        show()
        waitForText("Milk")
        compose.onNodeWithTag(TASK_FIELD_TAG).performTextInput("half typed")
        longPress("Milk")
        popUpAction("Edit").performClick()
        compose.onNodeWithTag(TASK_FIELD_TAG).assert(hasText("Milk"))
        action("Save").assertExists()
        switchTo("Inbox ▾", "Ideas")
        compose.onNodeWithTag(TASK_FIELD_TAG).assert(hasText("half typed"))
        assertTrue(!exists("Save"))
        action("Add").assertExists()
        assertEquals(listOf("Milk"), tasks().map { it.text })
    }

    @Test
    fun renameShowsTheCurrentNameAndSaveStoresTheNewOne() {
        item("Milk")
        show()
        openMenu("Rename")
        waitForText("Rename project")
        compose.onNodeWithTag("projectNameField").assert(hasText("Inbox"))
        // A rename page has no types.
        assertTrue(!exists("Development project"))
        action("Back").performClick()
        waitForText("Inbox ▾")
        assertEquals("Inbox", project("Inbox").name)
        openMenu("Rename")
        waitForText("Rename project")
        compose.onNodeWithTag("projectNameField").performTextReplacement("   ")
        action("Save").assertIsNotEnabled()
        compose.onNodeWithTag("projectNameField").performTextReplacement("Home")
        action("Save").performClick()
        waitForText("Home ▾")
        assertEquals(listOf("Home"), projects().map { it.name })
        assertEquals(ProjectType.TO_DO, projects().single().type)
        waitForText("Milk")
    }

    @Test
    fun changeTypeToSimpleListHidesTheExtrasAndBackToToDoRestoresThemWithNothingLost() {
        item("Pay rent", due = LocalDate.of(2026, 12, 10))
        val high = item("Call bank")
        runBlocking { repository.setPriority(high, TaskPriority.HIGH) }
        item("Old", done = true)
        show()
        waitForText("Pay rent")
        assertTrue(tabsExist() && barExists())
        val before = tasks()
        openMenu("Change type")
        compose.onNode(inPopUp("TYPE")).assertExists()
        popUpAction("To-do").assertIsSelected()
        popUpAction("Simple list").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { !tabsExist() }
        assertTrue(!barExists())
        assertTrue(!exists("Today"))
        assertEquals(ProjectType.SIMPLE_LIST, projects().single().type)
        row("Old").assertIsOn()
        row("Pay rent").assertIsOff()
        // Priority is kept but hidden: no "! " before the High item.
        row("Call bank").assertExists()
        assertTrue(!exists("! Call bank"))
        assertTrue(row("Old").getUnclippedBoundsInRoot().top > row("Pay rent").getUnclippedBoundsInRoot().top)
        assertEquals(before, tasks())
        openMenu("Change type")
        popUpAction("Simple list").assertIsSelected()
        popUpAction("To-do").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { tabsExist() }
        assertTrue(barExists())
        compose.onNode(hasTestTag(TASK_ROW_TAG) and hasText("Pay rent") and hasText("Today")).assertExists()
        row("! Call bank").assertExists()
        assertEquals(ProjectType.TO_DO, projects().single().type)
        assertEquals(before, tasks())
    }

    @Test
    fun deleteAsksNamingTheProjectAndItsItemCountThenRemovesOnlyThatProject() {
        item("Milk")
        item("Eggs")
        item("Bread", done = true)
        val later = makeProject("Later", ProjectType.TO_DO)
        item("Plan", later)
        val ideas = makeProject("Ideas", ProjectType.SIMPLE_LIST)
        item("Spark", ideas)
        makeProject("Empty", ProjectType.SIMPLE_LIST)
        show()
        val before = projects() to tasks()
        openMenu("Delete")
        compose.onNode(inPopUp("Delete this project?")).assertExists()
        compose.onNode(inPopUp("\"Inbox\" and its 3 items are deleted from the phone.")).assertExists()
        popUpAction("Cancel").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { !popUpOpen() }
        assertEquals(before, projects() to tasks())
        compose.onNodeWithText("Inbox ▾").assertExists()
        // Delete removes the project and its items, and shows the first To-do project again.
        openMenu("Delete")
        popUpAction("Delete").performClick()
        // The title switches before the delete is stored, so wait for the store.
        compose.waitUntil(timeoutMillis = 5_000) { projects().size == 3 }
        waitForText("Later ▾")
        assertEquals(listOf("Later", "Ideas", "Empty"), projects().map { it.name })
        assertEquals(setOf("Plan", "Spark"), tasks().map { it.text }.toSet())
        waitForText("Plan")
        // One item and no items.
        switchTo("Later ▾", "Ideas")
        openMenu("Delete")
        compose.onNode(inPopUp("\"Ideas\" and its 1 item are deleted from the phone.")).assertExists()
        popUpAction("Cancel").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { !popUpOpen() }
        switchTo("Ideas ▾", "Empty")
        openMenu("Delete")
        compose.onNode(inPopUp("\"Empty\" is deleted from the phone. It holds no items.")).assertExists()
        popUpAction("Delete").performClick()
        // The title is already "Later ▾" before the delete is stored (Later was first in order), so wait for the store.
        compose.waitUntil(timeoutMillis = 5_000) { projects().size == 2 }
        waitForText("Later ▾")
        assertEquals(listOf("Later", "Ideas"), projects().map { it.name })
        assertEquals(setOf("Plan", "Spark"), tasks().map { it.text }.toSet())
    }

    @Test
    fun deletingTheLastProjectShowsAllProjectsWithNoProjectsYet() {
        show()
        openMenu("Delete")
        compose.onNode(inPopUp("\"Inbox\" is deleted from the phone. It holds no items.")).assertExists()
        popUpAction("Delete").performClick()
        // The title switches before the delete is stored, so wait for the store.
        compose.waitUntil(timeoutMillis = 5_000) { projects().isEmpty() }
        waitForText("All projects ▾")
        waitForText("No projects yet.")
        compose.onNodeWithText("Tap the title to make one.").assertExists()
        assertTrue(projects().isEmpty())
        assertTrue(compose.onAllNodesWithTag(TASK_FIELD_TAG).fetchSemanticsNodes().isEmpty())
        assertTrue(!exists("⋯"))
        // The title still opens the pop-up, which can make the first project.
        openSwitcher("All projects ▾")
        popUpAction("+ New project").assertExists()
    }

    @Test
    fun theSimpleListHoldsOnlyItemsWithABoxAndAddsToItsProject() {
        val ideas = makeProject("Ideas", ProjectType.SIMPLE_LIST)
        item("Alpha", ideas, due = LocalDate.of(2026, 12, 10))
        item("Beta", ideas)
        item("Elsewhere")
        show()
        switchTo("Inbox ▾", "Ideas")
        waitForText("Alpha")
        compose.onNodeWithText("Add to Ideas").assertExists()
        assertTrue(!exists("Elsewhere"))
        assertTrue(!tabsExist())
        assertTrue(!barExists())
        assertTrue(!exists("Today"))
        assertTrue(exists("Close"))
        // Add stores the item in this project, with no date.
        compose.onNodeWithTag(TASK_FIELD_TAG).performTextInput("Gamma")
        action("Add").performClick()
        waitForText("Gamma")
        compose.waitUntil(timeoutMillis = 5_000) { tasks().any { it.text == "Gamma" } }
        val gamma = tasks().first { it.text == "Gamma" }
        assertEquals(ideas, gamma.projectId)
        assertEquals(null, gamma.dueDate)
        // A tap checks the item and moves it below the open ones; a second tap puts it back.
        row("Alpha").assertIsOff()
        row("Alpha").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { tasks().first { it.text == "Alpha" }.isDone }
        compose.waitUntil(timeoutMillis = 5_000) {
            row("Alpha").getUnclippedBoundsInRoot().top > row("Gamma").getUnclippedBoundsInRoot().top
        }
        row("Alpha").assertIsOn()
        assertTrue(!barExists())
        row("Alpha").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { !tasks().first { it.text == "Alpha" }.isDone }
        compose.waitUntil(timeoutMillis = 5_000) {
            row("Alpha").getUnclippedBoundsInRoot().top < row("Beta").getUnclippedBoundsInRoot().top
        }
        row("Alpha").assertIsOff()
        // The long-press menu holds only Edit and Delete.
        longPress("Beta")
        listOf("Edit", "Delete", "Cancel").forEach { popUpAction(it).assertExists() }
        listOf("Move", "Set date", "Priority").forEach { assertTrue(!exists(it)) }
    }

    @Test
    fun aSimpleListWithNoItemsSaysSo() {
        makeProject("Ideas", ProjectType.SIMPLE_LIST)
        show()
        switchTo("Inbox ▾", "Ideas")
        waitForText("Nothing here yet.")
        compose.onNodeWithText("Type above to add an item.").assertExists()
    }

    @Test
    fun allProjectsListsEveryOpenItemWithItsProjectsNameAndATapMarksItDone() {
        item("Milk")
        item("Old", done = true)
        val ideas = makeProject("Ideas", ProjectType.SIMPLE_LIST)
        item("Spark", ideas)
        item("Spent", ideas, done = true)
        val urgent = item("Urgent")
        val wish = item("Wish", ideas)
        runBlocking {
            repository.setPriority(urgent, TaskPriority.HIGH)
            repository.setPriority(wish, TaskPriority.HIGH)
        }
        show()
        switchTo("Inbox ▾", "All projects")
        waitForText("Milk")
        row("Milk").assert(hasText("Inbox"))
        row("Spark").assert(hasText("Ideas"))
        // Each item reads as in its own project: "! " only for a High To-do task.
        row("! Urgent").assert(hasText("Inbox"))
        row("Wish").assert(hasText("Ideas"))
        assertTrue(!exists("! Wish"))
        assertTrue(!exists("Old"))
        assertTrue(!exists("Spent"))
        assertTrue(!exists("⋯"))
        assertTrue(compose.onAllNodesWithTag(TASK_FIELD_TAG).fetchSemanticsNodes().isEmpty())
        assertTrue(!tabsExist() && !barExists())
        row("Spark").performClick()
        waitForGone("Spark")
        assertTrue(tasks().first { it.text == "Spark" }.isDone)
        assertTrue(!tasks().first { it.text == "Milk" }.isDone)
        action("Close").performClick()
        assertEquals(1, closes)
    }

    @Test
    fun allProjectsWithNoOpenItemsSaysSo() {
        show()
        switchTo("Inbox ▾", "All projects")
        waitForText("Nothing open.")
        compose.onNodeWithText("Tap the title to switch projects.").assertExists()
    }

    @Test
    fun tasksOpensOnTheFirstToDoProjectEvenWhenASimpleListComesFirst() {
        runBlocking { repository.setProjectType(Project.INBOX_ID, ProjectType.SIMPLE_LIST) }
        makeProject("Errands", ProjectType.TO_DO)
        show("Errands ▾")
        assertTrue(tabsExist())
    }

    @Test
    fun tasksOpensOnTheFirstProjectWhenNoneIsToDo() {
        runBlocking { repository.setProjectType(Project.INBOX_ID, ProjectType.SIMPLE_LIST) }
        makeProject("Ideas", ProjectType.SIMPLE_LIST)
        show("Inbox ▾")
        assertTrue(!tabsExist())
    }

    @Test
    fun theSwitcherPagesWithMoreAndWrapsToTheFirstPage() {
        repeat(40) { makeProject("Project %02d".format(it + 1), ProjectType.SIMPLE_LIST) }
        show()
        openSwitcher("Inbox ▾")
        popUpAction("More").assertExists()
        assertTrue(exists("All projects"))
        assertTrue(!exists("+ New project"))
        var clicks = 0
        while (!exists("+ New project") && clicks < 40) {
            popUpAction("More").performClick()
            compose.waitForIdle()
            clicks++
        }
        assertTrue("a second page shows after More", clicks >= 1)
        assertTrue(exists("+ New project"))
        assertTrue(!exists("All projects"))
        // More after the last page wraps to the first.
        popUpAction("More").performClick()
        waitForText("All projects")
        // Picking a project on a later page, then opening the pop-up again, opens on the page that holds it.
        while (!exists("Project 40") && clicks < 80) {
            popUpAction("More").performClick()
            compose.waitForIdle()
            clicks++
        }
        popUpAction("Project 40").performClick()
        waitForText("Project 40 ▾")
        openSwitcher("Project 40 ▾")
        popUpAction("Project 40").assertIsSelected()
        assertTrue(!exists("All projects"))
        // Cancel closes without a change.
        popUpAction("Cancel").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { !popUpOpen() }
        compose.onNodeWithText("Project 40 ▾").assertExists()
    }
}
