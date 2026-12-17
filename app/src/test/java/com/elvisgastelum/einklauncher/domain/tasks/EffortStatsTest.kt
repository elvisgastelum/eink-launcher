package com.elvisgastelum.einklauncher.domain.tasks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.WeekFields

/** What finished tasks took (MVP-130): the learned rate, the points spent, and the summaries by month and group. */
class EffortStatsTest {
    private val project = 5L
    private val base: Instant = Instant.parse("2026-11-01T10:00:00Z")
    private val calendar = TaskCalendar(LocalDate.of(2026, 12, 10), WeekFields.ISO)
    private val utc: ZoneId = ZoneId.of("UTC")

    /** A finished task; [day] orders the done times (a higher day is newer). */
    private fun done(
        id: Long,
        effort: Int? = 1,
        minutes: Int = 60,
        day: Long = id,
        projectId: Long = project,
        text: String = "task $id",
        group: String? = null,
        doneAt: Instant? = base.plusSeconds(day * 86_400),
    ) = Task(
        id = id,
        text = text,
        order = id,
        doneAt = doneAt,
        projectId = projectId,
        effort = effort,
        spentMinutes = minutes,
        group = group,
    )

    private fun rate(minutes: Long, points: Long, taskCount: Int = 5) =
        EffortRate(minutes = minutes, points = points, taskCount = taskCount)

    private val rate60 = rate(minutes = 60, points = 1, taskCount = 0)

    private fun spent(minutes: Int, rate: EffortRate = rate60): Int? = EffortStats.spentEffort(minutes, rate)

    @Test
    fun noTasksGiveTheDefaultRateNotLearned() {
        val result = EffortStats.rate(emptyList(), project)

        assertEquals(EffortRate(minutes = 60, points = 1, taskCount = 0), result)
        assertFalse(result.isLearned)
        assertEquals(60, result.minutesPerPoint)
    }

    @Test
    fun fourCountingTasksStillGiveTheDefaultRate() {
        val tasks = (1L..4L).map { done(it, effort = 2, minutes = 10) }

        val result = EffortStats.rate(tasks, project)

        assertEquals(EffortRate(minutes = 60, points = 1, taskCount = 4), result)
        assertFalse(result.isLearned)
    }

    @Test
    fun fiveCountingTasksLearnTheRate() {
        val tasks = (1L..5L).map { done(it, effort = 2, minutes = 10) }

        val result = EffortStats.rate(tasks, project)

        assertEquals(EffortRate(minutes = 50, points = 10, taskCount = 5), result)
        assertTrue(result.isLearned)
        assertEquals(5, result.minutesPerPoint)
    }

    @Test
    fun rateIsTotalMinutesOverTotalPointsNotTheMeanOfRatios() {
        // Ratios 100 and 10 per point: the mean of ratios would be 28; total over total is 620 / 53.
        val tasks = listOf(
            done(1, effort = 1, minutes = 100),
            done(2, effort = 13, minutes = 130),
            done(3, effort = 13, minutes = 130),
            done(4, effort = 13, minutes = 130),
            done(5, effort = 13, minutes = 130),
        )

        val result = EffortStats.rate(tasks, project)

        assertEquals(EffortRate(minutes = 620, points = 53, taskCount = 5), result)
        assertEquals(12, result.minutesPerPoint)
    }

    @Test
    fun rateTakesTheTwelveNewestAndLeavesTheOldestOutWhateverTheListOrder() {
        val oldest = done(100, effort = 13, minutes = 1300, day = 0)
        val twelve = (1L..12L).map { done(it, effort = 1, minutes = 60, day = it) }
        val shuffled = (twelve + oldest).shuffled(java.util.Random(7))

        assertEquals(EffortRate(minutes = 720, points = 12, taskCount = 12), EffortStats.rate(shuffled, project))
        assertEquals(EffortRate(minutes = 720, points = 12, taskCount = 12), EffortStats.rate(twelve, project))
    }

    @Test
    fun theThirteenthNewestDoesNotCountButAnOlderOneDoesWhenAnotherIsMissing() {
        val twelve = (1L..12L).map { done(it, effort = 1, minutes = 60, day = it) }
        val oldest = done(100, effort = 13, minutes = 1300, day = 0)

        val withoutOne = EffortStats.rate((twelve.drop(1) + oldest).shuffled(java.util.Random(3)), project)

        assertEquals(EffortRate(minutes = 660 + 1300, points = 11 + 13, taskCount = 12), withoutOne)
    }

    @Test
    fun tasksThatDoNotCountAreLeftOutAndDoNotUseUpTheTwelve() {
        val counting = (1L..12L).map { done(it, effort = 2, minutes = 20, day = it) }
        val ignored = listOf(
            done(20, effort = 13, minutes = 999, day = 40, doneAt = null),
            done(21, effort = null, minutes = 999, day = 41),
            done(22, effort = 13, minutes = 0, day = 42),
            done(23, effort = 4, minutes = 999, day = 43),
            done(24, effort = 13, minutes = 999, day = 44, projectId = 9L),
        )

        val result = EffortStats.rate(ignored + counting, project)

        assertEquals(EffortRate(minutes = 240, points = 24, taskCount = 12), result)
    }

    @Test
    fun countsNeedsDoneEffortOnTheScaleAndMinutes() {
        assertTrue(EffortStats.counts(done(1, effort = 13, minutes = 1)))
        assertFalse(EffortStats.counts(done(1, doneAt = null)))
        assertFalse(EffortStats.counts(done(1, effort = null)))
        assertFalse(EffortStats.counts(done(1, effort = 4)))
        assertFalse(EffortStats.counts(done(1, minutes = 0)))
    }

    @Test
    fun minutesPerPointRoundsHalfUpAndIsAtLeastOne() {
        assertEquals(1, rate(minutes = 1, points = 10).minutesPerPoint)
        assertEquals(3, rate(minutes = 5, points = 2).minutesPerPoint)
        assertEquals(2, rate(minutes = 29, points = 14).minutesPerPoint)
        assertEquals(33, rate(minutes = 100, points = 3).minutesPerPoint)
    }

    @Test
    fun spentEffortRoundsToTheNearestPointAtRateSixty() {
        assertEquals(1, spent(1))
        assertEquals(1, spent(60))
        assertEquals(1, spent(89))
        assertEquals(2, spent(90))
        assertEquals(3, spent(150))
        assertEquals(5, spent(240))
        assertEquals(3, spent(239))
        assertEquals(8, spent(390))
        assertEquals(5, spent(389))
        assertEquals(13, spent(630))
        assertEquals(8, spent(629))
        assertEquals(13, spent(780))
        assertEquals(13, spent(999_999))
        assertNull(spent(0))
        assertNull(spent(-5))
    }

    @Test
    fun spentEffortTiesAreExactAtANonWholeRate() {
        val third = rate(minutes = 100, points = 3)

        assertEquals(1, spent(49, third))
        assertEquals(2, spent(50, third))
        assertEquals(8, spent(349, third))
        assertEquals(13, spent(350, third))
    }

    @Test
    fun spentEffortAtRateFortyGivesTwoForSeventyTwoMinutes() {
        assertEquals(2, spent(72, rate(minutes = 40, points = 1)))
    }

    /** The design's numbers: rate 40 min per point, learned, with these four finished this month. */
    private val designTasks: List<Task> = listOf(
        done(1, effort = 5, minutes = 160, day = 1),
        done(2, effort = 5, minutes = 160, day = 2),
        done(3, effort = 5, minutes = 160, day = 3),
        done(4, effort = 5, minutes = 120, day = 36, text = "Hub PIN page", doneAt = Instant.parse("2026-12-02T10:00:00Z")),
        done(5, effort = 2, minutes = 80, day = 37, text = "Weekly report", doneAt = Instant.parse("2026-12-04T10:00:00Z")),
        done(6, effort = 3, minutes = 200, day = 38, text = "Fix the page dots", doneAt = Instant.parse("2026-12-06T10:00:00Z")),
        done(7, effort = 8, minutes = 440, day = 39, text = "Idle stop", doneAt = Instant.parse("2026-12-08T10:00:00Z")),
    )

    @Test
    fun theDesignsRateIsFortyMinutesAPointAndLearned() {
        val result = EffortStats.rate(designTasks, project)

        assertEquals(EffortRate(minutes = 1320, points = 33, taskCount = 7), result)
        assertTrue(result.isLearned)
        assertEquals(40, result.minutesPerPoint)
    }

    @Test
    fun thisMonthGivesTheDesignsNumbersAtTheProjectsRate() {
        val result = EffortStats.thisMonth(designTasks, project, calendar, utc)

        assertEquals(
            listOf("Idle stop" to 13, "Fix the page dots" to 5, "Weekly report" to 2, "Hub PIN page" to 3),
            result.finished.map { it.task.text to it.spent },
        )
        assertEquals(listOf(8, 3, 2, 5), result.finished.map { it.planned })
        assertEquals(18, result.planned)
        assertEquals(23, result.spent)
        assertEquals(28, result.differencePercent)
    }

    @Test
    fun summaryListsEveryCountingTaskNewestFirst() {
        val result = EffortStats.summary(designTasks, project)

        assertEquals(listOf(7L, 6L, 5L, 4L, 3L, 2L, 1L), result.finished.map { it.task.id })
        assertEquals(listOf(5, 5, 5), result.finished.takeLast(3).map { it.spent })
    }

    @Test
    fun summaryIgnoresOtherProjectsAndTasksThatDoNotCount() {
        val tasks = listOf(
            done(1, projectId = 9L),
            done(2, effort = null),
            done(3, doneAt = null),
            done(4),
        )

        assertEquals(listOf(4L), EffortStats.summary(tasks, project).finished.map { it.task.id })
    }

    @Test
    fun theMonthsSummaryUsesTheProjectsRateNotOneFromTheMonth() {
        // Seven earlier tasks at 10 minutes a point; the one this month took 60 minutes for 1 point.
        val earlier = (1L..7L).map { done(it, effort = 1, minutes = 10, day = it) }
        val month = done(8, effort = 1, minutes = 60, doneAt = Instant.parse("2026-12-05T10:00:00Z"))

        val result = EffortStats.thisMonth(earlier + month, project, calendar, utc)

        // Rate: 130 / 8 = 16.25 per point, so 60 minutes is 3.7 points: 3. Recomputed from the month alone it would be 1.
        assertEquals(3, result.spent)
    }

    @Test
    fun nothingFinishedGivesZeroTotalsAndNoPercent() {
        val result = EffortStats.summary(emptyList(), project)

        assertTrue(result.finished.isEmpty())
        assertEquals(0, result.planned)
        assertEquals(0, result.spent)
        assertNull(result.differencePercent)
    }

    @Test
    fun differencePercentRoundsHalvesAwayFromZero() {
        fun summary(planned: Int, spent: Int) = EffortSummary(listOf(FinishedEffort(done(1), planned = planned, spent = spent)))

        assertEquals(13, summary(planned = 8, spent = 9).differencePercent)
        assertEquals(-13, summary(planned = 8, spent = 7).differencePercent)
        assertEquals(-33, summary(planned = 3, spent = 2).differencePercent)
        assertEquals(0, summary(planned = 5, spent = 5).differencePercent)
        assertEquals(28, summary(planned = 18, spent = 23).differencePercent)
    }

    @Test
    fun byGroupGivesOneSummaryPerGroupInOrderAlsoWhenEmpty() {
        val tasks = (1L..5L).map { done(it, effort = 1, minutes = 60, group = if (it % 2L == 0L) "A" else null) } +
            done(6, effort = 1, minutes = 60, group = "B")

        val result = EffortStats.byGroup(tasks, project, groups = listOf("A", null, "Z")) { it.group }

        assertEquals(listOf("A", null, "Z"), result.map { it.group })
        assertEquals(listOf(listOf(4L, 2L), listOf(5L, 3L, 1L), emptyList<Long>()), result.map { g -> g.summary.finished.map { it.task.id } })
        assertEquals(0, result[2].summary.planned)
        assertNull(result[2].summary.differencePercent)
    }

    private fun monthIds(zone: String, vararg times: String): List<Long> {
        val tasks = times.mapIndexed { i, time -> done(i + 1L, doneAt = Instant.parse(time)) }

        return EffortStats.thisMonth(tasks, project, calendar, ZoneId.of(zone)).finished.map { it.task.id }.sorted()
    }

    @Test
    fun theMonthBeginsAndEndsAtLocalMidnightInMexicoCity() {
        val ids = monthIds(
            "America/Mexico_City",
            "2026-12-01T05:59:59Z",
            "2026-12-01T06:00:00Z",
            "2027-01-01T05:59:59Z",
            "2027-01-01T06:00:00Z",
        )

        assertEquals(listOf(2L, 3L), ids)
    }

    @Test
    fun theMonthBeginsAndEndsAtLocalMidnightInTokyo() {
        val ids = monthIds(
            "Asia/Tokyo",
            "2026-11-30T14:59:59Z",
            "2026-11-30T15:00:00Z",
            "2026-12-31T14:59:59Z",
            "2026-12-31T15:00:00Z",
        )

        assertEquals(listOf(2L, 3L), ids)
    }
}
