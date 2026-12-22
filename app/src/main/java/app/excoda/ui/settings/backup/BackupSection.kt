package app.excoda.ui.settings.backup

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import app.excoda.R
import app.excoda.ui.settings.SettingsSection

internal object BackupSection : SettingsSection {
    const val SECTION_ID = "backup"

    override val id: String = SECTION_ID
    override val order: Int = 50

    @get:StringRes
    override val titleRes: Int = R.string.backup_title

    @get:StringRes
    override val summaryRes: Int = R.string.backup_summary

    @get:DrawableRes
    override val iconRes: Int = R.drawable.ic_settings_backup_restore

    @Composable
    override fun Content() {
        val viewModel = hiltViewModel<BackupSettingsViewModel>()
        BackupSectionContent(viewModel = viewModel)
    }
}
