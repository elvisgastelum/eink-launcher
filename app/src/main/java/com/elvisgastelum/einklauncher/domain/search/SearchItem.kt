package com.elvisgastelum.einklauncher.domain.search

/**
 * One searchable entry, keyed by the caller's own identity [K].
 *
 * The matcher searches whatever [label] the caller supplies, e.g. a custom label instead of the
 * app's original name. Hidden items are never returned by the matcher; [isSettings] marks the
 * launcher's own settings entry, which Enter only opens on an exact match.
 */
data class SearchItem<K>(
    val key: K,
    val label: String,
    val hidden: Boolean,
    val isSettings: Boolean = false,
)
