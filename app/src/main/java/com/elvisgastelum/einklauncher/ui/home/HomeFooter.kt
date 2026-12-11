package com.elvisgastelum.einklauncher.ui.home

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

const val HOME_FOOTER_TAG = "home_footer"

/**
 * The one-line footer note pinned to the bottom of home. A blank note renders nothing and takes no space;
 * a long one is cut with an ellipsis rather than wrapped. Its top padding lives inside itself.
 */
@Composable
fun HomeFooter(settings: LauncherSettings, modifier: Modifier = Modifier) {
    if (settings.footerNote.isBlank()) return
    Text(
        settings.footerNote,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        softWrap = false,
        style = EInkTheme.typography.body,
        color = EInkTheme.colors.content,
        modifier = modifier.padding(top = EInkTheme.spacing.S).testTag(HOME_FOOTER_TAG),
    )
}
