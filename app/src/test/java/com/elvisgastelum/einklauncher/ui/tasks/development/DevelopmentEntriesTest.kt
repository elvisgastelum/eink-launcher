package com.elvisgastelum.einklauncher.ui.tasks.development

import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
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
    fun tabsShareOneLineWithANarrowerGapAndWrapOnlyWhenEvenTheLeastDoesNotFit() {
        fun places(maxWidth: Int) = tabPlaces(widths = listOf(50, 60, 70), maxWidth = maxWidth, gap = 24, leastGap = 8)
        assertEquals(listOf(TabPlace(0, 0), TabPlace(74, 0), TabPlace(158, 0)), places(maxWidth = 400))
        assertEquals(listOf(TabPlace(0, 0), TabPlace(60, 0), TabPlace(130, 0)), places(maxWidth = 200))
        assertEquals(listOf(TabPlace(0, 0), TabPlace(74, 0), TabPlace(0, 1)), places(maxWidth = 190))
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
