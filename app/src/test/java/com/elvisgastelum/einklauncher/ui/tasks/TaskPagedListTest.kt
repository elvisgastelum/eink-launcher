package com.elvisgastelum.einklauncher.ui.tasks

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w600dp-h1400dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TaskPagedListTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var widthDp by mutableStateOf(WIDE_DP)
    private var heightDp by mutableStateOf(AREA_HEIGHT_DP)
    private var textSize by mutableStateOf(TextSize.DEFAULT)

    private val tasks = (0 until 12).map { i ->
        Task(id = i.toLong(), text = "Book the dentist visit $i", order = i.toLong())
    }

    private fun show() {
        compose.setContent {
            EInkTheme(textSize = textSize) {
                Box(Modifier.width(widthDp.dp).height(heightDp.dp)) {
                    TaskPagedList(
                        tasks = tasks,
                        title = ::taskTitle,
                        subtitle = { null },
                        page = 0,
                        onPageChange = {},
                        modifier = Modifier.fillMaxSize(),
                    ) { task ->
                        TaskRow(taskTitle(task), null, checked = false, onToggle = {})
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun hasDots(): Boolean = compose.onAllNodesWithTag("pageDots").fetchSemanticsNodes().isNotEmpty()

    private fun hasDot(index: Int): Boolean =
        compose.onAllNodesWithTag("pageDot:$index").fetchSemanticsNodes().isNotEmpty()

    @Test
    fun `narrowing the area in the same composition adds pages`() {
        show()
        assertTrue("rows should fit one page at the wide width", !hasDots())

        compose.runOnIdle { widthDp = NARROW_DP }
        compose.waitForIdle()

        assertTrue("rows should wrap into more than one page at the narrow width", hasDots())
        assertTrue(hasDot(1))
    }

    @Test
    fun `a larger text size in the same composition adds pages`() {
        show()
        assertTrue("rows should fit one page at the default text size", !hasDots())

        compose.runOnIdle { textSize = TextSize.XL }
        compose.waitForIdle()

        assertTrue("rows should overflow into more than one page at the largest text size", hasDots())
        assertTrue(hasDot(1))
    }

    private companion object {
        const val WIDE_DP = 480
        const val NARROW_DP = 200
        const val AREA_HEIGHT_DP = 1200
    }
}
