package app.excoda.ui.settings.gestures

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import app.excoda.R
import app.excoda.ui.settings.SettingsSection

object GesturesSection : SettingsSection {
    const val SECTION_ID = GestureSettingsRegistry.SECTION_ID

    override val id: String = SECTION_ID
    override val order: Int = 10

    @get:StringRes
    override val titleRes: Int = R.string.gestures_title

    @get:StringRes
    override val summaryRes: Int = R.string.gestures_summary

    @get:DrawableRes
    override val iconRes: Int = R.drawable.ic_gesture_face

    @Composable
    override fun Content() {
        val viewModel = hiltViewModel<GesturesSettingsViewModel>()
        GesturesSectionContent(viewModel = viewModel)
    }
}
