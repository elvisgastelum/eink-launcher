package com.elvisgastelum.einklauncher.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import kotlin.math.roundToInt

/**
 * Counts the rows of a field's underline in this node: the consecutive rows, from the last one upwards, whose pixel at
 * the right edge differs from [background]. A field's text never reaches its right edge, so only the line is drawn
 * there. Call it on a node that wraps the field: the text field's own node covers only its text box, not the line.
 */
internal fun SemanticsNodeInteraction.underlineRows(background: Color): Int {
    val pixels = captureToImage().toPixelMap()
    val x = pixels.width - 1
    var rows = 0
    for (y in pixels.height - 1 downTo 0) {
        if (pixels[x, y] == background) break
        rows++
    }
    return rows
}

/** Counts every row of this node whose pixel at the right edge differs from [background], wherever it is. */
internal fun SemanticsNodeInteraction.inkRows(background: Color): Int {
    val pixels = captureToImage().toPixelMap()
    val x = pixels.width - 1
    return (0 until pixels.height).count { y -> pixels[x, y] != background }
}

/**
 * Counts the rows of the underline right below this field, for screens that do not wrap the field in a node of their
 * own: the consecutive rows of [root]'s image, from the field's bottom edge downwards, whose pixel at the field's right
 * edge differs from [background].
 */
internal fun SemanticsNodeInteraction.underlineRowsBelow(root: SemanticsNodeInteraction, background: Color): Int {
    val bounds = fetchSemanticsNode().boundsInRoot
    val pixels = root.captureToImage().toPixelMap()
    val x = bounds.right.roundToInt() - 1
    var y = bounds.bottom.roundToInt()
    var rows = 0
    while (y < pixels.height && pixels[x, y] != background) {
        rows++
        y++
    }
    return rows
}
