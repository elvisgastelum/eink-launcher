package com.elvisgastelum.einklauncher.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.accessibility.AccessibilitySystemActions
import com.elvisgastelum.einklauncher.data.settings.AppRowLayout
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.LauncherTypeface
import com.elvisgastelum.einklauncher.data.settings.ThemeMode
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.notifications.NotificationApp
import com.elvisgastelum.einklauncher.notifications.NotificationStatus
import com.elvisgastelum.einklauncher.notifications.NotificationStatusSource
import com.elvisgastelum.einklauncher.ui.components.LAUNCHER_APP_ROW_BADGE_TAG
import com.elvisgastelum.einklauncher.ui.permissions.LocalOptInServices
import com.elvisgastelum.einklauncher.ui.permissions.OptInServices
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The asterisk of a favorite with notifications: matching, settings, availability and redraws. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp")
class FavoriteBadgesTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private class FakeSource(initial: NotificationStatus) : NotificationStatusSource {
        override val status = MutableStateFlow(initial)
    }

    private val source = FakeSource(NotificationStatus.Unavailable)
    private var settings by mutableStateOf(LauncherSettings(firstRunDone = true))
    private var clockMinutes = 0
    private var pageFlips = 0

    @Before
    fun setUp() {
        compose.mainClock.autoAdvance = false
    }

    private fun settle() {
        repeat(2) {
            compose.mainClock.advanceTimeBy(1_000)
            compose.waitForIdle()
        }
    }

    private fun entry(pkg: String, serial: Long = 0) =
        AppEntry(AppKey("com.example.$pkg/.Main", serial), label = "App $pkg", isSystemApp = false, isHidden = false)

    private fun app(pkg: String, serial: Long = 0) = NotificationApp("com.example.$pkg", serial)

    private fun available(total: Int, vararg apps: NotificationApp) =
        NotificationStatus.Available(total, apps.toSet())

    private fun showHome(favorites: List<AppEntry>) {
        compose.setContent {
            CompositionLocalProvider(LocalOptInServices provides OptInServices(source, AccessibilitySystemActions())) {
                EInkTheme(theme = ThemeMode.LIGHT, typeface = LauncherTypeface.INTER, textSize = settings.textSize) {
                    HomeScreen(
                        favorites = favorites,
                        settings = settings,
                        onLaunch = {},
                        onLongPress = {},
                        onOpenSettings = {},
                        onClockMinute = { clockMinutes++ },
                        onPageFlip = { pageFlips++ },
                    )
                }
            }
        }
        settle()
    }

    private fun badges() = compose.onAllNodesWithTag(LAUNCHER_APP_ROW_BADGE_TAG, useUnmergedTree = true).fetchSemanticsNodes().size

    private fun update(status: NotificationStatus) {
        source.status.value = status
        settle()
    }

    @Test
    fun matchingFavoriteShowsBadgeInBothLayouts() {
        source.status.value = available(3, app("a"))
        AppRowLayout.entries.forEach { layout ->
            settings = LauncherSettings(appRowLayout = layout, firstRunDone = true)
            showHome(listOf(entry("a"), entry("b")))
            assertEquals("layout $layout", 1, badges())
            compose.activityRule.scenario.recreate()
        }
    }

    @Test
    fun otherUserSerialDoesNotMatch() {
        source.status.value = available(1, app("a", serial = 10))
        showHome(listOf(entry("a", serial = 0)))
        assertEquals(0, badges())
    }

    @Test
    fun noBadgeWhileUnavailable() {
        showHome(listOf(entry("a")))
        assertEquals(0, badges())
        update(available(1, app("a")))
        assertEquals(1, badges())
        update(NotificationStatus.Unavailable)
        assertEquals(0, badges())
    }

    @Test
    fun noBadgeWhenSettingIsOff() {
        source.status.value = available(1, app("a"))
        settings = LauncherSettings(showNotificationBadges = false, firstRunDone = true)
        showHome(listOf(entry("a")))
        assertEquals(0, badges())
        settings = settings.copy(showNotificationBadges = true)
        settle()
        assertEquals(1, badges())
    }

    @Test
    fun notificationChangesCallNeitherClockNorPageFlip() {
        showHome(listOf(entry("a")))
        update(available(1, app("a")))
        update(available(5, app("a")))
        update(NotificationStatus.Unavailable)
        assertEquals(0, clockMinutes)
        assertEquals(0, pageFlips)
    }

    @Test
    fun totalChangeWithSameAppsDoesNotRedrawTheReader() {
        source.status.value = available(1, app("a"))
        val favorites = listOf(entry("a"), entry("b"))
        var reads = 0
        var seen: List<String?> = emptyList()
        compose.setContent {
            CompositionLocalProvider(LocalOptInServices provides OptInServices(source, AccessibilitySystemActions())) {
                val badgeFor = rememberFavoriteBadges(favorites, settings)
                val descriptions = favorites.map(badgeFor)
                SideEffect {
                    reads++
                    seen = descriptions
                }
                Text(descriptions.joinToString())
            }
        }
        settle()
        assertEquals(listOf("Has notifications", null), seen)
        val before = reads

        update(available(9, app("a")))
        assertEquals(before, reads)

        update(available(9, app("a"), app("b")))
        assertEquals(listOf("Has notifications", "Has notifications"), seen)
        assert(reads > before)

        update(available(2, app("c")))
        assertEquals(listOf<String?>(null, null), seen)
        assertNull(seen[0])
    }
}
