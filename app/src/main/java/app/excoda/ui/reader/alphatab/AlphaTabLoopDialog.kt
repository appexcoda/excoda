package app.excoda.ui.reader.alphatab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.excoda.R
import app.excoda.ui.reader.DigitsOnlyInputTransformation

private object AlphaTabLoopTokens {
    const val FIELD_SPACING_DP = 12
}

@Composable
fun AlphaTabLoopDialog(
    measureCount: Int,
    onLoop: (start: Int, end: Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fieldStart = rememberTextFieldState()
    val fieldEnd = rememberTextFieldState()
    val startLabel = stringResource(R.string.alphatab_loop_start)
    val endLabel = stringResource(R.string.alphatab_loop_end)
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = { Text(stringResource(R.string.alphatab_loop_title)) },
        text = {
            val focusRequester = remember { FocusRequester() }
            LaunchedEffect(Unit) {
                focusRequester.requestFocus()
            }
            Column(verticalArrangement = Arrangement.spacedBy(AlphaTabLoopTokens.FIELD_SPACING_DP.dp)) {
                OutlinedTextField(
                    state = fieldStart,
                    inputTransformation = DigitsOnlyInputTransformation,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    label = { Text(startLabel) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, autoCorrectEnabled = false),
                    modifier = Modifier
                        .focusRequester(focusRequester)
                        .semantics { contentDescription = startLabel },
                )
                OutlinedTextField(
                    state = fieldEnd,
                    inputTransformation = DigitsOnlyInputTransformation,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    label = { Text(endLabel) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, autoCorrectEnabled = false),
                    modifier = Modifier.semantics { contentDescription = endLabel },
                )
            }
        },
        confirmButton = {
            val start = fieldStart.text.toString()
            val end = fieldEnd.text.toString()
            val range = resolveLoop(start, end, measureCount)
            TextButton(
                onClick = { if (range != null) onLoop(range.first, range.second) else onDismiss() },
                enabled = canLoop(start, end, measureCount),
            ) {
                Text(stringResource(R.string.alphatab_loop_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

internal fun canLoop(start: String, end: String, measureCount: Int): Boolean =
    resolveLoop(start, end, measureCount) != null

internal fun resolveLoop(start: String, end: String, measureCount: Int): Pair<Int, Int>? {
    val startMeasure = start.toIntOrNull()
    val endMeasure = end.toIntOrNull()
    val usable = startMeasure != null && startMeasure > 0 && (endMeasure == null || endMeasure > 0)
    if (!usable) return null
    val finalEnd = endMeasure ?: startMeasure
    return if (startMeasure <= measureCount && finalEnd >= startMeasure) startMeasure to finalEnd else null
}
