package com.elvisgastelum.einklauncher.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.notifications.NotificationApp
import com.elvisgastelum.einklauncher.notifications.NotificationStatus
import com.elvisgastelum.einklauncher.ui.permissions.LocalOptInServices

private const val BADGE_DESCRIPTION = "Has notifications"

/**
 * Gives the badge of each favorite: the returned function maps a favorite to the badge's spoken description,
 * or null for no badge. A favorite has a badge when its app (same package and user) has notifications; nothing
 * shows while the badges setting is off or the notification listener is unavailable. Only a change in which
 * favorites have notifications redraws the rows, not a change of the total.
 */
@Composable
fun rememberFavoriteBadges(favorites: List<AppEntry>, settings: LauncherSettings): (AppEntry) -> String? {
    val status by LocalOptInServices.current.notificationStatus.status.collectAsState()
    val showBadges = settings.showNotificationBadges
    val badged by remember(favorites, showBadges) {
        derivedStateOf<Set<AppKey>> {
            val current = status
            if (!showBadges || current !is NotificationStatus.Available) {
                emptySet()
            } else {
                favorites.mapNotNullTo(HashSet()) { entry ->
                    val app = NotificationApp(entry.key.flattenedComponent.substringBefore('/'), entry.key.userSerial)
                    entry.key.takeIf { app in current.apps }
                }
            }
        }
    }
    return remember(favorites, showBadges) {
        { entry: AppEntry -> if (entry.key in badged) BADGE_DESCRIPTION else null }
    }
}
