package com.elvisgastelum.einklauncher.ui.tasks.development

import com.elvisgastelum.einklauncher.domain.tasks.EffortRate
import com.elvisgastelum.einklauncher.domain.tasks.EffortSummary
import com.elvisgastelum.einklauncher.domain.tasks.Epic
import com.elvisgastelum.einklauncher.domain.tasks.FinishedEffort
import com.elvisgastelum.einklauncher.domain.tasks.GroupSummary
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority
import org.junit.Assert.assertEquals
import org.junit.Test

/** What the Stats page lists (MVP-130): the numbers' wording, the rows of each tab and the rate note. */
class StatsEntriesTest {
    private val learned = EffortRate(minutes = 480, points = 12, taskCount = 12)

    private fun finished(id: Long, title: String, planned: Int, spent: Int, priority: TaskPriority = TaskPriority.MEDIUM) =
        FinishedEffort(Task(id = id, text = title, order = id, priority = priority), planned = planned, spent = spent)

    private val design = EffortSummary(
        listOf(
            finished(1, "Idle stop", planned = 8, spent = 13),
            finished(2, "Fix the page dots", planned = 3, spent = 5),
            finished(3, "Weekly report", planned = 2, spent = 2),
            finished(4, "Hub PIN page", planned = 5, spent = 3),
        ),
    )

    private val learnedNote = StatsEntry.Note("The rate comes from your last 12 finished tasks that have time.")

    private fun value(label: String, value: String) = StatsEntry.Value(label = label, value = value)

    @Test
    fun theDesignMonthHasItsNumbersItsFinishedRowsAndTheRateNote() {
        assertEquals(
            listOf(
                value(label = "Planned", value = "18 pts"),
                value(label = "Spent", value = "23 pts"),
                value(label = "Difference", value = "+28%"),
                value(label = "Your rate", value = "1 pt ≈ 40 min"),
                StatsEntry.FinishedHeader,
                StatsEntry.Finished(taskId = 1, title = "Idle stop", value = "8 → 13"),
                StatsEntry.Finished(taskId = 2, title = "Fix the page dots", value = "3 → 5"),
                StatsEntry.Finished(taskId = 3, title = "Weekly report", value = "2 → 2"),
                StatsEntry.Finished(taskId = 4, title = "Hub PIN page", value = "5 → 3"),
                learnedNote,
            ),
            monthEntries(design, rate = EffortRate(minutes = 40, points = 1, taskCount = 12)),
        )
    }

    @Test
    fun aFinishedTaskShowsItsTitleAsTheListDoes() {
        val summary = EffortSummary(listOf(finished(1, "Ship it", planned = 1, spent = 1, TaskPriority.HIGH)))

        val row = monthEntries(summary, learned).filterIsInstance<StatsEntry.Finished>().single()

        assertEquals("! Ship it", row.title)
        assertEquals("1 → 1", row.value)
    }

    @Test
    fun aSinglePointIsOnePtAndTheRateRoundsLikeTheTaskPage() {
        val summary = EffortSummary(listOf(finished(1, "A", planned = 1, spent = 1)))

        val entries = monthEntries(summary, EffortRate(minutes = 72, points = 1, taskCount = 6))

        assertEquals(value(label = "Planned", value = "1 pt"), entries[0])
        assertEquals(value(label = "Spent", value = "1 pt"), entries[1])
        assertEquals(value(label = "Difference", value = "0%"), entries[2])
        assertEquals(value(label = "Your rate", value = "1 pt ≈ 1 h 12 min"), entries[3])
    }

    @Test
    fun spentBelowPlannedIsAMinusWithTheMathematicalMinusSign() {
        val summary = EffortSummary(listOf(finished(1, "A", planned = 8, spent = 5)))

        // (5 - 8) / 8 = -37.5%, a half going away from zero.
        assertEquals(value(label = "Difference", value = "−38%"), monthEntries(summary, learned)[2])
    }

    @Test
    fun anEmptyMonthShowsZeroPointsADashAndTheNote() {
        assertEquals(
            listOf(
                value(label = "Planned", value = "0 pts"),
                value(label = "Spent", value = "0 pts"),
                value(label = "Difference", value = "–"),
                value(label = "Your rate", value = "1 pt ≈ 40 min"),
                StatsEntry.Note("No finished tasks with effort and time this month."),
                learnedNote,
            ),
            monthEntries(EffortSummary(emptyList()), EffortRate(minutes = 40, points = 1, taskCount = 12)),
        )
    }

    @Test
    fun aRateNotLearnedYetSaysWhatItNeeds() {
        val rate = EffortRate(minutes = 60, points = 1, taskCount = 3)

        val entries = monthEntries(design, rate)

        assertEquals(value(label = "Your rate", value = "1 pt ≈ 1 h"), entries[3])
        assertEquals(
            StatsEntry.Note("1 pt is 1 h until 5 finished tasks have effort and time: 3 so far."),
            entries.last(),
        )
    }

    @Test
    fun byEpicWithOneNoEpicGroupHasTheRateFirstThenTheGroup() {
        assertEquals(
            listOf(
                value(label = "Your rate", value = "1 pt ≈ 40 min"),
                StatsEntry.Group("No epic"),
                value(label = "Planned", value = "18 pts"),
                value(label = "Spent", value = "23 pts"),
                value(label = "Difference", value = "+28%"),
                StatsEntry.FinishedHeader,
                StatsEntry.Finished(taskId = 1, title = "Idle stop", value = "8 → 13"),
                StatsEntry.Finished(taskId = 2, title = "Fix the page dots", value = "3 → 5"),
                StatsEntry.Finished(taskId = 3, title = "Weekly report", value = "2 → 2"),
                StatsEntry.Finished(taskId = 4, title = "Hub PIN page", value = "5 → 3"),
                learnedNote,
            ),
            epicEntries(
                listOf(GroupSummary<Epic?>(null, design)),
                EffortRate(minutes = 40, points = 1, taskCount = 12),
            ),
        )
    }

    @Test
    fun byEpicListsEachGroupInOrderAndAnEmptyOneSaysSo() {
        val groups = listOf(
            GroupSummary<Epic?>(Epic(1, "Hub launch"), EffortSummary(listOf(finished(1, "Pin", planned = 2, spent = 3)))),
            GroupSummary<Epic?>(Epic(2, "Gestures"), EffortSummary(emptyList())),
            GroupSummary<Epic?>(null, EffortSummary(listOf(finished(2, "Loose", planned = 3, spent = 3)))),
        )

        assertEquals(
            listOf(
                value(label = "Your rate", value = "1 pt ≈ 40 min"),
                StatsEntry.Group("Hub launch"),
                value(label = "Planned", value = "2 pts"),
                value(label = "Spent", value = "3 pts"),
                value(label = "Difference", value = "+50%"),
                StatsEntry.FinishedHeader,
                StatsEntry.Finished(taskId = 1, title = "Pin", value = "2 → 3"),
                StatsEntry.Group("Gestures"),
                value(label = "Planned", value = "0 pts"),
                value(label = "Spent", value = "0 pts"),
                value(label = "Difference", value = "–"),
                StatsEntry.Note("No finished tasks with effort and time."),
                StatsEntry.Group("No epic"),
                value(label = "Planned", value = "3 pts"),
                value(label = "Spent", value = "3 pts"),
                value(label = "Difference", value = "0%"),
                StatsEntry.FinishedHeader,
                StatsEntry.Finished(taskId = 2, title = "Loose", value = "3 → 3"),
                learnedNote,
            ),
            epicEntries(groups, EffortRate(minutes = 40, points = 1, taskCount = 12)),
        )
    }

    @Test
    fun byEpicWithARateNotLearnedEndsWithTheNeedNote() {
        val entries = epicEntries(listOf(GroupSummary<Epic?>(null, design)), EffortRate(minutes = 60, points = 1, taskCount = 4))

        assertEquals(
            StatsEntry.Note("1 pt is 1 h until 5 finished tasks have effort and time: 4 so far."),
            entries.last(),
        )
    }

    @Test
    fun theTabsAreLabelledLikeTheTaskTabs() {
        assertEquals(listOf("This month", "By epic"), StatsTab.entries.map { it.label })
    }
}
