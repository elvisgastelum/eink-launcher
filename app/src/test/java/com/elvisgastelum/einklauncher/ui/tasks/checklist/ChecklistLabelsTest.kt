package com.elvisgastelum.einklauncher.ui.tasks.checklist

import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.domain.tasks.checklist.ChecklistRules
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.util.Locale

class ChecklistLabelsTest {
    private val today = LocalDate.of(2026, 12, 12)
    private val progress = ChecklistRules.Progress(done = 4, total = 11)

    @Test
    fun theLineUnderTheTitleShowsTheDateHowFarItIsAndTheDoneSteps() {
        assertEquals(
            "Sat, Dec 19 · in 7 days · 4 of 11 done",
            checklistStatusLine(LocalDate.of(2026, 12, 19), progress, today, Locale.US),
        )
        assertEquals("Sat, Dec 12 · today · 4 of 11 done", checklistStatusLine(today, progress, today, Locale.US))
        assertEquals(
            "Sat, Jan 2, 2027 · in 21 days · 4 of 11 done",
            checklistStatusLine(LocalDate.of(2027, 1, 2), progress, today, Locale.US),
        )
    }

    @Test
    fun withoutADateTheLineShowsOnlyTheDoneSteps() {
        assertEquals("4 of 11 done", checklistStatusLine(null, progress, today, Locale.US))
        assertEquals("0 of 0 done", checklistStatusLine(null, ChecklistRules.Progress(0, 0), today, Locale.US))
    }

    @Test
    fun daysFromTodayInWords() {
        assertEquals(
            listOf("3 days ago", "yesterday", "today", "tomorrow", "in 2 days", "in 7 days"),
            listOf(-3L, -1L, 0L, 1L, 2L, 7L).map(::daysFromToday),
        )
    }

    @Test
    fun theAddHintNamesTheGroupUsedLastElseTheProject() {
        val project = Project(1, "Lisbon trip", ProjectType.CHECKLIST, 1, Instant.EPOCH, groups = listOf("Pack"))
        assertEquals("Add to Lisbon trip", checklistAddHint(project))
        assertEquals("Add to Pack", checklistAddHint(project.copy(lastGroup = "Pack")))
    }

    @Test
    fun theGroupsPopUpListsEveryGroupThenNewGroupWhileTheyFit() {
        val groups = listOf("A", "B", "C", "D", "E")
        assertEquals(1, groupPageCount(groups))
        assertEquals(listOf("A", "B", "C", "D", "E", "New group…"), groupChoices(groups, 0).map { it.label })
        assertEquals(listOf("New group…"), groupChoices(emptyList(), 0).map { it.label })
    }

    @Test
    fun moreGroupsThanFitArePagedWithMoreAndTheGroupUsedLastOpensItsPage() {
        val groups = listOf("A", "B", "C", "D", "E", "F")
        assertEquals(2, groupPageCount(groups))
        assertEquals(listOf("A", "B", "C", "D", "More", "New group…"), groupChoices(groups, 0).map { it.label })
        assertEquals(listOf("E", "F", "More", "New group…"), groupChoices(groups, 1).map { it.label })
        assertEquals(1, groupPageOf(groups, "F"))
        assertEquals(0, groupPageOf(groups, "B"))
        assertEquals(0, groupPageOf(groups, null))
    }
}
