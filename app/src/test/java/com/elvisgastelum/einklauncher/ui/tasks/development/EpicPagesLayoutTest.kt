package com.elvisgastelum.einklauncher.ui.tasks.development

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.data.tasks.TasksDataStore
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.ui.components.POP_UP_TAG
import com.elvisgastelum.einklauncher.ui.components.PopUpHost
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
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The epic pages' layout (MVP-131) on a 360 × 640 dp phone with real text measuring, at M and XL: the four tabs are 48 dp
 * targets side by side, long names keep their numbers and Back on the screen, and every task menu item can be reached.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp")
class EpicPagesLayoutTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tmp = TemporaryFolder()

    private val clock: Clock = Clock.fixed(Instant.parse("2026-12-10T10:00:00Z"), ZoneOffset.UTC)
    private val zone: ZoneId = ZoneOffset.UTC
    private val job = Job()
    private val repository = lazy {
        TasksRepository(
            TasksDataStore.create(CoroutineScope(Dispatchers.IO + job), File(tmp.root, "tasks.preferences_pb")),
            clock,
            { zone },
            { Locale.US },
        )
    }
    private val longProject = "Platform rebuild with the hub and the whole launcher stack"
    private val longEpic = "Hub launch with the pin page the dots the report and more"

    @After
    fun tearDown() {
        runBlocking { job.cancelAndJoin() }
    }

    private fun show(size: TextSize, project: String = "Work") {
        val work = runBlocking { repository.value.createProject(project, ProjectType.DEVELOPMENT)!! }
        seed(work)
        compose.setContent {
            EInkTheme(textSize = size) {
                PopUpHost {
                    TasksRoute(repository.value, onClose = {}, locale = Locale.US, zone = zone)
                }
            }
        }
        waitFor { found(hasText("Inbox ▾")) }
        compose.onNodeWithText("Inbox ▾").performClick()
        waitFor { found(hasTestTag(POP_UP_TAG)) }
        compose.onNode(inPopUp(project.take(12), substring = true) and hasClickAction()).performClick()
        waitFor { found(hasText(project.take(12), substring = true) and hasText("▾", substring = true)) }
    }

    /** Two epics, the long-named one with 5 + 3 Backlog points and a to-do task, and a plain task. */
    private fun seed(work: Long) = runBlocking {
        val repo = repository.value
        val epic = repo.createEpic(work, longEpic)!!
        listOf("Draft" to 5, "Review" to 3).forEach { (text, points) ->
            val id = repo.add(text = text, projectId = work, state = DevelopmentState.BACKLOG, epicId = epic)!!
            repo.setEffort(id, points)
        }
        val plan = repo.add(text = "Plan", projectId = work, state = DevelopmentState.TO_DO, epicId = epic)!!
        repo.setEffort(plan, 13)
    }

    private fun inPopUp(label: String, substring: Boolean = false) =
        hasText(label, substring = substring) and hasAnyAncestor(hasTestTag(POP_UP_TAG))

    private fun found(matcher: SemanticsMatcher) = compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()

    private fun waitFor(condition: () -> Boolean) = compose.waitUntil(timeoutMillis = 5_000, condition)

    private fun boundsOf(matcher: SemanticsMatcher): Rect = compose.onNode(matcher).fetchSemanticsNode().boundsInRoot

    private fun assertInside(label: String, bounds: Rect) {
        val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue("$label $bounds is not inside $screen", bounds.left >= 0f && bounds.top >= 0f &&
            bounds.right <= screen.right + 1f && bounds.bottom <= screen.bottom + 1f)
    }

    private fun assertShown(label: String) {
        waitFor { found(hasText(label)) }
        assertInside(label, boundsOf(hasText(label)))
    }

    private fun tab(label: String) = hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    private fun tabsAre48DpTargetsSideBySide(size: TextSize) {
        show(size)
        val min = with(compose.density) { 48.dp.toPx() }
        val tabs = listOf("All", "Epics", "Today", "This week").map { label ->
            waitFor { found(tab(label)) }
            boundsOf(tab(label)).also {
                assertTrue("$label is ${it.width} x ${it.height} px", it.width >= min - 1f && it.height >= min - 1f)
                assertInside(label, it)
            }
        }
        // One line when they fit; a tab that does not goes on whole under them.
        for (a in tabs.indices) for (b in a + 1 until tabs.size) {
            assertFalse("${tabs[a]} overlaps ${tabs[b]}", tabs[a].deflate(1f).overlaps(tabs[b].deflate(1f)))
        }
    }

    private fun longNamesKeepTheirNumbersOnScreen(size: TextSize) {
        show(size, project = longProject)
        waitFor { found(tab("Epics")) }
        compose.onNode(tab("Epics")).performClick()
        waitFor { found(hasText("+ New epic")) }
        assertShown("+ New epic")
        waitFor { found(hasText("0 of 21 pts", substring = true)) }
        assertInside("epic line", boundsOf(hasText("0 of 21 pts", substring = true)))
        compose.onNode(hasText(longEpic.take(12), substring = true)).performClick()
        listOf("21 pts", "Back", "Planned", "Total").forEach(::assertShown)
        assertInside("Left", boundsOf(hasText("Left")))
        assertInside("Backlog", boundsOf(hasTestTag(BACKLOG_LINK_TAG)))
        compose.onNodeWithTag(BACKLOG_LINK_TAG).performClick()
        waitFor { found(hasText("Add to Backlog")) }
        assertShown("8 pts")
        assertShown("Back")
    }

    private fun everyTaskMenuItemIsReachable(size: TextSize) {
        show(size)
        waitFor { found(hasText("Plan")) }
        compose.onNodeWithText("Plan").performTouchInput { longClick() }
        waitFor { found(hasTestTag(POP_UP_TAG)) }
        listOf("Start task", "Move to…", "Effort…", "Epic…", "Edit", "Set date", "Priority", "Delete").forEach { label ->
            var turns = 0
            while (!found(inPopUp(label)) && found(inPopUp("More")) && turns++ < 4) {
                compose.onNode(inPopUp("More") and hasClickAction()).performClick()
                compose.waitForIdle()
            }
            assertTrue("$label is on no page of the menu", found(inPopUp(label)))
            assertInside(label, boundsOf(inPopUp(label)))
            assertTrue("Cancel is not shown with $label", found(inPopUp("Cancel")))
            assertInside("Cancel", boundsOf(inPopUp("Cancel")))
        }
    }

    @Test
    fun atMTheFourTabsAre48DpTargetsInsideTheScreenAndDoNotOverlap() = tabsAre48DpTargetsSideBySide(TextSize.M)

    @Test
    fun atXlTheFourTabsAre48DpTargetsInsideTheScreenAndDoNotOverlap() = tabsAre48DpTargetsSideBySide(TextSize.XL)

    @Test
    fun atMLongNamesKeepTheNumbersAndBackOnTheScreen() = longNamesKeepTheirNumbersOnScreen(TextSize.M)

    @Test
    fun atXlLongNamesKeepTheNumbersAndBackOnTheScreen() = longNamesKeepTheirNumbersOnScreen(TextSize.XL)

    @Test
    fun atMEveryItemOfTheTaskMenuIsReachableWithCancelShown() = everyTaskMenuItemIsReachable(TextSize.M)

    @Test
    fun atXlEveryItemOfTheTaskMenuIsReachableWithCancelShown() = everyTaskMenuItemIsReachable(TextSize.XL)
}
