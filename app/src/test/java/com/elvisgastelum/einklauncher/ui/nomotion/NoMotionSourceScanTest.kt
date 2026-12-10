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

    /** Replaces comments with spaces (keeping newlines) so line numbers stay accurate. */
    private fun stripComments(text: String): String {
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            if (text.startsWith("//", i)) {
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
