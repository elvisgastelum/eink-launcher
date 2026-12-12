package com.elvisgastelum.einklauncher.ui.tasks.checklist

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.ui.tasks.ProjectPage
import com.elvisgastelum.einklauncher.ui.tasks.TaskDatePage
import java.time.LocalDate
import java.util.Locale

/** The full-screen pages a Checklist opens from its ⋯ menu. */
internal enum class ChecklistPage {
    /** A name field and Create, as the Rename page. */
    NEW_GROUP,

    /** The month page (screen C3) for the checklist's one date. */
    DATE,
}

/**
 * [page] of the Checklist [project]: the New group page ([groupName] typed so far, owned by the caller so it outlives
 * the page; Create calls [onCreateGroup] with it and is greyed while it is blank), or the month page for the
 * checklist's date (it opens on the date, else [today]; Set calls [onDate] with the chosen day and Clear with null).
 * Back calls [onBack] and changes nothing.
 */
@Composable
internal fun ChecklistPageScreen(
    page: ChecklistPage,
    project: Project,
    groupName: String,
    onGroupNameChange: (String) -> Unit,
    today: LocalDate,
    locale: Locale,
    onCreateGroup: (String) -> Unit,
    onDate: (LocalDate?) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (page) {
        ChecklistPage.NEW_GROUP -> ProjectPage(
            title = "New group",
            name = groupName,
            onNameChange = onGroupNameChange,
            type = null,
            onTypeChange = {},
            actionLabel = "Create",
            onSubmit = { if (groupName.isNotBlank()) onCreateGroup(groupName) },
            onBack = onBack,
            modifier = modifier,
        )
        ChecklistPage.DATE -> TaskDatePage(
            initial = project.date ?: today,
            today = today,
            locale = locale,
            onSet = { onDate(it) },
            onClear = { onDate(null) },
            onBack = onBack,
            modifier = modifier,
        )
    }
}
