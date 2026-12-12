package com.elvisgastelum.einklauncher.domain.tasks.shopping

import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TaskRules

/**
 * One group of the Shopping screen: a listed [aisle]'s open items, Other (aisle null, not in the cart), or In the
 * cart.
 */
data class ShoppingSection(val aisle: String?, val inCart: Boolean, val items: List<Task>)

/** Pure Shopping operations; each returns a new list and leaves untouched entries as they were. Aisles ignore case. */
object ShoppingRules {
    /** The most suggestions the add field offers. */
    const val MAX_SUGGESTIONS = 3

    /** The project's aisles in walking order; the defaults until they are first edited. */
    fun aisles(project: Project): List<String> = project.shopping?.aisles ?: ShoppingData.DEFAULT_AISLES

    /** Trimmed aisle name, or null when null or blank. */
    fun normalizeAisle(name: String?): String? = name?.trim()?.takeIf { it.isNotEmpty() }

    /** The amount when it is 1 to [ShoppingData.MAX_AMOUNT], else null. */
    fun normalizeAmount(amount: Int?): Int? = amount?.takeIf { it in 1..ShoppingData.MAX_AMOUNT }

    /**
     * Groups one project's [items] for the Shopping screen: each listed aisle that has open items in [aisles] order,
     * then Other (open items with no aisle or an unlisted one), then In the cart (every ticked item, whatever its
     * aisle). Items keep their manual order inside a section; empty sections are left out.
     */
    fun sections(items: List<Task>, aisles: List<String>): List<ShoppingSection> {
        val byOrder = items.sortedWith(compareBy<Task>({ it.order }, { it.id }))
        val open = byOrder.filter { !it.isDone }
        val listed = aisles.map { aisle ->
            ShoppingSection(aisle, false, open.filter { it.aisle.equals(aisle, ignoreCase = true) })
        }
        val other = open.filter { task -> aisles.none { it.equals(task.aisle, ignoreCase = true) } }
        val cart = ShoppingSection(null, true, byOrder.filter { it.isDone })
        return (listed + ShoppingSection(null, false, other) + cart).filter { it.items.isNotEmpty() }
    }

    /** Whether [name] (trimmed) is already listed, case ignored, other than [except] (the aisle being renamed). */
    fun aisleTaken(aisles: List<String>, name: String, except: String? = null): Boolean {
        val normalized = normalizeAisle(name) ?: return false
        return aisles.any { it.equals(normalized, ignoreCase = true) && !it.equals(except, ignoreCase = true) }
    }

    /** Appends [name] at the end; blank or already listed leaves the list unchanged. */
    fun addAisle(aisles: List<String>, name: String): List<String> {
        val normalized = normalizeAisle(name) ?: return aisles
        if (aisles.any { it.equals(normalized, ignoreCase = true) }) return aisles
        return aisles + normalized
    }

    /**
     * Renames [old] in place. Unchanged when [new] is blank, [old] is not listed, or [new] names another aisle;
     * changing only the case of [old] is allowed.
     */
    fun renameAisle(aisles: List<String>, old: String, new: String): List<String> {
        val normalized = normalizeAisle(new) ?: return aisles
        val index = aisles.indexOfFirst { it.equals(old, ignoreCase = true) }
        if (index < 0) return aisles
        if (aisles.indices.any { it != index && aisles[it].equals(normalized, ignoreCase = true) }) return aisles
        return aisles.toMutableList().also { it[index] = normalized }
    }

    /** Swaps [name] with its neighbour; [offset] is -1 (up) or +1 (down). Unchanged at the ends or when not listed. */
    fun moveAisle(aisles: List<String>, name: String, offset: Int): List<String> {
        val index = aisles.indexOfFirst { it.equals(name, ignoreCase = true) }
        if (index < 0) return aisles
        val target = index + offset
        if (offset == 0 || target !in aisles.indices) return aisles
        return aisles.toMutableList().also {
            it[index] = aisles[target]
            it[target] = aisles[index]
        }
    }

    /** Removes [name]; unchanged when not listed. */
    fun deleteAisle(aisles: List<String>, name: String): List<String> {
        if (aisles.none { it.equals(name, ignoreCase = true) }) return aisles
        return aisles.filter { !it.equals(name, ignoreCase = true) }
    }

    /**
     * Applies [edit] to the aisles of project [id] and stores the result. An edit that returns an equal list leaves
     * [projects] as it was, so a no-op never stores the defaults.
     */
    fun editAisles(projects: List<Project>, id: Long, edit: (List<String>) -> List<String>): List<Project> {
        val project = projects.firstOrNull { it.id == id } ?: return projects
        val current = aisles(project)
        val edited = edit(current)
        if (edited == current) return projects
        return updateShopping(projects, id) { it.copy(aisles = edited) }
    }

    /** Sets the amount of task [id]; null, 0, a negative or one above the maximum clears it. */
    fun setAmount(tasks: List<Task>, id: Long, amount: Int?): List<Task> =
        tasks.map { if (it.id == id) it.copy(amount = normalizeAmount(amount)) else it }

    /** Sets the aisle of task [id]; null or blank clears it. */
    fun setAisle(tasks: List<Task>, id: Long, aisle: String?): List<Task> =
        tasks.map { if (it.id == id) it.copy(aisle = normalizeAisle(aisle)) else it }

    /** Moves the items of [projectId] in aisle [old] to aisle [new]; a blank [new] leaves the list unchanged. */
    fun renameAisleOfItems(tasks: List<Task>, projectId: Long, old: String, new: String): List<Task> {
        val normalized = normalizeAisle(new) ?: return tasks
        return tasks.map {
            val match = it.projectId == projectId && it.aisle.equals(old, ignoreCase = true)
            if (match) it.copy(aisle = normalized) else it
        }
    }

    /**
     * Puts the ticked [cleared] items, newest ticked first, in front of [history]. One entry per name (case ignored,
     * the newest wins), at most [ShoppingData.MAX_HISTORY]; the oldest drop. Open items are ignored.
     */
    fun remember(history: List<BoughtItem>, cleared: List<Task>): List<BoughtItem> =
        (TaskRules.sortedDone(cleared).map { BoughtItem(it.text, it.amount, it.aisle) } + history)
            .distinctBy { it.text.lowercase() }
            .take(ShoppingData.MAX_HISTORY)

    /** Moves the history entries in aisle [old] to aisle [new]; a blank [new] leaves the list unchanged. */
    fun renameAisleInHistory(history: List<BoughtItem>, old: String, new: String): List<BoughtItem> {
        val normalized = normalizeAisle(new) ?: return history
        return history.map { if (it.aisle.equals(old, ignoreCase = true)) it.copy(aisle = normalized) else it }
    }

    /**
     * Up to [limit] earlier items for [query]: the ticked [items] newest first, then [history], one per name (the
     * newest wins), leaving out names already open in [items]. A name starting with the query ranks before one that
     * has a later word starting with it; recency order is kept within a rank. A blank query gives nothing.
     */
    fun suggestions(
        query: String,
        items: List<Task>,
        history: List<BoughtItem>,
        limit: Int = MAX_SUGGESTIONS,
    ): List<BoughtItem> {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) return emptyList()
        val onList = items.filter { !it.isDone }.map { it.text.lowercase() }.toSet()
        val candidates = (TaskRules.sortedDone(items).map { BoughtItem(it.text, it.amount, it.aisle) } + history)
            .distinctBy { it.text.lowercase() }
            .filter { it.text.lowercase() !in onList }
        return candidates
            .mapNotNull { item ->
                val words = item.text.lowercase().split(Regex("\\s+"))
                val rank = when {
                    item.text.lowercase().startsWith(needle) -> 0
                    words.drop(1).any { it.startsWith(needle) } -> 1
                    else -> null
                }
                rank?.let { it to item }
            }
            .sortedBy { it.first }
            .map { it.second }
            .take(limit)
    }

    /**
     * The newest ticked item of [projectId] named [text] (trimmed, case ignored), or null: picking its suggestion
     * unticks it instead of adding a second one.
     */
    fun newestTicked(tasks: List<Task>, projectId: Long, text: String): Task? {
        val name = text.trim()
        return TaskRules.sortedDone(tasks.filter { it.projectId == projectId })
            .firstOrNull { it.text.equals(name, ignoreCase = true) }
    }

    /** Applies [change] to the shopping data of project [id]; other projects stay, an unknown id changes nothing. */
    fun updateShopping(projects: List<Project>, id: Long, change: (ShoppingData) -> ShoppingData): List<Project> =
        projects.map { if (it.id == id) it.copy(shopping = change(it.shopping ?: ShoppingData())) else it }
}
