package com.elvisgastelum.einklauncher.ui.permissions

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import com.elvisgastelum.einklauncher.R
import com.elvisgastelum.einklauncher.domain.paging.Paging
import com.elvisgastelum.einklauncher.ui.components.AppRow
import com.elvisgastelum.einklauncher.ui.gestures.launcherGestures
import com.elvisgastelum.einklauncher.ui.nomotion.systemBarsAndImeFinalPadding
import com.elvisgastelum.einklauncher.ui.settings.SettingsDisabledRow
import com.elvisgastelum.einklauncher.ui.settings.SettingsStatus
import com.elvisgastelum.einklauncher.ui.settings.SettingsTitle
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** Test tag of the permission explanation root. */
const val PERMISSION_EXPLANATION_TAG = "permission_explanation"

/** Test tag of the box holding the current section's heading and body. */
const val PERMISSION_SECTION_TAG = "permission_section"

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
 * restricted settings for a sideloaded app. One section per page (Previous / Next), with Back and the
 * button that opens the matching Android settings screen always visible. If [openSettings] returns false
 * (no settings activity on the device) a hint is shown instead of crashing. Text only, no scrolling.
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
    var page by rememberSaveable(service) { mutableIntStateOf(0) }
    var unavailable by rememberSaveable(service) { mutableStateOf(false) }

    val sections = sections(service)
    val pageCount = sections.size
    val current = Paging.clampPage(page, pageCount)
    val section = sections[current]

    Column(
        modifier
            .fillMaxSize()
            .testTag(PERMISSION_EXPLANATION_TAG)
            .launcherGestures()
            .systemBarsAndImeFinalPadding()
            .padding(EInkTheme.spacing.M),
    ) {
        SettingsTitle(
            stringResource(
                when (service) {
                    OptInService.NOTIFICATION_LISTENER -> R.string.permission_title_notification
                    OptInService.ACCESSIBILITY -> R.string.permission_title_accessibility
                },
            ),
        )
        PagingControls(current, pageCount, { page = it }, onBack)
        SettingsStatus(Paging.indicatorText(current, pageCount))
        AppRow(
            label = stringResource(
                when (service) {
                    OptInService.NOTIFICATION_LISTENER -> R.string.permission_open_notification
                    OptInService.ACCESSIBILITY -> R.string.permission_open_accessibility
                },
            ),
            onClick = { unavailable = !openSettings(service) },
        )
        if (unavailable) SettingsStatus(stringResource(R.string.permission_settings_unavailable))
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag(PERMISSION_SECTION_TAG)
                .clipToBounds(),
        ) {
            Column {
                SettingsTitle(stringResource(section.heading))
                SettingsStatus(stringResource(section.body))
            }
        }
    }
}

/** Previous / Next and the Back row, laid out like the About screen controls. */
@Composable
private fun PagingControls(current: Int, pageCount: Int, onPageChange: (Int) -> Unit, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (pageCount > 1) {
            if (current > 0) {
                AppRow(
                    label = stringResource(R.string.permission_previous),
                    onClick = { onPageChange(current - 1) },
                    modifier = Modifier.weight(1f),
                )
            } else {
                SettingsDisabledRow(stringResource(R.string.permission_previous), Modifier.weight(1f))
            }
            if (current < pageCount - 1) {
                AppRow(
                    label = stringResource(R.string.permission_next),
                    onClick = { onPageChange(current + 1) },
                    modifier = Modifier.weight(1f),
                )
            } else {
                SettingsDisabledRow(stringResource(R.string.permission_next), Modifier.weight(1f))
            }
        }
        AppRow(label = stringResource(R.string.permission_back), onClick = onBack, modifier = Modifier.weight(1f))
    }
}
