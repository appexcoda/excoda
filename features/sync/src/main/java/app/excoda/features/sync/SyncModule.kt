package app.excoda.features.sync

import app.excoda.core.settings.SettingsRegistry

object SyncModule {
    fun initialize() {
        SettingsRegistry.register(SyncSettingsContributor)
    }
}