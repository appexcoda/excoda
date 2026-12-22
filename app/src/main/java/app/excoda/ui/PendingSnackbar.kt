package app.excoda.ui

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.flow.Flow

@Composable
fun <T> PendingSnackbarEffect(
    queue: Flow<List<T>>,
    snackbarHostState: SnackbarHostState,
    onShown: (T) -> Unit,
    text: (T) -> String,
) {
    LaunchedEffect(snackbarHostState) {
        queue.collect { pending ->
            pending.firstOrNull()?.let {
                snackbarHostState.showSnackbarWithClose(text(it))
                onShown(it)
            }
        }
    }
}
