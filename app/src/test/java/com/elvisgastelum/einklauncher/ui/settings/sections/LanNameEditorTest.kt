package com.elvisgastelum.einklauncher.ui.settings.sections

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.DeviceNameSource
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.SettingsDataStore
import com.elvisgastelum.einklauncher.data.settings.LauncherTypeface
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.ui.components.HeavyLine
import com.elvisgastelum.einklauncher.ui.components.PopUpHost
import com.elvisgastelum.einklauncher.ui.components.underlineRowsBelow
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import com.elvisgastelum.einklauncher.ui.theme.einkTypography
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LanNameEditorTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tmp = TemporaryFolder()

    private var job = Job()
    private lateinit var repository: SettingsRepository
    private var backs = 0
    private var phoneName: String? = "Hibreak S"

    @Before
    fun setUp() {
        compose.mainClock.autoAdvance = false
        repository = SettingsRepository(
            SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), File(tmp.root, "settings.preferences_pb")),
            DeviceNameSource { phoneName },
        )
    }

    @After
    fun tearDown() {
        runBlocking { job.cancelAndJoin() }
    }

    private fun settle() {
        repeat(4) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        compose.mainClock.advanceTimeByFrame()
    }

    /** Shows the editor with [name] stored, inside the theme and a pop-up host as in the settings pages. */
    private fun render(name: String = "hibreak-s") {
        compose.setContent {
            EInkTheme {
                // The screen paints its own background; the test paints it too so the pixels under the field are the background.
                Box(Modifier.fillMaxSize().background(EInkTheme.colors.background)) {
                    PopUpHost {
                        LanNameEditor(
                            repository = repository,
                            settings = LauncherSettings(lanName = name),
                            onBack = { backs++ },
                        )
                    }
                }
            }
        }
        settle()
    }

    private fun click(text: String) {
        compose.onAllNodes(hasText(text) and hasClickAction()).onFirst().performClick()
        settle()
    }

    private fun waitFor(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 5000
        while (!condition() && System.currentTimeMillis() < deadline) {
            Thread.sleep(20)
            settle()
        }
        assertTrue("expected state not reached within 5s", condition())
    }

    private fun stored() = runBlocking { repository.settings.first() }

    private fun field() = compose.onNode(hasContentDescription("Name"))

    private fun type(text: String) {
        field().performTextReplacement(text)
        settle()
    }

    private fun save() = compose.onAllNodes(hasText("Save") and hasClickAction()).onFirst()

    private fun hint() = compose.onNodeWithTag(LAN_NAME_HINT_TAG, useUnmergedTree = true)

    @Test
    fun fieldIsPrefilledWithTheStoredName() {
        render("kitchen")
        field().assertTextEquals("kitchen", includeEditableText = true)
    }

    @Test
    fun aValidNameKeepsSaveOnAndShowsTheGreyHint() {
        render()
        save().assertIsEnabled()
        hint().assertTextEquals("Letters, numbers and hyphens.")
        assertTrue(compose.onAllNodes(hasText(".local")).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun theNameFieldHasAHeavyUnderlineAndDotLocalInTheFieldStyle() {
        render()
        val heavyPx = with(compose.density) { HeavyLine.roundToPx() }
        assertEquals(heavyPx, field().underlineRowsBelow(compose.onRoot(), Color.White))
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(".local", useUnmergedTree = true).fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        val style = results.first().layoutInput.style
        val field = einkTypography(LauncherTypeface.DEFAULT, TextSize.DEFAULT).field
        assertEquals(FontWeight.Bold, style.fontWeight)
        assertEquals(field.fontSize, style.fontSize)
    }

    @Test
    fun aBadCharacterTurnsSaveOffAndSaysWhy() {
        render()
        type("hi break")
        save().assertIsNotEnabled()
        hint().assertTextEquals("Use only letters a to z, numbers and hyphens.")
    }

    @Test
    fun aHyphenAtTheEdgeTurnsSaveOffAndSaysWhy() {
        render()
        type("-x")
        save().assertIsNotEnabled()
        hint().assertTextEquals("A name can't start or end with a hyphen.")
    }

    @Test
    fun anEmptyNameTurnsSaveOffAndAsksForOne() {
        render()
        type("")
        save().assertIsNotEnabled()
        hint().assertTextEquals("Type a name.")
    }

    @Test
    fun sixtyFourLettersAreTooLong() {
        render()
        type("a".repeat(64))
        save().assertIsNotEnabled()
        hint().assertTextEquals("Use 63 characters or fewer.")
    }

    @Test
    fun resetPutsThePhonesNameBackAndSaveIsOnAgain() {
        render("kitchen")
        type("bad name")
        save().assertIsNotEnabled()
        click("Reset")
        save().assertIsEnabled()
        field().assertTextEquals("hibreak-s", includeEditableText = true)
        assertEquals("hibreak-s", stored().lanName)
        assertEquals(0, backs)
    }

    @Test
    fun resetFillsThePhonesNameAndSaveStoresItAsTyped() {
        runBlocking { repository.setLanName("kitchen") }
        render("kitchen")
        click("Reset")
        field().assertTextEquals("hibreak-s", includeEditableText = true)
        assertEquals("kitchen", stored().lanName)
        click("Save")
        waitFor { backs == 1 }
        assertEquals("hibreak-s", stored().lanName)
        phoneName = "Reader"
        assertEquals("hibreak-s", stored().lanName)
    }

    @Test
    fun saveWithoutChangesKeepsAStoredNameThatEqualsThePhonesDefault() {
        phoneName = "Kitchen"
        runBlocking { repository.setLanName("kitchen") }
        render("kitchen")
        click("Save")
        waitFor { backs == 1 }
        phoneName = "Reader"
        assertEquals("kitchen", stored().lanName)
    }

    @Test
    fun resetOnAPhoneWithNoUsableNamePutsEinkLauncher() {
        phoneName = "!!!"
        render("kitchen")
        type("bad name")
        click("Reset")
        save().assertIsEnabled()
        field().assertTextEquals("eink-launcher", includeEditableText = true)
        assertEquals("eink-launcher", stored().lanName)
        assertEquals(0, backs)
    }

    @Test
    fun savingStoresTheNormalizedNameAndGoesBack() {
        render()
        type("My-Phone")
        click("Save")
        waitFor { stored().lanName == "my-phone" }
        waitFor { backs == 1 }
    }

    @Test
    fun aQuickSecondSaveGoesBackOnlyOnce() {
        render()
        type("kitchen")
        save().performClick()
        field().performImeAction()
        save().performClick()
        waitFor { stored().lanName == "kitchen" }
        waitFor { backs >= 1 }
        settle()
        Thread.sleep(200)
        settle()
        assertEquals(1, backs)
    }

    @Test
    fun backDiscardsTheTypedName() {
        render()
        type("kitchen")
        click("Back")
        assertEquals("hibreak-s", stored().lanName)
        assertEquals(1, backs)
    }

    @Test
    fun imeDoneWithAnInvalidNameStoresNothing() {
        render()
        type("bad name")
        field().performImeAction()
        settle()
        Thread.sleep(200)
        settle()
        assertEquals("hibreak-s", stored().lanName)
        assertEquals(0, backs)
    }

    @Test
    fun imeDoneWithAValidNameSavesAndGoesBack() {
        render()
        type("kitchen")
        field().performImeAction()
        settle()
        waitFor { stored().lanName == "kitchen" }
        waitFor { backs == 1 }
    }
}
