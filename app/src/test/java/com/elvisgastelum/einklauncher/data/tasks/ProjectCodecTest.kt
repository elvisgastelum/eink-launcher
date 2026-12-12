package com.elvisgastelum.einklauncher.data.tasks

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ProjectCodecTest {
    private val createdAt = Instant.parse("2026-12-12T09:15:30Z")

    @Test
    fun everyTypeRoundTripsUnderItsLiteralStoredId() {
        val projects = ProjectType.entries.mapIndexed { index, type ->
            Project(id = index + 1L, name = "Project ${index + 1}", type = type, order = 10L - index, createdAt = createdAt)
        }

        val json = ProjectCodec.encode(projects)

        val stored = JSONArray(json)
        assertEquals(
            listOf("simple_list", "shopping", "checklist", "habit_tracker", "to_do", "development"),
            (0 until stored.length()).map { stored.getJSONObject(it).getString("type") },
        )
        assertEquals("2026-12-12T09:15:30Z", stored.getJSONObject(0).getString("createdAt"))
        assertEquals(projects, ProjectCodec.decode(json))
    }

    @Test
    fun malformedPayloadsReadAsNoProjects() {
        assertTrue(ProjectCodec.decode(null).isEmpty())
        assertTrue(ProjectCodec.decode("").isEmpty())
        assertTrue(ProjectCodec.decode("not json").isEmpty())
        assertTrue(ProjectCodec.decode("""{"id":1}""").isEmpty())
    }

    @Test
    fun malformedEntriesAreSkippedAndARepeatedIdKeepsTheFirst() {
        val json = "[" +
            """{"id":1,"name":"  Home  ","type":"checklist","order":1,"createdAt":"2026-12-12T09:15:30Z"},""" +
            """{"name":"No id","type":"to_do","order":2,"createdAt":"2026-12-12T09:15:30Z"},""" +
            """{"id":3,"name":"No order","type":"to_do","createdAt":"2026-12-12T09:15:30Z"},""" +
            """{"id":4,"name":"Bad time","type":"to_do","order":4,"createdAt":"yesterday"},""" +
            """{"id":5,"name":7,"type":"to_do","order":5,"createdAt":"2026-12-12T09:15:30Z"},""" +
            """{"id":6,"name":"No type","order":6,"createdAt":"2026-12-12T09:15:30Z"},""" +
            """"not an object",""" +
            """{"id":1,"name":"Repeated","type":"to_do","order":8,"createdAt":"2026-12-12T09:15:30Z"}""" +
            "]"

        assertEquals(listOf(Project(1, "Home", ProjectType.CHECKLIST, 1, createdAt)), ProjectCodec.decode(json))
    }
}
