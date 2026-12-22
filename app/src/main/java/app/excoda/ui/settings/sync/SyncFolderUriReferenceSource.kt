package app.excoda.ui.settings.sync

import app.excoda.data.files.UriReferenceSource
import app.excoda.data.settings.StrictSettingsReader
import app.excoda.data.settings.readStrict
import app.excoda.data.sync.SyncSettingsRegistry
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SyncFolderUriReferenceSource @Inject constructor(private val store: StrictSettingsReader) : UriReferenceSource {
    override suspend fun referencedUris(): Set<String> = setOfNotNull(
        store.readStrict(SyncSettingsRegistry.SECTION_ID, SyncSettingsRegistry.LOCAL_FOLDER)
            ?.takeIf { it.isNotBlank() },
    )
}
