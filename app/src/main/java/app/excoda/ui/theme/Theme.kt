package app.excoda.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.materialkolor.PaletteStyle
import com.materialkolor.material3.DynamicMaterialTheme

@Composable
fun ExcodaTheme(content: @Composable () -> Unit) {
    DynamicMaterialTheme(
        seedColor = SeedColor,
        isDark = false,
        style = PaletteStyle.Cmf(tertiarySeedColor = TertiarySeedColor),
    ) {
        val scheme = MaterialTheme.colorScheme
        MaterialTheme(colorScheme = scheme.copy(background = scheme.surfaceContainerLow)) {
            content()
        }
    }
}

@Composable
fun selectedTabPillColors(): Pair<Color, Color> =
    MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
