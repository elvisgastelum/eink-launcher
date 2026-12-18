package com.elvisgastelum.einklauncher.ui.settings.about

import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import com.elvisgastelum.einklauncher.R
import com.elvisgastelum.einklauncher.domain.paging.Paging
import com.elvisgastelum.einklauncher.ui.paging.PagedScreen
import com.elvisgastelum.einklauncher.ui.paging.pagedText
import com.elvisgastelum.einklauncher.ui.settings.SettingsHeader
import com.elvisgastelum.einklauncher.ui.settings.SettingsTopBar
import com.elvisgastelum.einklauncher.ui.settings.actions.PickerRow
import com.elvisgastelum.einklauncher.ui.settings.actions.pickerRowHeightPx
import com.elvisgastelum.einklauncher.ui.settings.settingsHeaderHeightPx
import com.elvisgastelum.einklauncher.ui.settings.settingsPages
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** Test tag of the About & licences root. */
const val ABOUT_SCREEN_TAG = "about_screen"

/** Test tag of the paged list area of the About main view. */
internal const val ABOUT_LIST_AREA_TAG = "about_list_area"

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
    "The launcher keeps your settings, favorites, hidden apps, custom app names, footer note and tasks on this " +
        "phone only. It never connects to the internet, and it has no analytics or crash reporting.\n\n" +
        "LAN sharing serves your storage to computers on the same Wi-Fi only while sharing is on, behind a " +
        "PIN that changes every time. Nothing listens on the network until you tap Start sharing, and sharing " +
        "never uses mobile data. It keeps running when the phone locks or you leave its screen, with a " +
        "notification that never shows the PIN. It stops when you tap Stop sharing, after 30 minutes with no " +
        "computer connected, or when the phone loses Wi-Fi. While " +
        "sharing, the phone also answers for its name, such as e-ink.local, on that Wi-Fi. The connection is " +
        "not encrypted (plain HTTP), so share only on a Wi-Fi you trust.\n\n" +
        "With the PIN, a computer can browse, download, upload, create folders, rename, move and delete files " +
        "anywhere in the phone's shared storage, see how many tasks are open and due today and how many habits " +
        "are left today, read, add, change and delete the tasks of Simple list, Shopping, Checklist, To-do and " +
        "Development projects, read, add, change and delete the epics of Development projects and see their " +
        "stats, and see each habit's days and tick or " +
        "untick its past days, and nothing else. " +
        "Android's internet permission is there only " +
        "so the phone can accept these connections.\n\n" +
        "LAN sharing needs All files access, which is off until you turn it on in Android's settings. The " +
        "launcher reads your files only to serve them while sharing.\n\n" +
        "When you open LAN sharing, the launcher may ask for location access with Android's own dialog. It is used " +
        "only to show the Wi-Fi network's name on that screen, because Android gives the name only to apps with " +
        "precise location access, and only while location is on. The launcher reads no location, and never stores " +
        "or sends the name. Android may still list the launcher among apps that used location, because it " +
        "counts giving out the name as a location access. If you refuse, the screen shows \"Connected\" and " +
        "sharing works the same.\n\n" +
        "On Android 17 and later, Start sharing also asks for Android's Nearby devices permission, so computers on " +
        "your Wi-Fi can reach the phone. It is used only while sharing. If you refuse, sharing does not start.\n\n" +
        "Notification access is optional and off until you turn it on. It is used only to know which apps " +
        "have notifications and how many. The launcher never reads a notification's title, text or contents, " +
        "and keeps the count only in memory. Nothing it reads leaves the phone."

internal val PRIVACY = Licence("Privacy", "Privacy", "privacy", PRIVACY_TEXT)

internal val LICENCES = listOf(
    Licence("E-Ink Launcher \u00B7 Apache-2.0", "Apache-2.0 licence", "Apache-2.0.txt"),
    Licence("Inter \u00B7 OFL", "Inter font licence", "inter-OFL.txt"),
    Licence("Public Sans \u00B7 OFL", "Public Sans font licence", "public-sans-OFL.txt"),
    Licence("Atkinson Hyperlegible \u00B7 OFL", "Atkinson Hyperlegible font licence", "atkinson-hyperlegible-OFL.txt"),
)

/** The About rows in order: Privacy first, then the licences. */
private val ABOUT_ENTRIES = listOf(PRIVACY) + LICENCES

/**
 * About (screens 16 and 17): a top bar "About" with Back, the "E-Ink Launcher · Version x" line, the
 * privacy line (no internet access, LAN sharing on Wi-Fi only until it stops, no analytics), then the
 * sections Read (Privacy) and Licences (the bundled texts
 * read from assets/licenses). Opens from the settings screen; [onBack] returns to it. Opening Privacy or a
 * licence shows its text paged by measured lines under a top bar with the document title and Back; Back
 * (system or on screen) goes text -> about -> settings.
 * Both views page by swipe up/down and the page dots of [PagedScreen]; the list is paged by measured row
 * heights, a section header always with its first row. Text only, no scrolling and no animations.
 */
@Composable
fun AboutScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var openLicence by rememberSaveable { mutableStateOf<String?>(null) }
    var licencePage by rememberSaveable { mutableIntStateOf(0) }
    var listPage by rememberSaveable { mutableIntStateOf(0) }
    // Measured inside the page content, which lays out the rows and the text, and reported up for the dots. The
    // text keeps the same width whatever the count: it always ends where the dots' strip begins.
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

/** A section header with the rows under it; the header always travels on the page of its first row. */
private data class AboutUnit(val header: String?, val entry: Licence)

@Composable
private fun AboutMain(
    page: Int,
    onPageCount: (Int) -> Unit,
    onBack: () -> Unit,
    onOpen: (Licence) -> Unit,
) {
    val context = LocalContext.current
    val version = remember { appVersion(context) }
    var area by remember { mutableStateOf(IntSize.Zero) }
    val measurer = rememberTextMeasurer()
    val typography = EInkTheme.typography
    val colors = EInkTheme.colors

    // Read: Privacy; Licences: the licence rows. A header is paged together with its first row.
    val units = remember {
        ABOUT_ENTRIES.mapIndexed { index, entry ->
            AboutUnit(
                header = when (index) {
                    0 -> "Read"
                    1 -> "Licences"
                    else -> null
                },
                entry = entry,
            )
        }
    }
    val heights = units.map { unit ->
        val row = pickerRowHeightPx(measurer, unit.entry.label, null, area.width)
        row + (unit.header?.let { settingsHeaderHeightPx(measurer, it, area.width) } ?: 0)
    }
    val fitsRow = area.width > 0 && area.height >= (heights.minOrNull() ?: 0)
    val pages = settingsPages(heights, area.height)
    val pageCount = if (fitsRow) maxOf(1, pages.size) else 1
    val current = Paging.clampPage(page, pageCount)
    val visible = if (fitsRow) pages.getOrElse(current) { emptyList() } else emptyList()
    // A header and its row taller than the whole area (a long licence name at text size XL on a short screen) have a
    // page of their own; there the header drops the gap above it, which the note's gap already gives, so the row fits.
    val alone = visible.size == 1 && heights[visible.first()] > area.height
    SideEffect { onPageCount(pageCount) }

    Column(Modifier.fillMaxSize().padding(EInkTheme.sizes.Margin)) {
        SettingsTopBar("About", "Back", onBack)
        Text(
            text = "${stringResource(R.string.app_name)} \u00B7 Version $version",
            style = typography.value,
            color = colors.content,
            modifier = Modifier.padding(top = EInkTheme.spacing.S),
        )
        Text(
            text = "No internet access. LAN sharing uses your Wi-Fi only until you stop it or 30 minutes pass " +
                "with no computer connected. No analytics or crash reporting.",
            style = typography.body,
            color = colors.divider,
            modifier = Modifier.padding(vertical = EInkTheme.spacing.S),
        )

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .pagedText()
                .testTag(ABOUT_LIST_AREA_TAG)
                .onSizeChanged { area = it },
        ) {
            Column {
                visible.forEach { index ->
                    val unit = units[index]
                    unit.header?.let { SettingsHeader(it, gapAbove = !alone) }
                    PickerRow(label = unit.entry.label, onClick = { onOpen(unit.entry) })
                }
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
    // A page is drawn on its own, so its first and last lines get the edge spacing (font padding and line-height
    // trim) that the same lines have only at the very start and end of the full text. Page to the area minus that
    // spacing, or a full page would come out a few pixels taller than the area and lose its last line.
    val edgePx = remember(style, density) {
        val one = measurer.measure("A", style).size.height
        val three = measurer.measure("A\nA\nA", style).size.height
        ((3 * one - three) / 2).coerceAtLeast(0)
    }
    val ranges = remember(layout, area.height, edgePx) {
        layout?.let {
            pageLineRanges(it.lineCount, it::getLineTop, it::getLineBottom, (area.height - edgePx).toFloat())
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

    Column(Modifier.fillMaxSize().padding(EInkTheme.sizes.Margin)) {
        SettingsTopBar(licence.title, "Back", onBack)
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .pagedText()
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
