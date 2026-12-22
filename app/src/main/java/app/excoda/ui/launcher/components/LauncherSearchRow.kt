package app.excoda.ui.launcher.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.excoda.R
import kotlinx.coroutines.flow.drop

@Composable
fun LauncherSearchRow(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    imeVisible: Boolean = WindowInsets.ime.getBottom(LocalDensity.current) > 0,
    requestFocusWhenBlank: Boolean = false,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var focused by remember { mutableStateOf(false) }
    val fieldState = rememberSearchFieldState(query, onQueryChange)
    ImeFocusEffect(focused, imeVisible)
    InitialFocusEffect(requestFocusWhenBlank, focusRequester)
    OutlinedTextField(
        state = fieldState,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .onFocusChanged { focused = it.isFocused },
        placeholder = {
            Text(
                text = stringResource(R.string.launcher_search_hint),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        leadingIcon = {
            Icon(
                painter = painterResource(R.drawable.ic_search),
                contentDescription = null,
                modifier = Modifier.size(20.dp).testTag(LauncherSearchRowTags.LEADING_ICON),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(onClick = {
                    onQueryChange("")
                    focusRequester.requestFocus()
                    keyboard?.show()
                }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.launcher_clear_query_cd),
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            null
        },
        lineLimits = TextFieldLineLimits.SingleLine,
        shape = RoundedCornerShape(24.dp),
        textStyle = MaterialTheme.typography.bodyMedium,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            disabledBorderColor = MaterialTheme.colorScheme.outlineVariant,
        ),
    )
}

@Composable
private fun rememberSearchFieldState(query: String, onQueryChange: (String) -> Unit): TextFieldState {
    val fieldState = rememberTextFieldState(query)
    var lastSent by remember(fieldState) { mutableStateOf(fieldState.text.toString()) }
    val latestOnQueryChange by rememberUpdatedState(onQueryChange)
    LaunchedEffect(fieldState) {
        snapshotFlow { fieldState.text.toString() }
            .drop(1)
            .collect { value ->
                lastSent = value
                latestOnQueryChange(value)
            }
    }
    LaunchedEffect(query) {
        if (query != lastSent && fieldState.text.toString() != query) {
            fieldState.setTextAndPlaceCursorAtEnd(query)
        }
    }
    return fieldState
}

@Composable
private fun ImeFocusEffect(focused: Boolean, imeVisible: Boolean) {
    val focusManager = LocalFocusManager.current
    var imeShownWhileFocused by remember { mutableStateOf(false) }
    LaunchedEffect(focused, imeVisible) {
        if (focused && imeVisible) {
            imeShownWhileFocused = true
        } else if (!imeVisible && imeShownWhileFocused) {
            imeShownWhileFocused = false
            if (focused) focusManager.clearFocus()
        }
    }
}

@Composable
private fun InitialFocusEffect(requestFocusWhenBlank: Boolean, focusRequester: FocusRequester) {
    LaunchedEffect(requestFocusWhenBlank) {
        if (requestFocusWhenBlank) focusRequester.requestFocus()
    }
}

internal object LauncherSearchRowTags {
    const val LEADING_ICON = "launcherSearchRowLeadingIcon"
}
