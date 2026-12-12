package com.elvisgastelum.einklauncher.data.tasks

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.shopping.BoughtItem
import com.elvisgastelum.einklauncher.domain.tasks.shopping.ShoppingData
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.Instant

/** The stored shape of a Shopping list (MVP-132): optional fields that a file without them reads past. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ShoppingCodecTest {
    private val createdAt = Instant.parse("2026-12-12T09:15:30Z")

    @Test
    fun aProjectsAislesAndHistoryRoundTripUnderShopping() {
        val shopping = ShoppingData(
            aisles = listOf("Produce", "Meat & fish"),
            history = listOf(BoughtItem("Milk", amount = 2, aisle = "Dairy"), BoughtItem("Rye bread")),
        )
        val project = Project(3, "Groceries", ProjectType.SHOPPING, 1, createdAt, shopping = shopping)

        val json = ProjectCodec.encode(listOf(project))

        assertEquals(
            """{"aisles":["Produce","Meat & fish"],"history":[{"text":"Milk","amount":2,"aisle":"Dairy"},""" +
                """{"text":"Rye bread"}]}""",
            JSONArray(json).getJSONObject(0).getJSONObject("shopping").toString(),
        )
        assertEquals(listOf(project), ProjectCodec.decode(json))
    }

    @Test
    fun aProjectWithoutShoppingDataStoresNoShoppingKey() {
        val json = ProjectCodec.encode(listOf(Project(1, "Groceries", ProjectType.SHOPPING, 1, createdAt)))

        assertFalse(JSONArray(json).getJSONObject(0).has("shopping"))
        assertNull(ProjectCodec.decode(json).single().shopping)
    }

    @Test
    fun anUneditedAisleListIsNotStoredAndAnEmptyOneIs() {
        val unedited = ProjectCodec.encode(
            listOf(Project(1, "Groceries", ProjectType.SHOPPING, 1, createdAt, shopping = ShoppingData(history = listOf(BoughtItem("Milk"))))),
        )
        val emptied = ProjectCodec.encode(
            listOf(Project(1, "Groceries", ProjectType.SHOPPING, 1, createdAt, shopping = ShoppingData(aisles = emptyList()))),
        )

        assertNull(ProjectCodec.decode(unedited).single().shopping!!.aisles)
        assertEquals(emptyList<String>(), ProjectCodec.decode(emptied).single().shopping!!.aisles)
    }

    @Test
    fun malformedShoppingDataReadsAsNoneOrIsSkipped() {
        fun shoppingOf(value: String) = ProjectCodec.decode(
            """[{"id":1,"name":"Groceries","type":"shopping","order":1,"createdAt":"2026-12-12T09:15:30Z",""" +
                """"shopping":$value}]""",
        ).single().shopping

        assertNull(shoppingOf("\"aisles\""))
        assertNull(shoppingOf("[]"))
        assertEquals(ShoppingData(), shoppingOf("""{"aisles":"Dairy","history":{}}"""))
        assertEquals(
            ShoppingData(
                aisles = listOf("Produce", "Dairy"),
                history = listOf(BoughtItem("Milk"), BoughtItem("Eggs", amount = 12)),
            ),
            shoppingOf(
                """{"aisles":[" Produce ","",7,"Dairy","dairy"],"history":[{"text":"Milk","amount":0,"aisle":" "},""" +
                    """{"text":"  "},"Eggs",{"amount":2},{"text":"Eggs","amount":12}]}""",
            ),
        )
    }

    @Test
    fun anItemsAmountAndAisleRoundTripAndAreLeftOutWhenNotSet() {
        val tasks = listOf(
            Task(id = 1, text = "Milk", order = 1, projectId = 3, amount = 2, aisle = "Dairy"),
            Task(id = 2, text = "Rye bread", order = 2, projectId = 3),
        )

        val json = TaskCodec.encode(tasks)

        assertEquals(
            """[{"id":1,"project":3,"text":"Milk","priority":"medium","order":1,"amount":2,"aisle":"Dairy"},""" +
                """{"id":2,"project":3,"text":"Rye bread","priority":"medium","order":2}]""",
            json,
        )
        assertEquals(tasks, TaskCodec.decode(json, TaskCodec.FORMAT_VERSION))
    }

    @Test
    fun aMalformedAmountOrAisleReadsAsNone() {
        val json = "[" +
            """{"id":1,"project":3,"text":"A","priority":"medium","order":1,"amount":0,"aisle":"  "},""" +
            """{"id":2,"project":3,"text":"B","priority":"medium","order":2,"amount":"two","aisle":4},""" +
            """{"id":3,"project":3,"text":"C","priority":"medium","order":3,"amount":1000}""" +
            "]"

        val tasks = TaskCodec.decode(json, TaskCodec.FORMAT_VERSION)

        assertEquals(listOf(1L, 2L, 3L), tasks.map { it.id })
        assertEquals(listOf(null, null, null), tasks.map { it.amount })
        assertEquals(listOf(null, null, null), tasks.map { it.aisle })
    }
}
