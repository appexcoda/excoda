package app.excoda.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.excoda.R

suspend fun SnackbarHostState.showSnackbarWithClose(message: String): SnackbarResult =
    showSnackbar(message, withDismissAction = true, duration = SnackbarDuration.Short)

@Composable
fun SnackbarHostWithClose(hostState: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(hostState, modifier) { data ->
        Surface(
            modifier = Modifier
                .testTag(SnackbarWithCloseTags.SURFACE)
                .padding(all = SNACKBAR_OUTER_PADDING),
            shape = SnackbarDefaults.shape,
            color = SnackbarDefaults.color,
            contentColor = SnackbarDefaults.contentColor,
            shadowElevation = SNACKBAR_CONTAINER_ELEVATION,
        ) {
            Row(
                modifier = Modifier
                    .widthIn(max = SNACKBAR_MAX_WIDTH)
                    .heightIn(min = SNACKBAR_SINGLE_LINE_HEIGHT),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    data.visuals.message,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(
                            start = SNACKBAR_HORIZONTAL_SPACING,
                            top = SNACKBAR_VERTICAL_SPACING,
                            bottom = SNACKBAR_VERTICAL_SPACING,
                        ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (data.visuals.withDismissAction) {
                    IconButton(onClick = { data.dismiss() }) {
                        Icon(
                            painterResource(R.drawable.ic_close),
                            contentDescription = stringResource(R.string.snackbar_dismiss_cd),
                        )
                    }
                }
            }
        }
    }
}

internal object SnackbarWithCloseTags {
    const val SURFACE = "snackbarWithClose"
}

private val SNACKBAR_MAX_WIDTH: Dp = 600.dp
private val SNACKBAR_CONTAINER_ELEVATION: Dp = 3.dp
private val SNACKBAR_SINGLE_LINE_HEIGHT: Dp = 48.dp
private val SNACKBAR_OUTER_PADDING: Dp = 12.dp
private val SNACKBAR_HORIZONTAL_SPACING: Dp = 16.dp
private val SNACKBAR_VERTICAL_SPACING: Dp = 6.dp
