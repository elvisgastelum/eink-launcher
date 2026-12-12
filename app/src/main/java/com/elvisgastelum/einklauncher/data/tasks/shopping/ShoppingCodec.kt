package com.elvisgastelum.einklauncher.data.tasks.shopping

import com.elvisgastelum.einklauncher.domain.tasks.shopping.BoughtItem
import com.elvisgastelum.einklauncher.domain.tasks.shopping.ShoppingData
import com.elvisgastelum.einklauncher.domain.tasks.shopping.ShoppingRules
import org.json.JSONArray
import org.json.JSONObject

/**
 * Stored shape of a project's [ShoppingData]: an object under the project entry's [KEY], with `aisles` (an array of
 * names, written once the list is edited) and `history` (an array of `{"text", "amount"?, "aisle"?}` objects, written
 * once it holds an item). Both are optional, so a project stored without them reads as it did.
 */
internal object ShoppingCodec {
    const val KEY = "shopping"

    fun toJson(data: ShoppingData): JSONObject {
        val json = JSONObject()
        data.aisles?.let { aisles -> json.put("aisles", JSONArray().apply { aisles.forEach { put(it) } }) }
        if (data.history.isNotEmpty()) {
            val history = JSONArray()
            data.history.forEach { item ->
                val entry = JSONObject().put("text", item.text)
                item.amount?.let { entry.put("amount", it) }
                item.aisle?.let { entry.put("aisle", it) }
                history.put(entry)
            }
            json.put("history", history)
        }
        return json
    }

    /**
     * Null unless [raw] is an object. Within it, `aisles` that is not an array reads as never edited (null); blank or
     * repeated names (case ignored) are skipped. History entries without a non-blank text are skipped, and an amount out
     * of range or a blank aisle reads as none.
     */
    fun fromJson(raw: Any?): ShoppingData? {
        val json = raw as? JSONObject ?: return null
        val aisles = json.optJSONArray("aisles")?.let { array ->
            val names = mutableListOf<String>()
            for (index in 0 until array.length()) {
                val name = ShoppingRules.normalizeAisle(array.opt(index) as? String) ?: continue
                if (names.none { it.equals(name, ignoreCase = true) }) names += name
            }
            names
        }
        val history = mutableListOf<BoughtItem>()
        json.optJSONArray("history")?.let { array ->
            for (index in 0 until array.length()) {
                val entry = array.optJSONObject(index) ?: continue
                val text = (entry.opt("text") as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: continue
                history += BoughtItem(
                    text = text,
                    amount = (entry.opt("amount") as? Number)?.toLong()?.takeIf { it in 1..ShoppingData.MAX_AMOUNT }
                        ?.toInt(),
                    aisle = ShoppingRules.normalizeAisle(entry.opt("aisle") as? String),
                )
            }
        }
        return ShoppingData(aisles = aisles, history = history)
    }
}
