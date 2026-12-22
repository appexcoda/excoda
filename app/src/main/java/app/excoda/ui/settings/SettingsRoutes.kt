package app.excoda.ui.settings

import android.net.Uri

object SettingsRoutes {
    const val SETTINGS = "settings"
    const val SECTION = "$SETTINGS/{sectionId}"
}

fun settingsSectionRoute(sectionId: String): String = "${SettingsRoutes.SETTINGS}/${Uri.encode(sectionId)}"
