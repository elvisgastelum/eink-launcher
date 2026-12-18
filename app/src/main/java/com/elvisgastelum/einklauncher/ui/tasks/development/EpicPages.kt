package com.elvisgastelum.einklauncher.ui.tasks.development

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import com.elvisgastelum.einklauncher.domain.tasks.Epic
import com.elvisgastelum.einklauncher.ui.components.NoMotionTextField
import com.elvisgastelum.einklauncher.ui.tasks.LabelTabs
import com.elvisgastelum.einklauncher.ui.tasks.ProjectPage
import com.elvisgastelum.einklauncher.ui.tasks.SectionLabel
import com.elvisgastelum.einklauncher.ui.tasks.TasksTitleRow
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** The epic editor: closed, or the New epic or Edit epic page. */
internal enum class EpicEditor { NONE, NEW, EDIT }

/**
 * Where a Development project's epics stand (MVP-131), kept by the route so it survives a rotation and the pages that
 * replace the project's screen: the [tab], the open epic's page, and the editor with what is typed in it.
 */
@Stable
internal class EpicPagesState(
    private val tabState: MutableIntState,
    private val openState: MutableState<Long?>,
    private val shownState: MutableState<Long?>,
    private val editorState: MutableIntState,
    private val nameState: MutableState<String>,
    private val goalState: MutableState<String>,
    private val editorForState: MutableState<Long?>,
) {
    val tab: DevelopmentTab get() = DevelopmentTab.entries[tabState.intValue]

    /** The epic whose page (or Backlog page) is open; null on the tabs. */
    val openId: Long? get() = openState.value

    /** The epic the Epics tab keeps in view: the one just made, or whose page just closed. */
    val shownId: Long? get() = shownState.value

    val editor: EpicEditor get() = EpicEditor.entries[editorState.intValue]

    /** The epic Edit epic edits; null while it is not open. */
    val editedEpicId: Long? get() = editorForState.value.takeIf { editor == EpicEditor.EDIT }

    /** The task that joins the epic New epic makes; null for none, and while it is not open. */
    val joiningTaskId: Long? get() = editorForState.value.takeIf { editor == EpicEditor.NEW }

    var name: String
        get() = nameState.value
        set(value) { nameState.value = value }

    var goal: String
        get() = goalState.value
        set(value) { goalState.value = value }

    val isOpen: Boolean get() = tab != DevelopmentTab.ALL || openId != null || editor != EpicEditor.NONE

    /** Shows the tab [next], leaving the open epic's page. */
    fun showTab(next: DevelopmentTab) {
        openState.value = null
        shownState.value = null
        tabState.intValue = next.ordinal
    }

    fun openEpic(id: Long) {
        openState.value = id
    }

    /** Leaves the epic's page for the Epics tab, on the page that lists the epic. */
    fun closeEpic() {
        shownState.value = openId
        openState.value = null
    }

    /** Keeps the epic [id], just made, in view on the Epics tab. */
    fun showCreated(id: Long) {
        shownState.value = id
    }

    /** Opens the New epic page; [taskId] is the task that joins the epic it makes. */
    fun openNew(taskId: Long? = null) {
        name = ""
        goal = ""
        editorForState.value = taskId
        editorState.intValue = EpicEditor.NEW.ordinal
    }

    fun openEdit(epic: Epic) {
        name = epic.name
        goal = epic.goal.orEmpty()
        editorForState.value = epic.id
        editorState.intValue = EpicEditor.EDIT.ordinal
    }

    fun closeEditor() {
        editorState.intValue = EpicEditor.NONE.ordinal
    }

    /** Back to the All tab with nothing open, as another project starts. */
    fun close() {
        closeEditor()
        showTab(DevelopmentTab.ALL)
    }
}

/** The [EpicPagesState] of a route; every field survives a rotation. */
@Composable
internal fun rememberEpicPages(): EpicPagesState {
    val tab = rememberSaveable { mutableIntStateOf(DevelopmentTab.ALL.ordinal) }
    val open = rememberSaveable { mutableStateOf<Long?>(null) }
    val shown = rememberSaveable { mutableStateOf<Long?>(null) }
    val editor = rememberSaveable { mutableIntStateOf(EpicEditor.NONE.ordinal) }
    val name = rememberSaveable { mutableStateOf("") }
    val goal = rememberSaveable { mutableStateOf("") }
    val editorFor = rememberSaveable { mutableStateOf<Long?>(null) }
    return remember {
        EpicPagesState(
            tabState = tab,
            openState = open,
            shownState = shown,
            editorState = editor,
            nameState = name,
            goalState = goal,
            editorForState = editorFor,
        )
    }
}

/** The tabs of a Development project, [selected] underlined; a tap calls [onSelect]. */
@Composable
internal fun DevelopmentTabs(selected: DevelopmentTab, onSelect: (DevelopmentTab) -> Unit) {
    LabelTabs(
        labels = DevelopmentTab.entries.map { it.label() },
        selected = selected.ordinal,
        onSelect = { onSelect(DevelopmentTab.entries[it]) },
        modifier = Modifier.padding(horizontal = EInkTheme.sizes.Margin),
    )
}

/** "Work ›" over the title of a project's page: the marker is never cut, the [projectName] gives way to it. */
@Composable
internal fun ProjectCrumb(projectName: String) {
    val style = EInkTheme.typography.sectionHeader
    val color = EInkTheme.colors.content
    Row(
        Modifier.fillMaxWidth().padding(horizontal = EInkTheme.sizes.Margin),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = projectName,
            style = style,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Text(text = " ›", style = style, color = color, maxLines = 1, softWrap = false, modifier = Modifier.clearAndSetSemantics {})
    }
}

/**
 * The frame of the Epics tab and of an epic's page, which have no add field: with [crumb] the project's name over the
 * [title], then "⋯" ([onMenu]) and [actionLabel] ([onAction]), the [tabs] if any, the paged [list] in the height left and
 * the [bottomBar] (the Undo bar). Nothing scrolls or animates.
 */
@Composable
internal fun EpicsScreen(
    title: String,
    actionLabel: String,
    onAction: () -> Unit,
    onMenu: (() -> Unit)?,
    modifier: Modifier = Modifier,
    crumb: String? = null,
    onTitleClick: (() -> Unit)? = null,
    menuDescription: String = "Project menu",
    tabs: (@Composable () -> Unit)? = null,
    bottomBar: (@Composable () -> Unit)? = null,
    list: @Composable ColumnScope.() -> Unit,
) {
    val space = EInkTheme.sizes.Margin
    Column(modifier.fillMaxSize().testTag(EPICS_SCREEN_TAG).padding(top = space, bottom = space)) {
        if (crumb != null) ProjectCrumb(crumb)
        TasksTitleRow(
            title = title,
            actionLabel = actionLabel,
            onAction = onAction,
            onTitleClick = onTitleClick,
            onMenu = onMenu,
            menuDescription = menuDescription,
        )
        tabs?.invoke()
        list()
        bottomBar?.invoke()
    }
}

/**
 * The New epic or Edit epic page of [state]: the Rename page with a goal field under the name. The goal wraps and takes
 * the height left over Create or Save ([onSubmit], greyed while the name is blank). Back ([onBack]) changes nothing.
 */
@Composable
internal fun EpicEditorPage(state: EpicPagesState, onSubmit: () -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val creating = state.editor == EpicEditor.NEW
    val focusManager = LocalFocusManager.current
    ProjectPage(
        title = if (creating) NEW_EPIC_TITLE else EDIT_EPIC_TITLE,
        name = state.name,
        onNameChange = { state.name = it },
        type = null,
        onTypeChange = {},
        actionLabel = if (creating) "Create" else "Save",
        onSubmit = { if (state.name.isNotBlank()) onSubmit() },
        onBack = onBack,
        modifier = modifier,
        extra = {
            SectionLabel(EPIC_GOAL_LABEL)
            NoMotionTextField(
                value = state.goal,
                onValueChange = { state.goal = it },
                modifier = Modifier
                    .padding(horizontal = EInkTheme.sizes.Margin)
                    .fillMaxWidth()
                    .testTag(EPIC_GOAL_FIELD_TAG),
                singleLine = false,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus(force = true) }),
            )
        },
    )
}
