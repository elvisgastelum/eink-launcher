package com.elvisgastelum.einklauncher.domain.habits

import java.time.DayOfWeek
import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class HabitRulesTest {
    private val today = LocalDate.of(2026, 12, 12)

    private fun habit(
        id: Long,
        project: Long = 3,
        kind: HabitKind = HabitKind.YES_NO,
        target: Int = 1,
        group: HabitGroup? = null,
        order: Long = id,
    ) = Habit(id, project, "h$id", kind, target, HabitSchedule.EveryDay, group, order, today)

    private fun draft(
        name: String = "Water",
        kind: HabitKind = HabitKind.COUNT,
        target: Int = 8,
        schedule: HabitSchedule = HabitSchedule.EveryDay,
        group: HabitGroup? = null,
    ) = HabitDraft(name, kind, target, schedule, group)

    @Test
    fun aNameIsTrimmedAndABlankOneIsNone() {
        assertEquals("Read 20 pages", HabitRules.normalizeName("  Read 20 pages "))
        assertNull(HabitRules.normalizeName("   "))
    }

    @Test
    fun aDraftNeedsANameAndAValidTargetAndHowOften() {
        assertTrue(HabitRules.isValid(draft()))
        assertFalse(HabitRules.isValid(draft(name = "  ")))
        // A yes or no habit has no target to get wrong.
        assertTrue(HabitRules.isValid(draft(kind = HabitKind.YES_NO, target = 0)))
        assertFalse(HabitRules.isValid(draft(target = 0)))
        assertTrue(HabitRules.isValid(draft(target = 1)))
        assertTrue(HabitRules.isValid(draft(target = HabitRules.MAX_TARGET)))
        assertFalse(HabitRules.isValid(draft(target = HabitRules.MAX_TARGET + 1)))
        assertFalse(HabitRules.isValid(draft(schedule = HabitSchedule.Days(emptySet()))))
        assertTrue(HabitRules.isValid(draft(schedule = HabitSchedule.Days(setOf(DayOfWeek.MONDAY)))))
        assertFalse(HabitRules.isValid(draft(schedule = HabitSchedule.TimesAWeek(0))))
        assertTrue(HabitRules.isValid(draft(schedule = HabitSchedule.TimesAWeek(1))))
        assertTrue(HabitRules.isValid(draft(schedule = HabitSchedule.TimesAWeek(7))))
        assertFalse(HabitRules.isValid(draft(schedule = HabitSchedule.TimesAWeek(8))))
    }

    @Test
    fun createAppendsTheHabitMadeTodayAfterTheLastOne() {
        val existing = listOf(habit(1, order = 4), habit(2, project = 5, order = 9))
        val run = HabitSchedule.Days(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.SATURDAY))
        val made = HabitRules.create(
            existing,
            id = 7,
            projectId = 3,
            draft = draft(name = "  Run ", kind = HabitKind.YES_NO, target = 5, schedule = run, group = HabitGroup.MORNING),
            today = today,
        )
        assertEquals(existing, made.dropLast(1))
        assertEquals(
            Habit(7, 3, "Run", HabitKind.YES_NO, 1, run, HabitGroup.MORNING, order = 10, since = today),
            made.last(),
        )
        val water = HabitRules.create(made, id = 8, projectId = 3, draft = draft(target = 8), today = today).last()
        assertEquals(HabitKind.COUNT, water.kind)
        assertEquals(8, water.target)
        assertEquals(11L, water.order)
    }

    @Test
    fun anInvalidDraftMakesNothing() {
        val existing = listOf(habit(1))
        assertSame(existing, HabitRules.create(existing, 2, 3, draft(name = " "), today))
        assertSame(existing, HabitRules.create(existing, 2, 3, draft(target = 0), today))
    }

    @Test
    fun aTickTurnsAYesOrNoHabitAndAddsOneToACount() {
        val read = habit(1)
        assertEquals(1, HabitRules.tick(read, 0))
        assertEquals(0, HabitRules.tick(read, 1))
        val water = habit(2, kind = HabitKind.COUNT, target = 8)
        assertEquals(1, HabitRules.tick(water, 0))
        assertEquals(8, HabitRules.tick(water, 7))
        assertEquals(9, HabitRules.tick(water, 8))
    }

    @Test
    fun fixingADayDoesItOrUndoesIt() {
        val read = habit(1)
        assertEquals(1, HabitRules.fix(read, 0))
        assertEquals(0, HabitRules.fix(read, 1))
        // A count habit's day takes the whole target, and a done one goes back to nothing.
        val water = habit(2, kind = HabitKind.COUNT, target = 8)
        assertEquals(8, HabitRules.fix(water, 0))
        assertEquals(8, HabitRules.fix(water, 5))
        assertEquals(0, HabitRules.fix(water, 8))
        assertEquals(0, HabitRules.fix(water, 12))
    }

    @Test
    fun lessOneTakesOneOffAndNeverGoesBelowNothing() {
        assertEquals(4, HabitRules.lessOne(5))
        assertEquals(0, HabitRules.lessOne(1))
        assertEquals(0, HabitRules.lessOne(0))
    }

    @Test
    fun aDayIsDoneWhenItsCountMeetsTheTarget() {
        assertTrue(HabitRules.isDone(habit(1), 1))
        assertFalse(HabitRules.isDone(habit(1), 0))
        val water = habit(2, kind = HabitKind.COUNT, target = 8)
        assertFalse(HabitRules.isDone(water, 7))
        assertTrue(HabitRules.isDone(water, 8))
        assertTrue(HabitRules.isDone(water, 9))
    }

    @Test
    fun aProjectListsUngroupedHabitsFirstThenMorningThenEvening() {
        val habits = listOf(
            habit(1, group = HabitGroup.EVENING, order = 1),
            habit(2, order = 5),
            habit(3, group = HabitGroup.MORNING, order = 6),
            habit(4, project = 9, order = 2),
            habit(5, order = 3),
            habit(6, group = HabitGroup.MORNING, order = 4),
        )
        assertEquals(listOf(5L, 2L, 6L, 3L, 1L), HabitRules.ofProject(habits, 3).map { it.id })
        assertEquals(listOf(4L), HabitRules.ofProject(habits, 9).map { it.id })
    }

    @Test
    fun deletingAProjectDropsOnlyItsHabits() {
        val habits = listOf(habit(1), habit(2, project = 9), habit(3))
        assertEquals(listOf(2L), HabitRules.deleteProject(habits, 3).map { it.id })
    }

    @Test
    fun habitIdsAreNeverGivenTwice() {
        assertEquals(1L, HabitRules.nextId(emptyList(), null))
        assertEquals(5L, HabitRules.nextId(listOf(habit(4), habit(2)), null))
        assertEquals(9L, HabitRules.nextId(listOf(habit(4)), 9))
        assertEquals(5L, HabitRules.nextId(listOf(habit(4)), 3))
    }

    @Test
    fun inHabitTrackersKeepsOnlyTheHabitsOfHabitTrackerProjects() {
        fun project(id: Long, type: ProjectType) =
            Project(id = id, name = "P$id", type = type, order = id, createdAt = Instant.parse("2026-12-10T10:00:00Z"))
        val projects = listOf(project(3, ProjectType.HABIT_TRACKER), project(4, ProjectType.SIMPLE_LIST), project(5, ProjectType.HABIT_TRACKER))
        val habits = listOf(habit(1, project = 3), habit(2, project = 4), habit(3, project = 99), habit(4, project = 5))
        assertEquals(listOf(1L, 4L), HabitRules.inHabitTrackers(habits, projects).map { it.id })
    }
}
