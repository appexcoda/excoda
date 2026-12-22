package app.excoda.ui.reader

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import app.excoda.R

@Composable
fun GoToPageDialog(
    currentPage: Int,
    pageCount: Int,
    onPageSelected: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fieldState = rememberTextFieldState(currentPage.toString())
    val target = fieldState.text.toString().toIntOrNull()?.takeIf { it in 1..pageCount }?.minus(1)
    val pageNumberLabel = stringResource(R.string.reader_page_input_cd)
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = { Text(stringResource(R.string.reader_go_to_page_title)) },
        text = {
            val focusRequester = remember { FocusRequester() }
            val keyboardController = LocalSoftwareKeyboardController.current
            LaunchedEffect(Unit) {
                focusRequester.requestFocus()
                keyboardController?.show()
            }
            OutlinedTextField(
                state = fieldState,
                inputTransformation = DigitsOnlyInputTransformation,
                lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, autoCorrectEnabled = false),
                modifier = Modifier
                    .focusRequester(focusRequester)
                    .semantics { contentDescription = pageNumberLabel },
            )
        },
        confirmButton = {
            TextButton(
                onClick = { target?.let(onPageSelected) },
                enabled = target != null,
            ) {
                Text(stringResource(R.string.reader_go_to_page_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
