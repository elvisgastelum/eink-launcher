package com.elvisgastelum.einklauncher.ui.tasks.development

import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
import com.elvisgastelum.einklauncher.domain.tasks.EffortRate
import com.elvisgastelum.einklauncher.domain.tasks.Epic
import com.elvisgastelum.einklauncher.domain.tasks.EpicRules
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority
import com.elvisgastelum.einklauncher.ui.tasks.TabPlace
import com.elvisgastelum.einklauncher.ui.tasks.tabPlaces
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

/** What a Development project's list and Backlog page hold, and how their entries stay together across pages. */
class DevelopmentEntriesTest {
    private fun task(id: Long, state: DevelopmentState?, priority: TaskPriority = TaskPriority.MEDIUM, done: Boolean = false) =
        Task(
            id = id, text = "T$id", priority = priority, order = id,
            doneAt = if (done) Instant.parse("2026-12-10T10:00:00Z") else null, projectId = 5L, state = state,
        )

    private fun describe(entries: List<DevelopmentEntry>) = entries.map {
        when (it) {
            is DevelopmentEntry.Header -> "# ${it.label}"
            is DevelopmentEntry.Item -> "${it.title} (${it.state.label()}, ${it.subtitle})"
            is DevelopmentEntry.Note -> "${it.note} / ${it.prompt}"
            is DevelopmentEntry.BacklogLink -> backlogLinkLabel(it.count)
            is DevelopmentEntry.EpicRow -> "epic ${it.epic.name}: ${it.summary}, ${it.progress.done}/${it.progress.planned}"
            DevelopmentEntry.NewEpic -> "new epic"
            is DevelopmentEntry.Goal -> it.text
            is DevelopmentEntry.Progress -> "bar ${it.done}/${it.planned}"
            is DevelopmentEntry.Value -> "${it.label}: ${it.value}"
        }
    }

    @Test
    fun theListHasItsFourSectionsWithTasksThenTheBacklogRow() {
        val tasks = listOf(
            task(1, DevelopmentState.TO_DO),
            task(2, DevelopmentState.IN_PROGRESS, TaskPriority.LOW),
            task(3, DevelopmentState.IN_PROGRESS, TaskPriority.HIGH),
            task(4, DevelopmentState.BACKLOG),
            task(5, DevelopmentState.BACKLOG),
            task(6, null, done = true),
            task(7, null),
        )
        val entries = listEntries(tasks, { it.text }, { "due ${it.id}" })
        assertEquals(
            listOf(
                "# In progress", "T3 (In progress, due 3)", "T2 (In progress, due 2)",
                "# To do", "T1 (To do, due 1)", "T7 (To do, due 7)",
                "# Done", "T6 (Done, due 6)",
                "Backlog · 2",
            ),
            describe(entries),
        )
    }

    @Test
    fun anEmptyListSaysSoAndStillLinksTheBacklog() {
        assertEquals(
            listOf("Nothing to do. / Type above to add a task.", "Backlog · 1"),
            describe(listEntries(listOf(task(1, DevelopmentState.BACKLOG)), { it.text }, { null })),
        )
    }

    @Test
    fun theBacklogPutsEveryTaskUnderNoEpicInPriorityOrder() {
        val tasks = listOf(
            task(1, DevelopmentState.BACKLOG, TaskPriority.LOW),
            task(2, DevelopmentState.TO_DO),
            task(3, DevelopmentState.BACKLOG, TaskPriority.HIGH),
        )
        assertEquals(
            listOf("# No epic", "T3 (Backlog, null)", "T1 (Backlog, null)"),
            describe(backlogEntries(tasks, { it.text }, { null })),
        )
        assertEquals(
            listOf("Nothing in the Backlog. / Type above to add a task."),
            describe(backlogEntries(listOf(task(2, DevelopmentState.TO_DO)), { it.text }, { null })),
        )
    }

    @Test
    fun theBacklogGroupsByEpicWithPointsAndAMissingEpicIsNoEpic() {
        val epics = listOf(Epic(1, "Hub launch"), Epic(2, "Empty"), Epic(3, "Docs"))
        val tasks = listOf(
            task(1, DevelopmentState.BACKLOG).copy(epicId = 3),
            task(2, DevelopmentState.BACKLOG).copy(epicId = 1, effort = 3),
            task(3, DevelopmentState.BACKLOG).copy(epicId = 1, effort = 5),
            task(4, DevelopmentState.BACKLOG).copy(epicId = 9),
            task(5, DevelopmentState.TO_DO).copy(epicId = 2, effort = 5),
        )
        val entries = backlogEntries(tasks, { it.text }, { null }, epics = epics)
        assertEquals(
            listOf(
                "# Hub launch", "T2 (Backlog, null)", "T3 (Backlog, null)", "# Docs", "T1 (Backlog, null)",
                "# No epic", "T4 (Backlog, null)",
            ),
            describe(entries),
        )
        assertEquals(listOf("8 pts", null, null), entries.filterIsInstance<DevelopmentEntry.Header>().map { it.value })
    }

    private val now = Instant.parse("2026-12-10T10:00:00Z")
    private val rate = EffortRate(minutes = 40, points = 1, taskCount = 12)

    /** The design's Hub launch: 34 points planned, 21 done, 580 minutes spent, two tasks in the Backlog. */
    private val hubTasks = listOf(
        task(1, DevelopmentState.DONE, done = true).copy(epicId = 1, effort = 13, spentMinutes = 400),
        task(2, DevelopmentState.DONE, done = true).copy(epicId = 1, effort = 8, spentMinutes = 142),
        task(3, DevelopmentState.IN_PROGRESS).copy(epicId = 1, effort = 5, startedAt = now.minusSeconds(38 * 60)),
        task(4, DevelopmentState.BACKLOG).copy(epicId = 1, effort = 3),
        task(5, DevelopmentState.BACKLOG).copy(epicId = 1, effort = 5),
    )

    @Test
    fun theEpicsTabListsEachEpicInOrderThenNewEpic() {
        val epics = listOf(Epic(1, "Hub launch"), Epic(2, "Gestures"), Epic(3, "New"))
        val done = task(6, DevelopmentState.DONE, done = true).copy(epicId = 2, effort = 13, spentMinutes = 495)
        assertEquals(
            listOf(
                "epic Hub launch: 21 of 34 pts · 9 h 40 m spent · ≈ 9 h left, 21/34",
                "epic Gestures: 13 of 13 pts · done · 8 h 15 m spent, 13/13",
                "epic New: No points planned · 0 m spent, 0/0",
                "new epic",
            ),
            describe(epicListEntries(epics, hubTasks + done, rate, now)),
        )
        assertEquals(
            listOf("No epics yet. / An epic groups tasks toward one goal.", "new epic"),
            describe(epicListEntries(emptyList(), hubTasks, rate, now)),
        )
    }

    @Test
    fun anEpicsPageHasItsGoalItsNumbersItsTasksByStateAndItsBacklog() {
        val epic = Epic(1, name = "Hub launch", goal = "edit files.")
        val totals = EpicRules.totals(hubTasks, rate, now)
        assertEquals(
            listOf(
                "Goal: edit files.", "bar 21/34", "Planned: 34 pts", "Done: 21 pts", "Spent: 9 h 40 m", "Left: ≈ 9 h",
                "Total: ≈ 18 h 40 m",
                "# In progress", "T3 (In progress, null)",
                "# Done", "T1 (Done, null)", "T2 (Done, null)",
                "Backlog · 2",
            ),
            describe(epicPageEntries(epic, hubTasks, totals, { it.text }, subtitle = { null }, timerTag = { null })),
        )
    }

    @Test
    fun theNumbersOfAnEpicWithNothingPlannedOrNothingLeft() {
        fun values(vararg tasks: Task) = epicValues(EpicRules.totals(tasks.toList(), rate, now)).map { it.second }
        assertEquals(listOf("0 pts", "0 pts", "15 m", "–", "–"), values(task(1, null).copy(spentMinutes = 15)))
        assertEquals(
            listOf("1 pt", "1 pt", "1 h", "0 m", "1 h"),
            values(task(1, null, done = true).copy(effort = 1, spentMinutes = 60)),
        )
    }

    @Test
    fun tabsShareOneLineWithANarrowerGapAndWrapOnlyWhenEvenTheLeastDoesNotFit() {
        fun places(maxWidth: Int) = tabPlaces(widths = listOf(50, 60, 70), maxWidth = maxWidth, gap = 24, leastGap = 8)
        assertEquals(listOf(TabPlace(x = 0, line = 0), TabPlace(x = 74, line = 0), TabPlace(x = 158, line = 0)), places(maxWidth = 400))
        assertEquals(listOf(TabPlace(x = 0, line = 0), TabPlace(x = 60, line = 0), TabPlace(x = 130, line = 0)), places(maxWidth = 200))
        assertEquals(listOf(TabPlace(x = 0, line = 0), TabPlace(x = 74, line = 0), TabPlace(x = 0, line = 1)), places(maxWidth = 190))
    }

    @Test
    fun aHeaderStaysOnThePageOfTheEntryUnderIt() {
        val entries = listEntries(
            listOf(task(1, DevelopmentState.IN_PROGRESS), task(2, DevelopmentState.IN_PROGRESS), task(3, null)),
            { it.text },
            { null },
        )
        // # In progress, T1, T2, # To do, T3, Backlog · 0
        assertEquals(listOf(listOf(0, 1), listOf(2), listOf(3, 4), listOf(5)), entryBlocks(entries))
        // A header with nothing under it (never built, but safe) is a block of its own.
        assertEquals(listOf(listOf(0)), entryBlocks(listOf(DevelopmentEntry.Header("X"))))
    }

    @Test
    fun theGenericBlocksFollowTheGivenHeaderRule() {
        // 0 and 3 are headers: each goes with the entry after it; a last header has nothing after it.
        val entries = listOf("#", "a", "b", "#", "c", "#")

        assertEquals(
            listOf(listOf(0, 1), listOf(2), listOf(3, 4), listOf(5)),
            headerBlocks(entries) { it == "#" },
        )
        assertEquals(listOf(listOf(0), listOf(1)), headerBlocks(listOf("a", "b")) { false })
        assertEquals(emptyList<List<Int>>(), headerBlocks(emptyList<String>()) { true })
    }
}
