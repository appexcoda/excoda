package app.excoda.ui.reader.chrome

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.excoda.ui.theme.ReaderChromeTokens

@Composable
fun ReaderToolbarHost(visible: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
        ) {
            Surface(
                shape = RoundedCornerShape(ReaderChromeTokens.CONTAINER_SHAPE),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = ReaderChromeTokens.CONTAINER_ELEVATION,
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(bottom = ReaderChromeTokens.CONTAINER_MARGIN_BOTTOM),
            ) {
                Column(
                    Modifier.padding(
                        start = ReaderChromeTokens.CONTAINER_PADDING_HORIZONTAL,
                        end = ReaderChromeTokens.CONTAINER_PADDING_HORIZONTAL,
                    ),
                ) { content() }
            }
        }
    }
}
