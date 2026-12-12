package com.elvisgastelum.einklauncher.domain.tasks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Planned effort (MVP-128): the scale 1 2 3 5 8 13, or none. */
class EffortRulesTest {
    private val tasks = listOf(
        Task(id = 1, text = "Write the hub copy", order = 1, projectId = 6, effort = 3),
        Task(id = 2, text = "Fix the dots", order = 2, projectId = 6),
    )

    @Test
    fun theScaleIsOneTwoThreeFiveEightThirteen() {
        assertEquals(listOf(1, 2, 3, 5, 8, 13), EffortRules.SCALE)
    }

    @Test
    fun aPointOnTheScaleIsKeptAndAnythingElseIsNone() {
        EffortRules.SCALE.forEach { assertEquals(it, EffortRules.normalize(it)) }
        listOf(null, 0, 4, 21, -1).forEach { assertNull(EffortRules.normalize(it)) }
    }

    @Test
    fun setEffortChangesOnlyThatTask() {
        assertEquals(
            listOf(tasks[0], tasks[1].copy(effort = 8)),
            EffortRules.setEffort(tasks, 2, 8),
        )
        assertEquals(listOf(tasks[0].copy(effort = null), tasks[1]), EffortRules.setEffort(tasks, 1, null))
        assertEquals(listOf(tasks[0].copy(effort = null), tasks[1]), EffortRules.setEffort(tasks, 1, 7))
        assertEquals(tasks, EffortRules.setEffort(tasks, 99, 5))
    }
}
