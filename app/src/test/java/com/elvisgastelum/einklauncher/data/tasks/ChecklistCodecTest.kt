package com.elvisgastelum.einklauncher.data.tasks

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.domain.tasks.Task
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

/** The checklist fields (MVP-133) in the stored project and task entries: optional, so older entries read as before. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ChecklistCodecTest {
    private val createdAt = Instant.parse("2026-12-12T09:15:30Z")

    @Test
    fun entriesWithoutChecklistFieldsAreStoredExactlyAsBefore() {
        val project = Project(id = 3, name = "Lisbon trip", type = ProjectType.CHECKLIST, order = 2, createdAt = createdAt)
        val task = Task(id = 5, text = "Passport", order = 1, projectId = 3)

        assertEquals(
            """[{"id":3,"name":"Lisbon trip","type":"checklist","order":2,"createdAt":"2026-12-12T09:15:30Z"}]""",
            ProjectCodec.encode(listOf(project)),
        )
        assertEquals(
            """[{"id":5,"project":3,"text":"Passport","priority":"medium","order":1}]""",
            TaskCodec.encode(listOf(task)),
        )
    }

    @Test
    fun theDateTheGroupsTheGroupUsedLastAndAStepsGroupRoundTripUnderTheirLiteralNames() {
        val project = Project(
            id = 3, name = "Lisbon trip", type = ProjectType.CHECKLIST, order = 2, createdAt = createdAt,
            date = LocalDate.of(2026, 12, 19), groups = listOf("Before you go", "Pack"), lastGroup = "Pack",
        )
        val task = Task(id = 5, text = "Passport", order = 1, projectId = 3, group = "Pack")

        val projectJson = ProjectCodec.encode(listOf(project))
        val taskJson = TaskCodec.encode(listOf(task))

        val storedProject = JSONArray(projectJson).getJSONObject(0)
        assertEquals("2026-12-19", storedProject.getString("date"))
        assertEquals("""["Before you go","Pack"]""", storedProject.getJSONArray("groups").toString())
        assertEquals("Pack", storedProject.getString("lastGroup"))
        assertEquals("Pack", JSONArray(taskJson).getJSONObject(0).getString("group"))
        assertEquals(listOf(project), ProjectCodec.decode(projectJson))
        assertEquals(listOf(task), TaskCodec.decode(taskJson, TaskCodec.FORMAT_VERSION))
    }

    @Test
    fun malformedChecklistFieldsReadAsTheirDefaultsAndKeepTheEntry() {
        val projects = ProjectCodec.decode(
            "[" +
                """{"id":3,"name":"Trip","type":"checklist","order":1,"createdAt":"2026-12-12T09:15:30Z",""" +
                """"date":"soon","groups":["Pack",3," "," Pack ",null,"On the day"],"lastGroup":5},""" +
                """{"id":4,"name":"Move","type":"checklist","order":2,"createdAt":"2026-12-12T09:15:30Z",""" +
                """"date":19,"groups":"Pack","lastGroup":"  "}""" +
                "]",
        )
        val tasks = TaskCodec.decode(
            """[{"id":1,"project":3,"text":"A","order":1,"group":7},{"id":2,"project":3,"text":"B","order":2,"group":"  "},""" +
                """{"id":3,"project":3,"text":"C","order":3,"group":" Pack "}]""",
            TaskCodec.FORMAT_VERSION,
        )

        assertEquals(listOf(3L, 4L), projects.map { it.id })
        assertNull(projects[0].date)
        assertEquals(listOf("Pack", "On the day"), projects[0].groups)
        assertNull(projects[0].lastGroup)
        assertNull(projects[1].date)
        assertTrue(projects[1].groups.isEmpty())
        assertNull(projects[1].lastGroup)
        assertEquals(listOf(null, null, "Pack"), tasks.map { it.group })
    }
}
