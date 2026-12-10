package com.elvisgastelum.einklauncher.ui.home

import androidx.compose.runtime.Composable
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.domain.model.AppEntry

/**
 * Gives the badge of each favorite: the returned function maps a favorite to the badge's spoken description,
 * or null for no badge. Placeholder that always returns null; MVP-56 fills it.
 */
@Composable
@Suppress("UNUSED_PARAMETER")
fun rememberFavoriteBadges(favorites: List<AppEntry>, settings: LauncherSettings): (AppEntry) -> String? =
    { null }
