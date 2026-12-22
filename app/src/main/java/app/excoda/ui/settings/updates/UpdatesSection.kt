package app.excoda.ui.settings.updates

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import app.excoda.R
import app.excoda.ui.settings.SettingsSection

object UpdatesSection : SettingsSection {
    const val SECTION_ID = "updates"

    override val id: String = SECTION_ID
    override val order: Int = 40

    @get:StringRes
    override val titleRes: Int = R.string.updates_title

    @get:StringRes
    override val summaryRes: Int = R.string.updates_summary

    @get:DrawableRes
    override val iconRes: Int = R.drawable.ic_system_update

    @Composable
    override fun Content() {
        val viewModel = hiltViewModel<UpdatesSettingsViewModel>()
        UpdatesSectionContent(viewModel = viewModel)
    }
}
