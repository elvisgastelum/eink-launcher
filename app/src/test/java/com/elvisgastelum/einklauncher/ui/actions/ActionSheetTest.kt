package com.elvisgastelum.einklauncher.ui.actions

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.SettingsDataStore
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.data.settings.ThemeMode
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.components.HeavyLine
import com.elvisgastelum.einklauncher.ui.components.POP_UP_VEIL_TAG
import com.elvisgastelum.einklauncher.ui.components.TextActionStyle
import com.elvisgastelum.einklauncher.ui.components.TextActionStyleKey
import com.elvisgastelum.einklauncher.ui.components.underlineRowsBelow
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import com.elvisgastelum.einklauncher.ui.theme.einkColors
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

private class FakeSystemActions(var result: Boolean = true) : AppSystemActions {
    val infoCalls = mutableListOf<AppKey>()
    val uninstallCalls = mutableListOf<AppKey>()

    override fun openAppInfo(key: AppKey): Boolean {
        infoCalls += key
        return result
    }

    override fun uninstall(key: AppKey): Boolean {
        uninstallCalls += key
        return result
    }
}

/** Delegates to [delegate] but holds every write until [gate] completes. */
private class GatedDataStore(
    private val delegate: DataStore<Preferences>,
    private val gate: CompletableDeferred<Unit>,
) : DataStore<Preferences> {
    override val data: Flow<Preferences> = delegate.data

    /** True once a held write has finished, so the caller resumes in the same step. */
    @Volatile
    var written = false
        private set

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
        gate.await()
        return delegate.updateData(transform).also { written = true }
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ActionSheetTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tmp = TemporaryFolder()

    private val job = Job()
    private lateinit var repository: SettingsRepository
    private val fake = FakeSystemActions()
    private var dismissed = 0

    @Before
    fun setUp() {
        compose.mainClock.autoAdvance = false
        repository = SettingsRepository(
            SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), File(tmp.root, "settings.preferences_pb")),
        )
    }

    @After
    fun tearDown() {
        runBlocking { job.cancelAndJoin() }
    }

    private val userKey = AppKey("com.example.a/.Main", 10)

    private fun target(system: Boolean = false, key: AppKey = userKey) =
        AppEntry(key, label = "App A", isSystemApp = system, isHidden = false)

    private var moves = 0
    private var bodyStyle: TextStyle? = null

    private fun show(
        target: AppEntry = target(),
        isFavorite: Boolean = false,
        onMove: (() -> Unit)? = null,
        theme: ThemeMode = ThemeMode.DEFAULT,
    ) {
        compose.setContent {
            EInkTheme(theme = theme) {
                bodyStyle = EInkTheme.typography.body
                ActionSheet(target, isFavorite, repository, onDismiss = { dismissed++ }, systemActions = fake, onMove = onMove)
            }
        }
        settle()
    }

    private fun settle() {
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame()
    }

    private fun click(text: String) {
        compose.onNodeWithText(text).performClick()
        settle()
    }

    private fun exists(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    /** DataStore writes run on Dispatchers.IO: poll until [condition] holds. */
    private fun awaitValue(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 5_000
        while (!condition() && System.currentTimeMillis() < deadline) {
            settle()
            Thread.sleep(20)
        }
        assertTrue("condition not met in time", condition())
        settle()
    }

    private fun favorites() = runBlocking { repository.favorites.first() }

    @Test
    fun allRowsShownForUserApp() {
        show()
        listOf("App A", "Add to favorites", "Rename", "Hide", "App info", "Uninstall", "Cancel")
            .forEach { assertTrue(it, exists(it)) }
    }

    @Test
    fun favoriteFromHomeListsMoveFirst() {
        show(isFavorite = true, onMove = { moves++ })
        val labels = listOf("Move", "Remove from favorites", "Rename", "Hide", "App info", "Uninstall")
        val tops = labels.map { compose.onNode(hasText(it) and hasClickAction()).getBoundsInRoot().top }
        assertEquals("items top to bottom: $labels", tops.sorted(), tops)
    }

    @Test
    fun moveStartsTheMoveAndClosesTheSheet() {
        show(isFavorite = true, onMove = { moves++ })
        click("Move")
        assertEquals(1, moves)
        assertEquals(1, dismissed)
    }

    @Test
    fun favoriteFromTheAppListHasNoMove() {
        show(isFavorite = true)
        assertFalse(exists("Move"))
        assertTrue(exists("Remove from favorites"))
    }

    @Test
    fun appThatIsNotAFavoriteHasNoMove() {
        show(isFavorite = false, onMove = { moves++ })
        assertFalse(exists("Move"))
        assertTrue(exists("Add to favorites"))
    }

    @Test
    fun menuDimsTheScreenBehindIt() {
        show()
        assertTrue(compose.onAllNodes(hasTestTag(POP_UP_VEIL_TAG)).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun systemAppHasNoUninstall() {
        show(target(system = true))
        assertFalse(exists("Uninstall"))
        listOf("Add to favorites", "Rename", "Hide", "App info", "Cancel").forEach { assertTrue(it, exists(it)) }
    }

    @Test
    fun removeFromFavoritesRemovesAndDismisses() {
        runBlocking { repository.addFavorite(userKey) }
        show(isFavorite = true)
        assertFalse(exists("Add to favorites"))
        click("Remove from favorites")
        awaitValue { favorites().isEmpty() && dismissed == 1 }
    }

    @Test
    fun addToFavoritesAddsAndDismisses() {
        show()
        click("Add to favorites")
        awaitValue { favorites() == listOf(userKey) && dismissed == 1 }
    }

    @Test
    fun fullFavoritesShowsMessageAndStaysOpen() {
        runBlocking { (1..24).forEach { repository.addFavorite(AppKey("com.example.f$it/.Main", 0)) } }
        show()
        click("Add to favorites")
        awaitValue { exists("Favorites are full (24). Remove one first.") }
        assertEquals(24, favorites().size)
        assertFalse(userKey in favorites())
        assertEquals(0, dismissed)
    }

    @Test
    fun hideStoresHiddenDropsFavoriteAndDismisses() {
        runBlocking { repository.addFavorite(userKey) }
        show(isFavorite = true)
        click("Hide")
        awaitValue { dismissed == 1 }
        assertTrue(userKey in runBlocking { repository.hiddenApps.first() })
        assertFalse(userKey in favorites())
    }

    @Test
    fun renameSavesCustomLabelAndDismisses() {
        show()
        click("Rename")
        assertFalse(exists("Hide"))
        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("Mail")
        settle()
        click("Save")
        awaitValue { dismissed == 1 }
        assertEquals("Mail", runBlocking { repository.customLabels.first() }[userKey])
    }

    @Test
    fun renameFieldIsPrefilledAndAcceptsTyping() {
        show()
        click("Rename")
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("X")
        settle()
        assertTrue(compose.onAllNodes(hasText("X", substring = true) and hasText("App A", substring = true) and hasSetTextAction()).fetchSemanticsNodes().isNotEmpty())
    }

    // Pins the existing caller's behaviour, which the new optional NoMotionTextField parameter must not change.
    @Test
    fun renameFieldKeepsTheCursorWhereItIsTodayForThePrefilledName() {
        show()
        click("Rename")
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("x")
        settle()
        assertEquals("xApp A", compose.onAllNodes(hasSetTextAction())[0].fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
    }

    @Test
    fun cancelInRenameReturnsToRows() {
        show()
        click("Rename")
        assertFalse(exists("Hide"))
        click("Cancel")
        assertTrue(exists("Hide"))
        assertTrue(exists("Rename"))
        assertEquals(0, dismissed)
    }

    private fun assertRenameHintIsGrey(mode: ThemeMode) {
        show(theme = mode)
        click("Rename")
        val style = laidOutStyle("Leave empty to use the app's own name.")
        assertEquals("$mode hint colour", einkColors(mode).divider, style.color)
        assertNotEquals("$mode hint must not be the solid text colour", einkColors(mode).content, style.color)
        assertEquals(bodyStyle!!.fontSize, style.fontSize)
        assertEquals(bodyStyle!!.fontWeight, style.fontWeight)
    }

    @Test
    fun renameHintIsGreyAtTheBodySizeInTheLightTheme() = assertRenameHintIsGrey(ThemeMode.LIGHT)

    @Test
    fun renameHintIsGreyAtTheBodySizeInTheDarkTheme() = assertRenameHintIsGrey(ThemeMode.DARK)

    private fun assertStyle(text: String, style: TextActionStyle) {
        compose.onNode(hasText(text) and hasClickAction())
            .assert(SemanticsMatcher.expectValue(TextActionStyleKey, style))
    }

    @Test
    fun renameStateUsesMainSaveAndPlainCancel() {
        show()
        click("Rename")
        assertStyle("Save", TextActionStyle.Main)
        assertStyle("Cancel", TextActionStyle.Plain)
    }

    @Test
    fun menuStateCancelIsPlain() {
        show()
        assertStyle("Cancel", TextActionStyle.Plain)
    }

    /** The sheet fills the width of the test root, so the root bounds are the sheet bounds. */
    private fun sheetBounds() = compose.onRoot().getBoundsInRoot()

    private fun clickableBounds(text: String) =
        compose.onNode(hasText(text) and hasClickAction()).getBoundsInRoot()

    private fun laidOutStyle(text: String): TextStyle {
        val node = compose.onNode(hasText(text)).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
        return results.first().layoutInput.style
    }

    @Test
    fun menuItemsUseTheAppListRoleAndAreOnlyAsWideAsTheirText() {
        show()
        val style = laidOutStyle("Rename")
        assertEquals(28.sp, style.fontSize)
        assertEquals(FontWeight.Bold, style.fontWeight)
        val sheet = sheetBounds()
        val item = clickableBounds("Rename")
        val itemWidth = item.right.value - item.left.value
        val sheetWidth = sheet.right.value - sheet.left.value
        assertTrue("item $itemWidth not under half of $sheetWidth", itemWidth < sheetWidth / 2)
        assertEquals(sheet.left.value + 16f, item.left.value, 1f)
    }

    @Test
    fun menuCancelIsPlainAtTheRightEdge() {
        show()
        assertStyle("Cancel", TextActionStyle.Plain)
        assertEquals(sheetBounds().right.value - 16f, clickableBounds("Cancel").right.value, 1f)
    }

    @Test
    fun renameShowsTitleHintAndCancelThenSaveAtTheRight() {
        show()
        click("Rename")
        compose.onNodeWithText("Rename App A").assertIsDisplayed()
        compose.onNodeWithText("Leave empty to use the app's own name.").assertIsDisplayed()
        val sheet = sheetBounds()
        val save = clickableBounds("Save")
        val cancel = clickableBounds("Cancel")
        assertEquals(sheet.right.value - 16f, save.right.value, 1f)
        assertTrue("cancel ${cancel.right} > save ${save.left}", cancel.right.value <= save.left.value)
        assertEquals((save.top.value + save.bottom.value) / 2, (cancel.top.value + cancel.bottom.value) / 2, 1f)
    }

    @Test
    fun savingABlankNameUsesTheAppsOwnName() {
        runBlocking { repository.setCustomLabel(userKey, "Mail") }
        show()
        click("Rename")
        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("   ")
        settle()
        click("Save")
        awaitValue { dismissed == 1 }
        assertFalse(userKey in runBlocking { repository.customLabels.first() })
    }

    @Test
    fun appInfoCallsSystemWithExactKeyAndDismisses() {
        show()
        click("App info")
        assertEquals(listOf(userKey), fake.infoCalls)
        assertEquals(1, dismissed)
    }

    @Test
    fun appInfoFailureShowsMessageAndStays() {
        fake.result = false
        show()
        click("App info")
        assertEquals(listOf(userKey), fake.infoCalls)
        assertTrue(exists("Could not open app info."))
        assertEquals(0, dismissed)
    }

    @Test
    fun uninstallCallsSystemWithExactKeyAndDismisses() {
        show()
        click("Uninstall")
        assertEquals(listOf(userKey), fake.uninstallCalls)
        assertEquals(1, dismissed)
    }

    @Test
    fun uninstallFailureShowsMessageAndStays() {
        fake.result = false
        show()
        click("Uninstall")
        assertEquals(listOf(userKey), fake.uninstallCalls)
        assertTrue(exists("Could not start uninstall."))
        assertEquals(0, dismissed)
    }

    @Test
    fun cancelDismisses() {
        show()
        click("Cancel")
        assertEquals(1, dismissed)
    }

    @Test
    fun androidActionsReturnFalseForUnknownProfile() {
        val actions = AndroidAppSystemActions(ApplicationProvider.getApplicationContext())
        val key = AppKey("com.example.a/.Main", 999)
        assertFalse(actions.openAppInfo(key))
        assertFalse(actions.uninstall(key))
    }

    @Test
    fun staleWriteOutcomeDoesNotCloseAnotherAppsSheet() {
        val gate = CompletableDeferred<Unit>()
        val store = GatedDataStore(
            SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), File(tmp.root, "gated.preferences_pb")),
            gate,
        )
        val gatedRepository = SettingsRepository(store)
        val appB = AppEntry(AppKey("com.example.b/.Main", 10), label = "App B", isSystemApp = false, isHidden = false)
        var current by mutableStateOf<AppEntry?>(target())
        compose.setContent {
            EInkTheme {
                ActionSheet(current, false, gatedRepository, onDismiss = { dismissed++ }, systemActions = fake)
            }
        }
        settle()
        click("Hide")
        current = appB
        settle()
        assertTrue(exists("App B"))
        gate.complete(Unit)
        awaitValue { store.written }
        assertTrue(userKey in runBlocking { gatedRepository.hiddenApps.first() })
        assertEquals(0, dismissed)
        assertTrue(exists("App B"))
        assertTrue(exists("Hide"))
        assertFalse(exists("Could not save. Try again."))
    }

    @Test
    fun messageIsPoliteLiveRegion() {
        fake.result = false
        show()
        click("App info")
        val node = compose.onNodeWithText("Could not open app info.").fetchSemanticsNode()
        assertEquals(LiveRegionMode.Polite, node.config[SemanticsProperties.LiveRegion])
    }

    @Test
    fun renameFieldHasAccessibleName() {
        show()
        click("Rename")
        val namedField = hasContentDescription("New name") and hasSetTextAction()
        assertTrue(compose.onAllNodes(namedField).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun renameFieldHasOneHeavyUnderline() {
        show()
        click("Rename")
        val heavyPx = with(compose.density) { HeavyLine.roundToPx() }
        val field = compose.onNodeWithContentDescription("New name")
        assertEquals(heavyPx, field.underlineRowsBelow(compose.onRoot(), Color.White))
    }
}
