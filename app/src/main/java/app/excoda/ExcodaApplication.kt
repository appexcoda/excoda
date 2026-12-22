package app.excoda

import android.app.Application
import app.excoda.data.files.UriGrantReconciler
import app.excoda.data.registra.RegistraScratchCleaner
import app.excoda.di.ApplicationScope
import app.excoda.legacy.LegacyImport
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class ExcodaApplication : Application() {
    @Inject
    lateinit var uriGrantReconciler: UriGrantReconciler

    @Inject
    lateinit var legacyImport: LegacyImport

    @Inject
    lateinit var scratchCleaner: RegistraScratchCleaner

    @Inject
    @ApplicationScope
    lateinit var applicationScope: CoroutineScope

    override fun onCreate() {
        super.onCreate()
        applicationScope.launch {
            if (legacyImport.run()) {
                uriGrantReconciler.reconcile()
            }
        }
        applicationScope.launch {
            scratchCleaner.clean()
        }
    }
}
