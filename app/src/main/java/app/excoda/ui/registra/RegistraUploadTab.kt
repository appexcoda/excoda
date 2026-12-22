package app.excoda.ui.registra

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.excoda.R
import app.excoda.data.files.ScoreMimeTypes

private object UploadLayout {
    val FIELD_GAP = 12.dp
    val ROW_GAP = 4.dp
    val SCREEN_PADDING = 16.dp
}

@Composable
fun RegistraUploadTab(state: RegistraUiState, viewModel: RegistraViewModel, modifier: Modifier = Modifier) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        viewModel.onUploadPicked(uri)
    }

    Column(modifier = modifier.fillMaxSize().padding(UploadLayout.SCREEN_PADDING)) {
        val displayState = rememberTextFieldState(state.uploadName)
        LaunchedEffect(state.uploadName) {
            displayState.setTextAndPlaceCursorAtEnd(state.uploadName)
        }
        OutlinedTextField(
            state = displayState,
            readOnly = true,
            label = { Text(stringResource(R.string.registra_selected_file)) },
            lineLimits = TextFieldLineLimits.SingleLine,
            modifier = Modifier.fillMaxWidth(),
        )
        if (state.uploadNamePending) {
            Text(
                text = stringResource(R.string.registra_upload_reading),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = UploadLayout.ROW_GAP),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = UploadLayout.FIELD_GAP),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.isUploading) {
                CircularProgressIndicator(modifier = Modifier.height(24.dp))
                Spacer(Modifier.width(UploadLayout.FIELD_GAP))
            }
            OutlinedButton(
                onClick = { picker.launch(ScoreMimeTypes.PICKER_TYPES) },
                enabled = !state.isUploading,
            ) {
                Text(stringResource(R.string.registra_select_file))
            }
            Spacer(Modifier.width(UploadLayout.FIELD_GAP))
            Button(
                onClick = viewModel::upload,
                enabled = state.uploadUri != null &&
                    !state.uploadNamePending &&
                    !state.isUploading &&
                    !state.isDownloading,
            ) {
                Text(text = stringResource(R.string.registra_upload_button))
            }
        }
        state.uploadFailure?.takeIf { state.certificate == null }?.let { failure ->
            Text(
                text = failureText(LocalContext.current, failure.reason, failure.detail),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = UploadLayout.FIELD_GAP),
            )
        }
    }
}
