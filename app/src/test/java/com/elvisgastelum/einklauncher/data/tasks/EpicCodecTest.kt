package com.elvisgastelum.einklauncher.data.tasks

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.domain.tasks.Epic
import com.elvisgastelum.einklauncher.domain.tasks.EpicRules
import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.domain.tasks.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.Instant

/**
 * The epic fields (MVP-131) in the stored entries: a project's `epics` and `nextEpic`, a task's `epic`. All are optional
 * and written last, so an entry without them is stored as before, and what this build cannot read is kept on rewrite.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class EpicCodecTest {
    private val createdAt = Instant.parse("2026-12-12T09:15:30Z")
    private val head = """"id":6,"name":"Launcher","type":"development","order":6,"createdAt":"2026-12-12T09:15:30Z""""
    private val project = Project(id = 6, name = "Launcher", type = ProjectType.DEVELOPMENT, order = 6, createdAt = createdAt)

    private fun projectJson(extra: String) = "[{$head$extra}]"

    private fun decodeProject(extra: String): Project = ProjectCodec.decode(projectJson(extra)).single()

    private fun taskJson(extra: String) = """[{"id":1,"project":6,"text":"Fix","priority":"medium","order":1$extra}]"""

    private fun decodeTask(extra: String): Task = TaskCodec.decode(taskJson(extra), version = 2).single()

    @Test
    fun entriesWithoutEpicsAreStoredExactlyAsBefore() {
        assertEquals(projectJson(""), ProjectCodec.encode(listOf(project)))
        assertEquals(taskJson(""), TaskCodec.encode(listOf(Task(id = 1, text = "Fix", order = 1, projectId = 6))))
    }

    @Test
    fun epicsAndTheNextIdAreWrittenLastAndTheGoalOnlyWhenSet() {
        val epics = listOf(Epic(1, name = "Hub launch", goal = "Edit files"), Epic(2, "Dots"))
        val withChecklist = project.copy(
            date = java.time.LocalDate.of(2026, 12, 20),
            groups = listOf("Pack"),
            lastGroup = "Pack",
            epics = epics,
            nextEpicId = 3,
        )

        assertEquals(
            projectJson(
                ""","date":"2026-12-20","groups":["Pack"],"lastGroup":"Pack",""" +
                    """"epics":[{"id":1,"name":"Hub launch","goal":"Edit files"},{"id":2,"name":"Dots"}],"nextEpic":3""",
            ),
            ProjectCodec.encode(listOf(withChecklist)),
        )
        assertEquals(withChecklist, ProjectCodec.decode(ProjectCodec.encode(listOf(withChecklist))).single())
    }

    @Test
    fun aTasksEpicIsWrittenAfterStartedAtAndReadsBack() {
        val task = Task(
            id = 1, text = "Fix", order = 1, projectId = 6, effort = 3, spentMinutes = 4,
            startedAt = Instant.parse("2026-12-11T08:00:00Z"), epicId = 2,
        )

        val json = TaskCodec.encode(listOf(task))

        assertEquals(
            """[{"id":1,"project":6,"text":"Fix","priority":"medium","order":1,"effort":3,"minutes":4,""" +
                """"startedAt":"2026-12-11T08:00:00Z","epic":2}]""",
            json,
        )
        assertEquals(task, TaskCodec.decode(json, version = 2).single())
    }

    @Test
    fun anEpicIdThatIsNotAWholeNumberFrom1ToIntMaxReadsAsNoneAndIsKeptOnRewrite() {
        for (raw in listOf(""""x"""", "0", "1.5", "-2", "2147483648")) {
            val json = taskJson(""","epic":$raw""")
            assertNull(raw, decodeTask(""","epic":$raw""").epicId)
            assertEquals(raw, json, TaskCodec.encodeOver(json, TaskCodec.decode(json, version = 2)))
        }
        assertEquals(2147483647L, decodeTask(""","epic":2147483647""").epicId)
    }

    @Test
    fun anUnreadableEpicIdIsReplacedOnceTheTaskGetsAnEpicOfItsOwn() {
        val json = taskJson(""","epic":"x"""")
        val task = TaskCodec.decode(json, version = 2).single().copy(epicId = 3)

        assertEquals(taskJson(""","epic":3"""), TaskCodec.encodeOver(json, listOf(task)))
    }

    @Test
    fun anEpicsValueThatIsNotAnArrayReadsAsNoneAndIsKeptOnRewrite() {
        val json = projectJson(""","epics":"x"""")
        val renamed = ProjectCodec.decode(json).single().copy(name = "Hub")

        assertEquals(emptyList<Epic>(), decodeProject(""","epics":"x"""").epics)
        assertEquals(
            """[{"id":6,"name":"Hub","type":"development","order":6,"createdAt":"2026-12-12T09:15:30Z","epics":"x"}]""",
            ProjectCodec.encodeOver(json, listOf(renamed)),
        )
    }

    private val mixed = """"epics":[{"id":1,"name":"A"},{"id":"x","name":"B"},{"id":2,"name":" "},7,""" +
        """{"id":1,"name":"Again"},{"id":3,"name":"C","goal":"Go"}],"nextEpic":4"""

    @Test
    fun anEpicEntryThatCannotBeReadIsSkippedButKeptInPlaceWhenTheProjectIsRewritten() {
        val json = projectJson(",$mixed")
        val read = ProjectCodec.decode(json).single()

        assertEquals(listOf(Epic(1, "A"), Epic(3, name = "C", goal = "Go")), read.epics)
        assertEquals(4L, read.nextEpicId)
        assertEquals(
            projectJson(
                ""","epics":[{"id":1,"name":"A2"},{"id":"x","name":"B"},{"id":2,"name":" "},7,""" +
                    """{"id":1,"name":"Again"},{"id":3,"name":"C","goal":"Go"}],"nextEpic":4""",
            ),
            ProjectCodec.encodeOver(json, listOf(EpicRules.edit(listOf(read), projectId = 6, id = 1, name = "A2", goal = null).single())),
        )
    }

    @Test
    fun aGoalThatIsNotTextReadsAsNoneAndStaysUntilTheEpicGetsAGoalOfItsOwn() {
        val json = projectJson(""","epics":[{"id":1,"name":"A","goal":5},{"id":2,"name":"B","goal":null}],"nextEpic":3""")
        val read = ProjectCodec.decode(json).single()
        assertEquals(listOf(Epic(1, "A"), Epic(2, "B")), read.epics)
        assertEquals(json, ProjectCodec.encodeOver(json, listOf(read)))
        val renamed = EpicRules.edit(listOf(read), projectId = 6, id = 1, name = "A2", goal = null)
        assertEquals(json.replace("\"A\"", "\"A2\""), ProjectCodec.encodeOver(json, renamed))
        val withGoal = EpicRules.edit(listOf(read), projectId = 6, id = 1, name = "A", goal = "Go")
        assertEquals(json.replace("\"goal\":5", "\"goal\":\"Go\""), ProjectCodec.encodeOver(json, withGoal))
    }

    @Test
    fun deletingAnEpicAlsoDropsTheUnreadableAndRepeatedEntriesWithItsId() {
        val json = projectJson(",$mixed")
        val read = ProjectCodec.decode(json).single()

        assertEquals(
            projectJson(
                ""","epics":[{"id":"x","name":"B"},{"id":2,"name":" "},7,{"id":3,"name":"C","goal":"Go"}],"nextEpic":4""",
            ),
            ProjectCodec.encodeOver(json, EpicRules.delete(listOf(read), projectId = 6, id = 1)),
        )
    }

    @Test
    fun epicIdsMustBeWholeNumbersFrom1ToIntMax() {
        val epics = decodeProject(
            ""","epics":[{"id":0,"name":"a"},{"id":-1,"name":"b"},{"id":1.5,"name":"c"},{"id":"1","name":"d"},""" +
                """{"id":2147483648,"name":"e"},{"id":2147483647,"name":"f"}]""",
        ).epics

        assertEquals(listOf(Epic(2147483647L, "f")), epics)
    }

    @Test
    fun anUnreadableNextEpicReadsAsNone() {
        assertNull(decodeProject(""","nextEpic":"x"""").nextEpicId)
        assertEquals(5L, decodeProject(""","nextEpic":5""").nextEpicId)
    }
}
