package com.elvisgastelum.einklauncher.ui.nomotion

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NoMotionSourceScanTest {
    private val forbidden = listOf(
        Regex("""\bAnimatedVisibility\b"""),
        Regex("""\bAnimatedContent\b"""),
        Regex("""\bCrossfade\b"""),
        Regex("""\banimate\w*AsState\b"""),
        Regex("""\bupdateTransition\b"""),
        Regex("""\brememberInfiniteTransition\b"""),
        Regex("""\banimateContentSize\b"""),
        Regex("""\bModalBottomSheet\b"""),
        Regex("""\bAlertDialog\b"""),
        Regex("""\bDialog\s*\("""),
        Regex("""\bimePadding\b"""),
        Regex("""WindowInsets\.ime\b(?!Animation)"""),
    )

    /**
     * Replaces comments with spaces (keeping newlines) so line numbers stay accurate.
     * String and char literals are copied verbatim and never start a comment.
     */
    private fun stripComments(text: String): String {
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            if (text.startsWith("\"\"\"", i)) {
                val end = text.indexOf("\"\"\"", i + 3).let { if (it < 0) text.length else it + 3 }
                out.append(text, i, end); i = end
            } else if (text[i] == '"' || text[i] == '\'') {
                val quote = text[i]
                out.append(quote); i++
                while (i < text.length && text[i] != quote && text[i] != '\n') {
                    if (text[i] == '\\' && i + 1 < text.length) { out.append(text[i]); i++ }
                    out.append(text[i]); i++
                }
                if (i < text.length && text[i] == quote) { out.append(quote); i++ }
            } else if (text.startsWith("//", i)) {
                while (i < text.length && text[i] != '\n') { out.append(' '); i++ }
            } else if (text.startsWith("/*", i)) {
                val end = text.indexOf("*/", i + 2).let { if (it < 0) text.length else it + 2 }
                while (i < end) { out.append(if (text[i] == '\n') '\n' else ' '); i++ }
            } else {
                out.append(text[i]); i++
            }
        }
        return out.toString()
    }

    private fun findMotion(name: String, text: String): List<String> =
        stripComments(text).lines().flatMapIndexed { index, line ->
            forbidden.flatMap { re -> re.findAll(line).map { "$name:${index + 1}: ${it.value}" }.toList() }
        }

    @Test
    fun mainSourcesContainNoMotionApis() {
        val root = File("src/main").takeIf { it.isDirectory } ?: File("app/src/main")
        val files = root.walkTopDown().filter { it.isFile && (it.extension == "kt" || it.extension == "java") }.toList()
        assertTrue("no source files scanned under ${root.absolutePath}", files.isNotEmpty())
        val hits = files.flatMap { findMotion(it.path, it.readText()) }
        assertTrue("motion APIs found:\n" + hits.joinToString("\n"), hits.isEmpty())
    }

    @Test
    fun detectorReportsEveryForbiddenToken() {
        val samples = listOf(
            "AnimatedVisibility", "AnimatedContent", "Crossfade", "animateFloatAsState",
            "updateTransition", "rememberInfiniteTransition", "animateContentSize",
            "ModalBottomSheet", "AlertDialog", "Dialog(", "imePadding", "WindowInsets.ime",
        )
        samples.forEach { token ->
            val hits = findMotion("Sample.kt", "fun f() {\n    $token\n}")
            assertEquals("expected one hit for $token", 1, hits.size)
            assertTrue(hits.single().startsWith("Sample.kt:2: "))
        }
    }

    @Test
    fun detectorSeesCodeAfterUrlStringOnSameLine() {
        val hits = findMotion("Url.kt", "val u = \"https://x\"; AnimatedVisibility(visible) {}")
        assertEquals(1, hits.size)
        assertTrue(hits.single().endsWith("AnimatedVisibility"))
    }

    @Test
    fun detectorSeesCodeAfterGlobStringOnLaterLine() {
        val text = "val mime = \"image/*\"\nCrossfade(state) {}"
        val hits = findMotion("Glob.kt", text)
        assertEquals(1, hits.size)
        assertTrue(hits.single().startsWith("Glob.kt:2: "))
        assertTrue(hits.single().endsWith("Crossfade"))
    }

    @Test
    fun detectorIgnoresForbiddenNameInLineCommentAfterString() {
        assertTrue(findMotion("C.kt", "val s = \"x\" // Crossfade AlertDialog").isEmpty())
    }

    @Test
    fun detectorHandlesRawStringsAndEscapes() {
        val raw = "val r = \"\"\"a // b /* c\"\"\"; Crossfade(x)"
        assertEquals(1, findMotion("R.kt", raw).size)
        val esc = "val e = \"q\\\"//\"; AlertDialog(x)"
        assertEquals(1, findMotion("E.kt", esc).size)
        val ch = "val c = '\"'; AnimatedContent(x)"
        assertEquals(1, findMotion("Ch.kt", ch).size)
    }

    /**
     * Window-inset padding: only the safe-area helpers in `ui/nomotion/` and the app shell (LauncherNavHost) may pad
     * by insets, so no screen is padded twice.
     */
    private val insetPadding = Regex(
        """\bwindowInsetsPadding\b|\bWindowInsets\.|\bsafeAreaAndImeFinalPadding\b|""" +
            """\b(?:systemBars|statusBars|navigationBars|captionBar|displayCutout|safeDrawing|safeGestures|safeContent|""" +
            """systemGestures|mandatorySystemGestures|waterfall)Padding\b""",
    )

    private fun findInsetPadding(name: String, text: String): List<String> =
        stripComments(text).lines().flatMapIndexed { index, line ->
            insetPadding.findAll(line).map { "$name:${index + 1}: ${it.value}" }.toList()
        }

    @Test
    fun onlyTheSafeAreaHelpersPadByWindowInsets() {
        val root = File("src/main").takeIf { it.isDirectory } ?: File("app/src/main")
        val source = File(root, "java/com/elvisgastelum/einklauncher/ui")
        val helpers = File(source, "nomotion").absoluteFile
        val shell = File(source, "navigation/LauncherNavHost.kt").absoluteFile
        val files = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filterNot { it.absoluteFile.startsWith(helpers) || it.absoluteFile == shell }
            .toList()
        assertTrue("no source files scanned under ${root.absolutePath}", files.isNotEmpty())
        val hits = files.flatMap { findInsetPadding(it.path, it.readText()) }
        assertTrue("window-inset padding outside ui/nomotion and the shell:\n" + hits.joinToString("\n"), hits.isEmpty())
    }

    @Test
    fun insetDetectorReportsEveryPaddingForm() {
        val samples = listOf(
            "Modifier.windowInsetsPadding(x)", "WindowInsets.systemGestures", "Modifier.systemBarsPadding()",
            "Modifier.navigationBarsPadding()", "Modifier.safeDrawingPadding()", "Modifier.safeAreaAndImeFinalPadding()",
        )
        samples.forEach { token ->
            assertEquals("expected one hit for $token", 1, findInsetPadding("Sample.kt", "val m = $token").size)
        }
        assertTrue(findInsetPadding("Clean.kt", "// windowInsetsPadding\nval m = Modifier.imeFinalAndNavigationBarsPadding()").isEmpty())
    }

    @Test
    fun detectorIgnoresCleanCodeCommentsAndFinalInsetApi() {
        val clean = """
            // AlertDialog is not used here
            /* Crossfade
               imePadding */
            val ok = WindowInsets.imeAnimationTarget
        """.trimIndent()
        assertTrue(findMotion("Clean.kt", clean).isEmpty())
    }
}
