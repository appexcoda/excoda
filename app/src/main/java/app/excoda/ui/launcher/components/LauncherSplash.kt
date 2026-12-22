package app.excoda.ui.launcher.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.excoda.R
import app.excoda.ui.LoadingSpinner

@Composable
fun LauncherSplash(modifier: Modifier = Modifier) {
    val loadingLabel = stringResource(R.string.launcher_loading_cd)
    Surface(
        modifier = modifier
            .fillMaxSize()
            .semantics { contentDescription = loadingLabel },
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            LoadingSpinner()
        }
    }
}
