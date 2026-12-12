package com.elvisgastelum.einklauncher.ui.permissions

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.remember
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import com.elvisgastelum.einklauncher.domain.paging.Paging
import com.elvisgastelum.einklauncher.ui.paging.pagedText
import com.elvisgastelum.einklauncher.ui.settings.about.pageLineRanges
import com.elvisgastelum.einklauncher.R
import com.elvisgastelum.einklauncher.ui.components.TextAction
import com.elvisgastelum.einklauncher.ui.components.TextActionStyle
import com.elvisgastelum.einklauncher.ui.paging.PagedScreen
import com.elvisgastelum.einklauncher.ui.settings.SettingsStatus
import com.elvisgastelum.einklauncher.ui.settings.SettingsTopBar
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** Test tag of the permission explanation root. */
const val PERMISSION_EXPLANATION_TAG = "permission_explanation"

/** Test tag of the box holding the current section's heading and body. */
const val PERMISSION_SECTION_TAG = "permission_section"

/** One page: [section] index, [start] offset of [body] inside the section's full body, and its heading in both cases. */
private class SectionPage(
    val section: Int,
    val start: Int,
    val heading: String,
    val spoken: String,
    val body: String,
)

private class Section(@StringRes val heading: Int, @StringRes val body: Int)

private fun sections(service: OptInService): List<Section> = when (service) {
    OptInService.NOTIFICATION_LISTENER -> listOf(
        Section(R.string.permission_section_why, R.string.permission_notification_why),
        Section(R.string.permission_section_reads, R.string.permission_notification_reads),
        Section(R.string.permission_section_never, R.string.permission_notification_never),
        Section(R.string.permission_section_restricted, R.string.permission_restricted_steps),
        Section(R.string.permission_section_service_on, R.string.permission_service_on_steps),
    )
    OptInService.ACCESSIBILITY -> listOf(
        Section(R.string.permission_section_why, R.string.permission_accessibility_why),
        Section(R.string.permission_section_reads, R.string.permission_accessibility_reads),
        Section(R.string.permission_section_never, R.string.permission_accessibility_never),
        Section(R.string.permission_section_restricted, R.string.permission_restricted_steps),
        Section(R.string.permission_section_service_on, R.string.permission_service_on_steps),
    )
}

/**
 * Explains one opt-in [service]: why it is needed, what it reads and never reads, and how to allow
 * restricted settings for a sideloaded app. One section per page, paged by swipe up/down and the page
 * dots of [PagedScreen]; a body too long for one page continues on the next page under the same heading
 * (split by measured lines, so nothing is cut off at any text size). The title and Back sit on every page,
 * with an uppercase section header and the body below; the main "Open settings" button sits at the
 * bottom centre, outside the paged area, and
 * opens the matching Android settings screen. If [openSettings] returns false (no settings activity on
 * the device) a hint is shown above the button instead of crashing. Text only, no scrolling.
 */
@Composable
fun PermissionExplanationScreen(
    service: OptInService,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    openSettings: (OptInService) -> Boolean = run {
        val context = LocalContext.current
        { openServiceSettings(context, it) }
    },
) {
    BackHandler(onBack = onBack)
    // The shown page is anchored by section and body offset, so a re-split never moves the user to another section.
    var anchorSection by rememberSaveable(service) { mutableIntStateOf(0) }
    var anchorStart by rememberSaveable(service) { mutableIntStateOf(0) }
    var unavailable by rememberSaveable(service) { mutableStateOf(false) }

    val sections = sections(service)
    val title = stringResource(
        when (service) {
            OptInService.NOTIFICATION_LISTENER -> R.string.permission_title_notification
            OptInService.ACCESSIBILITY -> R.string.permission_title_accessibility
        },
    )
    val spacing = EInkTheme.spacing
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    // One style object per role for measuring and rendering, so both wrap identically; simple breaking and
    // no hyphenation make wrapping greedy, so a slice starting at a line start wraps the same on its page.
    val headingStyle = LocalTextStyle.current.merge(
        EInkTheme.typography.sectionHeader.copy(
            color = EInkTheme.colors.content,
            lineBreak = LineBreak.Simple,
            hyphens = Hyphens.None,
        ),
    )
    val bodyStyle = LocalTextStyle.current.merge(
        EInkTheme.typography.body.copy(
            color = EInkTheme.colors.content,
            lineBreak = LineBreak.Simple,
            hyphens = Hyphens.None,
        ),
    )
    val spokenHeadings = sections.map { stringResource(it.heading) }
    val texts = sections.indices.map { spokenHeadings[it].uppercase() to stringResource(sections[it].body) }
    var area by remember { mutableStateOf(IntSize.Zero) }
    val pages = remember(texts, spokenHeadings, area, headingStyle, bodyStyle, density) {
        if (area.width <= 0 || area.height <= 0) {
            // Not measured yet: the heading only, so no whole body is drawn clipped before the split.
            sections.indices.map { index -> SectionPage(index, 0, texts[index].first, spokenHeadings[index], "") }
        } else {
            val paddings = with(density) { (spacing.L + spacing.S).toPx() }
            sections.indices.flatMap { index ->
                val (heading, body) = texts[index]
                val constraints = Constraints(maxWidth = area.width)
                val headerBlock = measurer.measure(heading, headingStyle, constraints = constraints).size.height + paddings
                val layout = measurer.measure(body, bodyStyle, constraints = constraints)
                pageLineRanges(
                    layout.lineCount,
                    layout::getLineTop,
                    layout::getLineBottom,
                    area.height - headerBlock,
                ).map { range ->
                    val slice = body.substring(layout.getLineStart(range.first), layout.getLineEnd(range.last)).trimEnd()
                    SectionPage(index, layout.getLineStart(range.first), heading, spokenHeadings[index], slice)
                }
            }
        }
    }
    val current = pages.indexOfLast { it.section == anchorSection && it.start <= anchorStart }.coerceAtLeast(0)
    // The root keeps the explanation tag; PagedScreen keeps its own `pagedScreen` tag one level down.
    Column(modifier.fillMaxSize().testTag(PERMISSION_EXPLANATION_TAG)) {
        PagedScreen(
            pageCount = pages.size,
            currentPage = current,
            onPageChange = { i ->
                pages[Paging.clampPage(i, pages.size)].let {
                    anchorSection = it.section
                    anchorStart = it.start
                }
            },
            modifier = Modifier.weight(1f),
        ) { index ->
            val shown = pages[Paging.clampPage(index, pages.size)]
            Column(Modifier.fillMaxSize().padding(start = spacing.M, top = spacing.M, end = spacing.M)) {
                SettingsTopBar(title, stringResource(R.string.permission_back), onBack)
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .pagedText()
                        .testTag(PERMISSION_SECTION_TAG)
                        .clipToBounds()
                        .onSizeChanged { area = it },
                ) {
                    Column {
                        Text(
                            text = shown.heading,
                            style = headingStyle,
                            modifier = Modifier.padding(top = spacing.L).semantics {
                                heading()
                                // Spoken in sentence case: all caps would be read as an initialism.
                                contentDescription = shown.spoken
                            },
                        )
                        if (shown.body.isNotEmpty()) Text(
                            text = shown.body,
                            style = bodyStyle,
                            modifier = Modifier.padding(top = spacing.S),
                        )
                    }
                }
            }
        }
        if (unavailable) {
            Box(Modifier.padding(horizontal = EInkTheme.spacing.M)) {
                SettingsStatus(stringResource(R.string.permission_settings_unavailable))
            }
        }
        Box(Modifier.fillMaxWidth().padding(EInkTheme.spacing.M), contentAlignment = Alignment.Center) {
            TextAction(
                text = stringResource(R.string.permission_open_settings),
                onClick = { unavailable = !openSettings(service) },
                style = TextActionStyle.Main,
            )
        }
    }
}
