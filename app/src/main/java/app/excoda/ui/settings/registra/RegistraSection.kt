package app.excoda.ui.settings.registra

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import app.excoda.R
import app.excoda.data.registra.RegistraSettingsRegistry
import app.excoda.ui.settings.SettingsSection

object RegistraSection : SettingsSection {
    const val SECTION_ID = RegistraSettingsRegistry.SECTION_ID

    override val id: String = SECTION_ID
    override val order: Int = 30

    @get:StringRes
    override val titleRes: Int = R.string.registra_title

    @get:StringRes
    override val summaryRes: Int = R.string.registra_summary

    @get:DrawableRes
    override val iconRes: Int = R.drawable.ic_storage

    @Composable
    override fun Content() {
        val viewModel = hiltViewModel<RegistraSettingsViewModel>()
        RegistraSectionContent(viewModel = viewModel)
    }
}
