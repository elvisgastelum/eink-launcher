package com.elvisgastelum.einklauncher.lan

import java.security.SecureRandom
import java.util.Base64

/**
 * Selections waiting behind a Move or Delete dialog (screens 27b and 27c). The selection bar POSTs the ticked
 * names once; the dialog then is an ordinary GET page that names the selection by a random id, so a big
 * selection never has to fit in an address, and browsing folders in the Move dialog or going back with Cancel
 * keeps it.
 *
 * A selection is only a list for showing a dialog: the dialog's own form sends the names again, and every
 * name is checked again before anything changes. Each selection is tied to its folder, so an id never names
 * items in another one. Only the most recent few are kept.
 */
internal class LanSelections(private val random: SecureRandom) {
    private class Stored(val folder: String, val names: List<String>)

    private val stored = object : LinkedHashMap<String, Stored>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Stored>?): Boolean = size > MAX_KEPT
    }

    /** Keeps [names], items of the folder at [folder] (a `?path=` value), and returns the id that names them. */
    fun put(folder: String, names: List<String>): String {
        val id = ByteArray(ID_BYTES).also(random::nextBytes).let { Base64.getUrlEncoder().withoutPadding().encodeToString(it) }
        synchronized(stored) { stored[id] = Stored(folder, names.toList()) }
        return id
    }

    /** The names [id] keeps for the folder at [folder], or null when it is unknown, too old or for another folder. */
    fun get(id: String, folder: String): List<String>? = synchronized(stored) { stored[id]?.takeIf { it.folder == folder }?.names }

    private companion object {
        const val ID_BYTES = 16
        const val MAX_KEPT = 8
    }
}
