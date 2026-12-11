package com.elvisgastelum.einklauncher.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.elvisgastelum.einklauncher.ui.components.NoMotionTextField
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** Test tag of the search field. */
const val SEARCH_FIELD_TAG = "search_field"

/** Test tag of the heavy rule under the search field. */
const val SEARCH_FIELD_RULE_TAG = "search_field_rule"

/** Text shown in the list when the query matches no app. */
const val NO_APPS_MATCH_TEXT = "No apps match"

/** Placeholder of the empty search field. */
const val SEARCH_PLACEHOLDER = "Search apps"

/**
 * Single-line search field with a heavy rule under it, as in the design; the keyboard Go action
 * calls [onGo]. [focusRequester] targets the text field itself. Static: no animation.
 */
@Composable
fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onGo: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    Column(modifier.fillMaxWidth()) {
        NoMotionTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .testTag(SEARCH_FIELD_TAG),
            singleLine = true,
            placeholder = SEARCH_PLACEHOLDER,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go, keyboardType = KeyboardType.Text),
            keyboardActions = KeyboardActions(onGo = { onGo() }),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(EInkTheme.sizes.Hairline)
                .background(EInkTheme.colors.content)
                .testTag(SEARCH_FIELD_RULE_TAG),
        )
    }
}
