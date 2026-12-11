package com.elvisgastelum.einklauncher.ui.settings.about

import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.isSpecified
import com.elvisgastelum.einklauncher.domain.paging.Paging
import com.elvisgastelum.einklauncher.ui.components.AppRow
import com.elvisgastelum.einklauncher.ui.components.TextAction
import com.elvisgastelum.einklauncher.ui.nomotion.systemBarsAndImeFinalPadding
import com.elvisgastelum.einklauncher.ui.paging.PagedScreen
import com.elvisgastelum.einklauncher.ui.settings.SettingsStatus
import com.elvisgastelum.einklauncher.ui.settings.SettingsTitle
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import kotlin.math.ceil

/** Test tag of the About & licences root. */
const val ABOUT_SCREEN_TAG = "about_screen"

/** Test tag of the licence text area. */
const val LICENCE_TEXT_AREA_TAG = "licence_text_area"

/** Test tag of the licence page text. */
const val LICENCE_PAGE_TEXT_TAG = "licence_page_text"

/** Test-only semantics: whether the rendered page text overflowed its height (a clipped line). */
internal val LicencePageOverflow = SemanticsPropertyKey<Boolean>("LicencePageOverflow")
private var SemanticsPropertyReceiver.licencePageOverflow by LicencePageOverflow

/** Test-only semantics: the raw page slice of the licence text, trailing newline included. */
internal val LicencePageSlice = SemanticsPropertyKey<String>("LicencePageSlice")
private var SemanticsPropertyReceiver.licencePageSlice by LicencePageSlice

/**
 * An About document: the row [label], the view [title] and the [file] under assets/licenses (also the
 * unique saveable key). When [text] is set it is shown instead of reading the asset.
 */
internal data class Licence(val label: String, val title: String, val file: String, val text: String? = null)

/** The privacy statement shown by the Privacy row, paged like a licence. */
internal const val PRIVACY_TEXT =
    "No network access: the app has no internet permission and sends nothing anywhere. " +
        "No analytics or crash reporting.\n\n" +
        "Notification access is optional and off until you turn it on. It is used only to know which apps " +
        "have notifications and how many. The app never reads a notification's title, text or contents, " +
        "and keeps the count only in memory.\n\n" +
        "The accessibility service is optional and off until you turn it on. It is used only for Recent " +
        "apps, Lock screen and the notifications panel, when you ask for them. It reads no screen content " +
        "and receives no accessibility events.\n\n" +
        "Settings, favorites, hidden apps, renamed apps and the footer note are stored only on this phone."

internal val PRIVACY = Licence("Privacy", "Privacy", "privacy", PRIVACY_TEXT)

internal val LICENCES = listOf(
    Licence("Apache-2.0 (this app)", "Apache-2.0 licence", "Apache-2.0.txt"),
    Licence("Inter font (OFL)", "Inter font licence", "inter-OFL.txt"),
    Licence("Public Sans font (OFL)", "Public Sans font licence", "public-sans-OFL.txt"),
    Licence("Atkinson Hyperlegible font (OFL)", "Atkinson Hyperlegible font licence", "atkinson-hyperlegible-OFL.txt"),
)

/** The About rows in order: Privacy first, then the licences. */
private val ABOUT_ENTRIES = listOf(PRIVACY) + LICENCES

/**
 * About & licences: app version, the no-network and no-analytics statements, the Privacy text and the
 * bundled licence texts read from assets/licenses. Opens from the settings screen; [onBack] returns to
 * it. Opening Privacy or a licence shows its text paged by measured lines; Back (system or row) goes
 * text -> about -> settings.
 * Both views page by swipe up/down and the page dots of [PagedScreen]. Text only, no scrolling and no
 * animations.
 */
@Composable
fun AboutScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var openLicence by rememberSaveable { mutableStateOf<String?>(null) }
    var licencePage by rememberSaveable { mutableIntStateOf(0) }
    var listPage by rememberSaveable { mutableIntStateOf(0) }
    // Measured inside the page content (the area depends on the dots column), reported up for the dots.
    var listPageCount by remember { mutableIntStateOf(1) }
    var licencePageCount by remember { mutableIntStateOf(1) }
    // Composed after SettingsNavigation's handler, so it wins while a licence is open.
    BackHandler(enabled = openLicence != null) { openLicence = null }

    val licence = ABOUT_ENTRIES.firstOrNull { it.file == openLicence }
    // The root keeps the About tag; PagedScreen keeps its own `pagedScreen` tag one level down.
    Box(modifier.fillMaxSize().testTag(ABOUT_SCREEN_TAG)) {
        PagedScreen(
            pageCount = if (licence == null) listPageCount else licencePageCount,
            currentPage = if (licence == null) listPage else licencePage,
            onPageChange = { if (licence == null) listPage = it else licencePage = it },
            modifier = Modifier.systemBarsAndImeFinalPadding(),
        ) { page ->
            if (licence == null) {
                AboutMain(
                    page = page,
                    onPageCount = { listPageCount = it },
                    onBack = onBack,
                    onOpen = {
                        licencePage = 0
                        licencePageCount = 1
                        openLicence = it.file
                    },
                )
            } else {
                LicenceTextView(
                    licence = licence,
                    page = page,
                    onPageCount = { licencePageCount = it },
                    onBack = { openLicence = null },
                )
            }
        }
    }
}

/** The Back action at the start of a page. */
@Composable
private fun BackHeader(onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TextAction("Back", onClick = onBack)
    }
}

@Composable
private fun AboutMain(
    page: Int,
    onPageCount: (Int) -> Unit,
    onBack: () -> Unit,
    onOpen: (Licence) -> Unit,
) {
    val context = LocalContext.current
    val version = remember { appVersion(context) }
    var areaHeightPx by remember { mutableIntStateOf(0) }

    val titleStyle = EInkTheme.typography.title
    val density = LocalDensity.current
    val lineHeightPx = with(density) {
        if (titleStyle.lineHeight.isSpecified) titleStyle.lineHeight.toPx() else titleStyle.fontSize.toPx() * 1.25f
    }
    // Same height AppRow lays out: at least the touch target, else one text line plus vertical padding.
    val rowHeightPx = with(density) {
        maxOf(
            EInkTheme.sizes.MinTouchTarget.roundToPx(),
            ceil(lineHeightPx).toInt() + 2 * EInkTheme.spacing.S.roundToPx(),
        )
    }

    val rows = Paging.rowsPerPage(areaHeightPx, rowHeightPx)
    val pages = ABOUT_ENTRIES.chunked(rows)
    val fitsRow = areaHeightPx >= rowHeightPx
    val pageCount = if (fitsRow) maxOf(1, pages.size) else 1
    val current = Paging.clampPage(page, pageCount)
    val visible = if (fitsRow) pages.getOrElse(current) { emptyList() } else emptyList()
    SideEffect { onPageCount(pageCount) }

    Column(Modifier.fillMaxSize().padding(EInkTheme.spacing.M)) {
        BackHeader(onBack)
        SettingsTitle("About & licences")
        SettingsStatus("Version $version")
        SettingsStatus("No network access. No analytics or crash reporting.")

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .onSizeChanged { areaHeightPx = it.height },
        ) {
            Column {
                visible.forEach { AppRow(label = it.label, onClick = { onOpen(it) }) }
            }
        }
    }
}

@Composable
private fun LicenceTextView(
    licence: Licence,
    page: Int,
    onPageCount: (Int) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val text = remember(licence.file) {
        licence.text ?: runCatching { context.assets.open("licenses/${licence.file}").bufferedReader().use { it.readText() } }
            .getOrDefault("Licence text unavailable.")
    }
    var area by remember { mutableStateOf(IntSize.Zero) }
    val measurer = rememberTextMeasurer()
    // Simple breaking and no hyphenation: greedy wrapping, so a page starting at a line start wraps identically.
    // One style object for measuring and rendering, so both wrap identically.
    val style = LocalTextStyle.current.merge(
        EInkTheme.typography.body.copy(
            color = EInkTheme.colors.content,
            lineBreak = LineBreak.Simple,
            hyphens = Hyphens.None,
        ),
    )
    val density = LocalDensity.current
    val measured = area.width > 0 && area.height > 0
    val layout = remember(text, style, area.width, density) {
        if (area.width > 0) measurer.measure(text, style, constraints = Constraints(maxWidth = area.width)) else null
    }
    val ranges = remember(layout, area.height) {
        layout?.let {
            pageLineRanges(it.lineCount, it::getLineTop, it::getLineBottom, area.height.toFloat())
        }.orEmpty()
    }
    val pageCount = maxOf(1, ranges.size)
    val current = Paging.clampPage(page, pageCount)
    SideEffect { onPageCount(pageCount) }
    // The raw slice ends with the line's '\n'; render without it so no blank line is added.
    val pageSlice = if (measured && layout != null && ranges.isNotEmpty()) {
        val range = ranges[current]
        text.substring(layout.getLineStart(range.first), layout.getLineEnd(range.last))
    } else {
        ""
    }
    val pageText = pageSlice.removeSuffix("\n")
    // Null until this page's text has laid out, so a test never reads a stale or missing result.
    var overflowed by remember(pageText, style, area) { mutableStateOf<Boolean?>(null) }

    Column(Modifier.fillMaxSize().padding(EInkTheme.spacing.M)) {
        BackHeader(onBack)
        SettingsTitle(licence.title)
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .testTag(LICENCE_TEXT_AREA_TAG)
                .onSizeChanged { area = it },
        ) {
            if (pageText.isNotEmpty()) {
                Text(
                    text = pageText,
                    style = style,
                    onTextLayout = { overflowed = it.didOverflowHeight },
                    modifier = Modifier
                        .testTag(LICENCE_PAGE_TEXT_TAG)
                        .semantics {
                            overflowed?.let { licencePageOverflow = it }
                            licencePageSlice = pageSlice
                        },
                )
            }
        }
    }
}

private fun appVersion(context: android.content.Context): String = runCatching {
    val pm = context.packageManager
    val info = if (Build.VERSION.SDK_INT >= 33) {
        pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
    } else {
        @Suppress("DEPRECATION")
        pm.getPackageInfo(context.packageName, 0)
    }
    info.versionName
}.getOrNull() ?: "unknown"
