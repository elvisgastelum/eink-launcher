package com.elvisgastelum.einklauncher.domain.action

import com.elvisgastelum.einklauncher.domain.model.AppKey

/**
 * One type for every gesture and home-button choice. [storageId] is persisted, so the value of
 * an existing action must never change.
 */
sealed interface LauncherAction {
    val storageId: String

    data object RefreshScreen : LauncherAction {
        override val storageId: String = "refresh_screen"
    }

    data object AppList : LauncherAction {
        override val storageId: String = "app_list"
    }

    data object Search : LauncherAction {
        override val storageId: String = "search"
    }

    data object Settings : LauncherAction {
        override val storageId: String = "settings"
    }

    data object Tasks : LauncherAction {
        override val storageId: String = "tasks"
    }

    data object RecentApps : LauncherAction {
        override val storageId: String = "recent_apps"
    }

    data object NotificationsPanel : LauncherAction {
        override val storageId: String = "notifications_panel"
    }

    data object LockScreen : LauncherAction {
        override val storageId: String = "lock_screen"
    }

    data object DoNothing : LauncherAction {
        override val storageId: String = "nothing"
    }

    data class OpenApp(val app: AppKey) : LauncherAction {
        override val storageId: String get() = OPEN_APP_PREFIX + app.serialized
    }

    companion object {
        const val OPEN_APP_PREFIX = "open_app:"

        /** Every action without a parameter, in picker order. */
        val SIMPLE: List<LauncherAction> = listOf(
            RefreshScreen,
            AppList,
            Search,
            Settings,
            Tasks,
            RecentApps,
            NotificationsPanel,
            LockScreen,
            DoNothing,
        )

        /** Inverse of [storageId]; null, unknown or malformed values decode to [default]. */
        fun decode(storageId: String?, default: LauncherAction): LauncherAction {
            if (storageId == null) return default
            SIMPLE.firstOrNull { it.storageId == storageId }?.let { return it }
            if (storageId.startsWith(OPEN_APP_PREFIX)) {
                val key = AppKey.parse(storageId.removePrefix(OPEN_APP_PREFIX))
                if (key != null) return OpenApp(key)
            }
            return default
        }
    }
}
