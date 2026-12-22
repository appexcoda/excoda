package app.excoda.ui.settings

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable

interface SettingsSection {
    val id: String
    val order: Int

    @get:StringRes
    val titleRes: Int

    @get:StringRes
    val summaryRes: Int

    @get:DrawableRes
    val iconRes: Int

    @Composable
    fun Content()
}
