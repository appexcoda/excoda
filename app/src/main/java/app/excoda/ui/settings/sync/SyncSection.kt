package app.excoda.ui.settings.sync

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import app.excoda.R
import app.excoda.data.sync.SyncSettingsRegistry
import app.excoda.ui.settings.SettingsSection

object SyncSection : SettingsSection {
    const val SECTION_ID = SyncSettingsRegistry.SECTION_ID

    override val id: String = SECTION_ID
    override val order: Int = 20

    @get:StringRes
    override val titleRes: Int = R.string.sync_title

    @get:StringRes
    override val summaryRes: Int = R.string.sync_summary

    @get:DrawableRes
    override val iconRes: Int = R.drawable.ic_sync

    @Composable
    override fun Content() {
        val viewModel = hiltViewModel<SyncSettingsViewModel>()
        SyncSectionContent(viewModel = viewModel)
    }
}
