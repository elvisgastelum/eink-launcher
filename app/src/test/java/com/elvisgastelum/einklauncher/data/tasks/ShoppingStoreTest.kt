package com.elvisgastelum.einklauncher.data.tasks

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.domain.tasks.TaskCounts
import com.elvisgastelum.einklauncher.domain.tasks.shopping.BoughtItem
import com.elvisgastelum.einklauncher.domain.tasks.shopping.ShoppingData
import com.elvisgastelum.einklauncher.domain.tasks.shopping.ShoppingRules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

/**
 * A Shopping list in the store (MVP-132): items' amount and aisle, the project's aisles and history, Clear checked, and
 * that a file stored before them reads and writes as it did. Stored names are literal strings, so a renamed key fails
 * here.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ShoppingStoreTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val jobs = mutableListOf<Job>()

    private class TestClock(var now: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = fixed(now, zone)
        override fun instant(): Instant = now
    }

    private val clock = TestClock(Instant.parse("2026-12-10T10:00:00Z"))

    private val storeVersionKey = intPreferencesKey("store_version")
    private val projectsKey = stringPreferencesKey("projects")
    private val projectTasksKey = stringPreferencesKey("project_tasks")
    private val nextIdKey = longPreferencesKey("next_id")
    private val nextProjectIdKey = longPreferencesKey("next_project_id")
    private val legacyVersionKey = intPreferencesKey("format_version")
    private val legacyTasksKey = stringPreferencesKey("tasks")

    @After
    fun cancelScopes() {
        runBlocking { jobs.forEach { it.cancelAndJoin() } }
        jobs.clear()
    }

    private class Handle(val repo: TasksRepository, val store: DataStore<Preferences>)

    private fun open(): Handle {
        val job = Job()
        jobs += job
        val store = TasksDataStore.create(CoroutineScope(Dispatchers.IO + job), File(tmp.root, "tasks.preferences_pb"))
        return Handle(TasksRepository(store, clock, { ZoneOffset.UTC }, { Locale.UK }), store)
    }

    private fun counting(): Pair<TasksRepository, CountingStore> {
        val store = CountingStore()
        return TasksRepository(store, clock, { ZoneOffset.UTC }, { Locale.UK }) to store
    }

    private fun test(block: suspend () -> Unit) = runBlocking { withTimeout(30_000) { block() } }

    private suspend fun TasksRepository.project(id: Long): Project = projects.first().single { it.id == id }

    private suspend fun TasksRepository.item(id: Long) = tasks.first().single { it.id == id }

    /** The stored project entry [id], as JSON. */
    private suspend fun DataStore<Preferences>.projectEntry(id: Long): JSONObject? {
        val array = JSONArray(data.first()[projectsKey] ?: "[]")
        return (0 until array.length()).map { array.getJSONObject(it) }.firstOrNull { it.getLong("id") == id }
    }

    /** Ticks [id] at [at], so the newest-first order is known. */
    private suspend fun TasksRepository.tick(id: Long, at: String) {
        clock.now = Instant.parse(at)
        setDone(id, true)
    }

    // A file main wrote before MVP-132: projects of every type, tasks in each, the store version and the old keys.
    private val mainProjects = "[" +
        """{"id":1,"name":"Inbox","type":"to_do","order":1,"createdAt":"2026-12-01T08:00:00Z"},""" +
        """{"id":2,"name":"Ideas","type":"simple_list","order":2,"createdAt":"2026-12-02T08:00:00Z"},""" +
        """{"id":3,"name":"Groceries","type":"shopping","order":3,"createdAt":"2026-12-03T08:00:00Z"},""" +
        """{"id":4,"name":"Lisbon trip","type":"checklist","order":4,"createdAt":"2026-12-04T08:00:00Z"},""" +
        """{"id":5,"name":"Habits","type":"habit_tracker","order":5,"createdAt":"2026-12-05T08:00:00Z"},""" +
        """{"id":6,"name":"Launcher","type":"development","order":6,"createdAt":"2026-12-06T08:00:00Z"}""" +
        "]"
    private val mainMilk = """{"id":3,"project":3,"text":"Milk","priority":"medium","order":3}"""
    private val mainTasks = "[" +
        """{"id":1,"project":1,"text":"Pay the rent","priority":"high","order":1,"due":"2026-12-10"},""" +
        """{"id":2,"project":2,"text":"Read Middlemarch","priority":"medium","order":2,"doneAt":"2026-12-09T07:00:00Z"},""" +
        "$mainMilk," +
        """{"id":4,"project":4,"text":"Passport","priority":"low","order":4},""" +
        """{"id":5,"project":5,"text":"Stretch","priority":"medium","order":5},""" +
        """{"id":6,"project":6,"text":"Ship MVP-132","priority":"medium","order":6,"due":"2026-12-12"}""" +
        "]"
    private val mainLegacyTasks = """[{"id":1,"text":"Pay the rent","priority":"high","order":1,"due":"2026-12-10"}]"""

    private suspend fun storeMainFile(store: DataStore<Preferences>) {
        store.edit {
            it[storeVersionKey] = 2
            it[projectsKey] = mainProjects
            it[projectTasksKey] = mainTasks
            it[nextIdKey] = 7L
            it[nextProjectIdKey] = 7L
            it[legacyVersionKey] = 1
            it[legacyTasksKey] = mainLegacyTasks
        }
    }

    @Test
    fun aFileStoredByMainReadsUnchangedAndWritesBackTheSameBytes() = test {
        val handle = open()
        storeMainFile(handle.store)
        val repo = handle.repo

        val projects = repo.projects.first()
        assertEquals((1L..6L).toList(), projects.map { it.id })
        assertEquals(ProjectType.entries.toSet(), projects.map { it.type }.toSet())
        assertTrue(projects.all { it.shopping == null })
        val tasks = repo.tasks.first()
        assertEquals((1L..6L).toList(), tasks.map { it.id })
        assertTrue(tasks.all { it.amount == null && it.aisle == null })
        assertEquals(mainProjects, ProjectCodec.encode(projects))
        assertEquals(mainTasks, TaskCodec.encode(tasks))

        // An edit to one item rewrites only that entry; the projects, the version and the old keys stay as they were.
        repo.setAmount(3L, 2)

        val stored = handle.store.data.first()
        assertEquals(mainTasks.replace(mainMilk, mainMilk.dropLast(1) + ""","amount":2}"""), stored[projectTasksKey])
        assertEquals(mainProjects, stored[projectsKey])
        assertEquals(2, stored[storeVersionKey])
        assertEquals(1, stored[legacyVersionKey])
        assertEquals(mainLegacyTasks, stored[legacyTasksKey])
    }

    @Test
    fun aShoppingListOfAFileStoredByMainStartsWithTheDefaultAisles() = test {
        val handle = open()
        storeMainFile(handle.store)
        val groceries = handle.repo.project(3L)

        assertNull(groceries.shopping)
        assertEquals(ShoppingData.DEFAULT_AISLES, ShoppingRules.aisles(groceries))
    }

    @Test
    fun addStoresTheAmountAndAisleASuggestionGives() = test {
        val handle = open()
        val repo = handle.repo
        val shop = repo.createProject("Groceries", ProjectType.SHOPPING)!!

        val milk = repo.add("Milk", projectId = shop, amount = 2, aisle = "  Dairy ")!!
        val bread = repo.add("Rye bread", projectId = shop)!!

        assertEquals(2, repo.item(milk).amount)
        assertEquals("Dairy", repo.item(milk).aisle)
        assertNull(repo.item(bread).amount)
        assertNull(repo.item(bread).aisle)
        val stored = JSONArray(handle.store.data.first()[projectTasksKey])
        assertEquals(2, stored.getJSONObject(0).getInt("amount"))
        assertEquals("Dairy", stored.getJSONObject(0).getString("aisle"))
        assertFalse(stored.getJSONObject(1).has("amount"))
        assertFalse(stored.getJSONObject(1).has("aisle"))
    }

    @Test
    fun setAmountAndSetAisleChangeOnlyThatItemAndNullClearsThem() = test {
        val repo = open().repo
        val shop = repo.createProject("Groceries", ProjectType.SHOPPING)!!
        val eggs = repo.add("Eggs", projectId = shop)!!
        val milk = repo.add("Milk", projectId = shop)!!

        repo.setAmount(eggs, 12)
        repo.setAisle(eggs, "Dairy")
        assertEquals(12, repo.item(eggs).amount)
        assertEquals("Dairy", repo.item(eggs).aisle)
        assertNull(repo.item(milk).amount)
        assertNull(repo.item(milk).aisle)

        repo.setAmount(eggs, ShoppingData.MAX_AMOUNT + 1)
        repo.setAisle(eggs, "   ")
        assertNull(repo.item(eggs).amount)
        assertNull(repo.item(eggs).aisle)
    }

    @Test
    fun clearCheckedDeletesOnlyThisListsTickedItemsAndRemembersThemInOneEdit() = test {
        val (repo, store) = counting()
        val shop = repo.createProject("Groceries", ProjectType.SHOPPING)!!
        val other = repo.createProject("Hardware store", ProjectType.SHOPPING)!!
        val coffee = repo.add("Coffee", projectId = shop, amount = 2, aisle = "Pantry")!!
        val apples = repo.add("Apples", projectId = shop, aisle = "Produce")!!
        val milk = repo.add("Milk", projectId = shop)!!
        val nails = repo.add("Nails", projectId = other)!!
        val rent = repo.add("Pay the rent")!!
        repo.tick(coffee, "2026-12-10T10:00:00Z")
        repo.tick(apples, "2026-12-10T10:05:00Z")
        repo.tick(nails, "2026-12-10T10:06:00Z")
        repo.tick(rent, "2026-12-10T10:07:00Z")
        val edits = store.edits

        repo.clearChecked(shop)

        assertEquals(edits + 1, store.edits)
        assertEquals(listOf(milk, nails, rent), repo.tasks.first().map { it.id })
        assertEquals(
            listOf(BoughtItem("Apples", aisle = "Produce"), BoughtItem("Coffee", amount = 2, aisle = "Pantry")),
            repo.project(shop).shopping!!.history,
        )
        assertNull(repo.project(other).shopping)
    }

    @Test
    fun pickingASuggestionUnticksTheNewestTickedItemOfThatNameOrAddsItInOneEdit() = test {
        val (repo, store) = counting()
        val shop = repo.createProject("Groceries", ProjectType.SHOPPING)!!
        val other = repo.createProject("Hardware store", ProjectType.SHOPPING)!!
        val older = repo.add("Milk", projectId = shop, amount = 1, aisle = "Dairy")!!
        val newer = repo.add("milk", projectId = shop, amount = 2, aisle = "Fridge")!!
        val elsewhere = repo.add("Milk", projectId = other)!!
        repo.tick(older, "2026-12-10T10:00:00Z")
        repo.tick(newer, "2026-12-10T10:05:00Z")
        repo.tick(elsewhere, "2026-12-10T10:06:00Z")
        val before = repo.tasks.first()
        var edits = store.edits

        // The name matches with case ignored; only this list's newest ticked one comes back, with its amount and aisle.
        assertEquals(newer, repo.pickSuggestion(projectId = shop, item = BoughtItem("Milk", amount = 2, aisle = "Fridge")))

        assertEquals(edits + 1, store.edits)
        assertEquals(before.map { if (it.id == newer) it.copy(doneAt = null) else it }, repo.tasks.first())

        // Nothing ticked of that name: it is added, with the amount and aisle the suggestion remembers.
        edits = store.edits
        val eggs = repo.pickSuggestion(projectId = shop, item = BoughtItem("Eggs", amount = 12, aisle = "Dairy"))!!

        assertEquals(edits + 1, store.edits)
        val added = repo.item(eggs)
        assertEquals(listOf("Eggs", 12, "Dairy", shop, false), listOf(added.text, added.amount, added.aisle, added.projectId, added.isDone))
        assertEquals(before.size + 1, repo.tasks.first().size)
    }

    @Test
    fun pickingTheSuggestionOfATickedItemKeepsItsEntryByteForByteApartFromDoneAt() = test {
        val handle = open()
        val inbox = """{"id":1,"name":"Inbox","type":"to_do","order":1,"createdAt":"2026-12-01T08:00:00Z"}"""
        val groceries = """{"id":3,"name":"Groceries","type":"shopping","order":3,"createdAt":"2026-12-03T08:00:00Z"}"""
        // A state from a newer build, which this build reads as none, and a group kept from the list's Checklist days.
        val unticked = """{"id":1,"project":3,"text":"Milk","priority":"medium","order":1,""" +
            """"state":"someday","group":"Pack","amount":2,"aisle":"Dairy"}"""
        val ticked = unticked.replace(""""order":1,""", """"order":1,"doneAt":"2026-12-10T09:00:00Z",""")
        val bread = """{"id":2,"project":3,"text":"Rye bread","priority":"medium","order":2}"""
        handle.store.edit {
            it[storeVersionKey] = 2
            it[projectsKey] = "[$inbox,$groceries]"
            it[projectTasksKey] = "[$ticked,$bread]"
            it[nextIdKey] = 3L
            it[nextProjectIdKey] = 4L
        }

        assertEquals(1L, handle.repo.pickSuggestion(projectId = 3L, item = BoughtItem("Milk", amount = 2, aisle = "Dairy")))

        assertEquals("[$unticked,$bread]", handle.store.data.first()[projectTasksKey])
    }

    @Test
    fun writesToOtherProjectsKeepAShoppingListAndAnUnreadableEntryByteForByte() = test {
        val handle = open()
        val inbox = """{"id":1,"name":"Inbox","type":"to_do","order":1,"createdAt":"2026-12-01T08:00:00Z"}"""
        val groceries = """{"id":3,"name":"Groceries","type":"shopping","order":3,"createdAt":"2026-12-03T08:00:00Z",""" +
            """"shopping":{"aisles":["Produce","Pet food"],"history":[{"text":"Milk","amount":2,"aisle":"Dairy"},""" +
            """{"text":"Coffee"}]}}"""
        // From a newer build: a type this build cannot read, holding shopping data.
        val unreadable = """{"id":9,"name":"Garden","type":"greenhouse","order":9,"createdAt":"2026-12-09T08:00:00Z",""" +
            """"shopping":{"aisles":["Seeds"],"history":[{"text":"Basil","amount":3}]}}"""
        handle.store.edit {
            it[storeVersionKey] = 2
            it[projectsKey] = "[$inbox,$groceries,$unreadable]"
            it[projectTasksKey] = "[]"
            it[nextIdKey] = 1L
            it[nextProjectIdKey] = 10L
        }
        val repo = handle.repo
        val writes: List<Pair<String, suspend () -> Unit>> = listOf(
            "Rename Inbox" to { repo.renameProject(1L, "Errands") },
            "Change Inbox's type" to { repo.setProjectType(1L, ProjectType.SIMPLE_LIST) },
            "Create a project" to { repo.createProject("Ideas", ProjectType.SIMPLE_LIST) },
            "Delete Inbox" to { repo.deleteProject(1L) },
        )

        for ((write, run) in writes) {
            val before = handle.store.data.first()[projectsKey]!!
            run()
            val after = handle.store.data.first()[projectsKey]!!
            assertTrue("$write stored nothing", after != before)
            assertTrue("$write changed Groceries: $after", after.contains(groceries))
            assertTrue("$write changed the unreadable entry: $after", after.contains(unreadable))
        }
        assertFalse(handle.store.data.first()[projectsKey]!!.contains("Errands"))
    }

    @Test
    fun aTaskWithEveryOptionalFieldAndAnUnreadableStateSurvivesAnUnrelatedEditByteForByte() = test {
        val handle = open()
        val inbox = """{"id":1,"name":"Inbox","type":"to_do","order":1,"createdAt":"2026-12-01T08:00:00Z"}"""
        val full = """{"id":1,"project":1,"text":"Milk","priority":"medium","order":1,""" +
            """"state":"in_progress","group":"Pack","amount":2,"aisle":"Dairy"}"""
        // A state from a newer build, which this build reads as none and keeps.
        val unreadable = """{"id":2,"project":1,"text":"Rye bread","priority":"medium","order":2,""" +
            """"state":"someday","group":"Pack","amount":3,"aisle":"Bakery"}"""
        val rent = """{"id":3,"project":1,"text":"Pay the rent","priority":"high","order":3}"""
        handle.store.edit {
            it[storeVersionKey] = 2
            it[projectsKey] = "[$inbox]"
            it[projectTasksKey] = "[$full,$unreadable,$rent]"
            it[nextIdKey] = 4L
            it[nextProjectIdKey] = 2L
        }

        handle.repo.setText(3L, "Pay the gas bill")

        assertEquals(
            "[$full,$unreadable,${rent.replace("Pay the rent", "Pay the gas bill")}]",
            handle.store.data.first()[projectTasksKey],
        )
    }

    @Test
    fun aProjectWithChecklistFieldsAndShoppingDataSurvivesAnotherProjectsRenameByteForByte() = test {
        val handle = open()
        val inbox = """{"id":1,"name":"Inbox","type":"to_do","order":1,"createdAt":"2026-12-01T08:00:00Z"}"""
        val trip = """{"id":3,"name":"Trip shopping","type":"shopping","order":3,"createdAt":"2026-12-03T08:00:00Z",""" +
            """"date":"2026-12-19","groups":["Before you go","Pack"],"lastGroup":"Pack",""" +
            """"shopping":{"aisles":["Produce","Pet food"],"history":[{"text":"Milk","amount":2,"aisle":"Dairy"}]}}"""
        handle.store.edit {
            it[storeVersionKey] = 2
            it[projectsKey] = "[$inbox,$trip]"
            it[projectTasksKey] = "[]"
            it[nextIdKey] = 1L
            it[nextProjectIdKey] = 4L
        }

        handle.repo.renameProject(1L, "Errands")

        assertEquals("[${inbox.replace("Inbox", "Errands")},$trip]", handle.store.data.first()[projectsKey])
    }

    @Test
    fun clearCheckedWithNothingTickedStoresNothing() = test {
        val handle = open()
        val repo = handle.repo
        val shop = repo.createProject("Groceries", ProjectType.SHOPPING)!!
        repo.add("Milk", projectId = shop)
        val before = handle.store.data.first()

        repo.clearChecked(shop)

        assertEquals(before, handle.store.data.first())
    }

    @Test
    fun aisleEditsStoreTheListWithTheProjectStartingFromTheDefaults() = test {
        val handle = open()
        val repo = handle.repo
        val shop = repo.createProject("Groceries", ProjectType.SHOPPING)!!
        assertFalse(handle.store.projectEntry(shop)!!.has("shopping"))

        repo.addAisle(shop, " Pet food ")
        assertEquals(ShoppingData.DEFAULT_AISLES + "Pet food", repo.project(shop).shopping!!.aisles)
        val stored = handle.store.projectEntry(shop)!!.getJSONObject("shopping").getJSONArray("aisles")
        assertEquals("Pet food", stored.getString(stored.length() - 1))

        repo.moveAisle(shop, "Pet food", -1)
        assertEquals("Pet food", repo.project(shop).shopping!!.aisles!!.dropLast(1).last())

        repo.deleteAisle(shop, "Produce")
        assertFalse("Produce" in repo.project(shop).shopping!!.aisles!!)

        // A blank or listed name changes nothing.
        val aisles = repo.project(shop).shopping!!.aisles
        repo.addAisle(shop, "   ")
        repo.addAisle(shop, "dairy")
        assertEquals(aisles, repo.project(shop).shopping!!.aisles)
    }

    @Test
    fun deletingAnAisleKeepsItsItemsAisle() = test {
        val repo = open().repo
        val shop = repo.createProject("Groceries", ProjectType.SHOPPING)!!
        val spinach = repo.add("Spinach", projectId = shop, aisle = "Produce")!!

        repo.deleteAisle(shop, "Produce")

        assertEquals("Produce", repo.item(spinach).aisle)
    }

    @Test
    fun renameAisleRenamesTheListItsItemsAndTheRememberedOnesInOneEdit() = test {
        val (repo, store) = counting()
        val shop = repo.createProject("Groceries", ProjectType.SHOPPING)!!
        val other = repo.createProject("Market", ProjectType.SHOPPING)!!
        val milk = repo.add("Milk", projectId = shop, aisle = "Dairy")!!
        val cheese = repo.add("Cheese", projectId = shop, aisle = "dairy")!!
        val yogurt = repo.add("Yogurt", projectId = other, aisle = "Dairy")!!
        repo.tick(milk, "2026-12-10T10:00:00Z")
        repo.clearChecked(shop)
        val edits = store.edits

        repo.renameAisle(shop, "Dairy", "Fridge")

        assertEquals(edits + 1, store.edits)
        val aisles = repo.project(shop).shopping!!.aisles!!
        assertEquals(ShoppingData.DEFAULT_AISLES.indexOf("Dairy"), aisles.indexOf("Fridge"))
        assertFalse(aisles.any { it.equals("Dairy", ignoreCase = true) })
        assertEquals("Fridge", repo.item(cheese).aisle)
        assertEquals(listOf(BoughtItem("Milk", aisle = "Fridge")), repo.project(shop).shopping!!.history)
        assertEquals("Dairy", repo.item(yogurt).aisle)

        // A blank name, or one another aisle has, changes nothing.
        val before = repo.project(shop)
        repo.renameAisle(shop, "Fridge", "  ")
        repo.renameAisle(shop, "Fridge", "bakery")
        assertEquals(before, repo.project(shop))
        assertEquals("Fridge", repo.item(cheese).aisle)
    }

    @Test
    fun deletingAShoppingListRemovesItsItemsAislesAndHistoryInOneEdit() = test {
        val (repo, store) = counting()
        val shop = repo.createProject("Groceries", ProjectType.SHOPPING)!!
        val ideas = repo.createProject("Ideas", ProjectType.SIMPLE_LIST)!!
        val idea = repo.add("Read Middlemarch", projectId = ideas)!!
        repo.addAisle(shop, "Pet food")
        repo.add("Milk", projectId = shop, amount = 2, aisle = "Dairy")
        val coffee = repo.add("Coffee", projectId = shop)!!
        repo.tick(coffee, "2026-12-10T10:00:00Z")
        repo.clearChecked(shop)
        repo.add("Eggs", projectId = shop, amount = 12, aisle = "Dairy")
        val edits = store.edits

        repo.deleteProject(shop)

        assertEquals(edits + 1, store.edits)
        val stored = store.data.first()
        assertFalse(stored[projectsKey]!!.contains("shopping"))
        assertFalse(stored[projectsKey]!!.contains("Groceries"))
        assertEquals(listOf(idea), repo.tasks.first().map { it.id })
        assertFalse(stored[projectTasksKey]!!.contains("aisle"))
        assertFalse(stored[projectTasksKey]!!.contains("amount"))
    }

    @Test
    fun changeTypeAwayAndBackKeepsAislesHistoryAndAmounts() = test {
        val repo = open().repo
        val shop = repo.createProject("Groceries", ProjectType.SHOPPING)!!
        repo.addAisle(shop, "Pet food")
        val milk = repo.add("Milk", projectId = shop, amount = 2, aisle = "Dairy")!!
        val coffee = repo.add("Coffee", projectId = shop, aisle = "Pantry")!!
        repo.tick(coffee, "2026-12-10T10:00:00Z")
        repo.clearChecked(shop)
        val shopping = repo.project(shop).shopping
        val items = repo.tasks.first()

        repo.setProjectType(shop, ProjectType.SIMPLE_LIST)
        assertEquals(shopping, repo.project(shop).shopping)
        // What a Simple list does to an item keeps its amount and aisle.
        repo.setText(milk, "Oat milk")
        repo.setDone(milk, true)
        repo.setDone(milk, false)
        repo.setProjectType(shop, ProjectType.SHOPPING)

        assertEquals(shopping, repo.project(shop).shopping)
        assertEquals(items.map { it.copy(text = if (it.id == milk) "Oat milk" else it.text) }, repo.tasks.first())
    }

    @Test
    fun shoppingItemsStayOutOfTheCounts() = test {
        val repo = open().repo
        val shop = repo.createProject("Groceries", ProjectType.SHOPPING)!!
        repo.add("Milk", projectId = shop, amount = 2, aisle = "Dairy")

        assertEquals(TaskCounts(all = 0, today = 0, thisWeek = 0, thisSprint = 0, thisMonth = 0), repo.counts.first())
    }

    /** An in-memory store, with no Inbox move, that counts its edits. */
    private class CountingStore : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())
        private val mutex = Mutex()
        var edits = 0
            private set
        override val data: Flow<Preferences> = state

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            mutex.withLock {
                edits++
                transform(state.value).also { state.value = it }
            }
    }
}
