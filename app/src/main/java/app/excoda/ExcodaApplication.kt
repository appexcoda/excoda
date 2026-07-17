package app.excoda

import android.app.Application
import android.util.Log
import app.excoda.core.logging.LxLog
import app.excoda.core.settings.GlobalSettingsMigrations
import app.excoda.core.settings.GlobalSettingsRepository
import app.excoda.core.settings.SettingsRepository
import app.excoda.features.alphatab.AlphaTabModule
import app.excoda.features.pdf.NativePdfModule
import app.excoda.features.registra.RegistraApiFactory
import app.excoda.features.sync.SyncModule
import dagger.hilt.android.HiltAndroidApp
import org.bouncycastle.jce.provider.BouncyCastleProvider
import java.security.MessageDigest
import java.security.Security
import javax.inject.Inject

@HiltAndroidApp
class ExcodaApplication : Application() {
    @Inject
    lateinit var globalSettingsRepository: GlobalSettingsRepository
    
    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var registraApiFactory: RegistraApiFactory

    override fun onCreate() {
        super.onCreate()

        setupBouncyCastle()

        GlobalSettingsMigrations.register()

        AlphaTabModule.initialize(globalSettingsRepository, registraApiFactory)
        NativePdfModule.initialize(globalSettingsRepository, settingsRepository)
        SyncModule.initialize()
        
        cleanupPreviewFiles()
    }

    private fun setupBouncyCastle() {
        try {
            val existingProvider = Security.getProvider("BC")
            
            if (existingProvider !is BouncyCastleProvider) {
                Security.removeProvider("BC")
                Security.insertProviderAt(BouncyCastleProvider(), 1)
                Log.i("BC_SETUP", "BouncyCastle registered at position 1")
            }

            MessageDigest.getInstance("MD4", "BC")
            Log.i("BC_SETUP", "Verification: MD4 algorithm is functional.")
            
        } catch (e: Exception) {
            Log.e("BC_SETUP", "CRITICAL: BouncyCastle verification failed! SMB sync may not work.", e)
        }
    }
    
    private fun cleanupPreviewFiles() {
        try {
            val cacheDir = cacheDir
            val previewFiles = cacheDir.listFiles { file ->
                file.isFile && file.name.startsWith("preview_")
            } ?: emptyArray()
            
            var deletedCount = 0
            var deletedSize = 0L
            
            previewFiles.forEach { file ->
                try {
                    deletedSize += file.length()
                    if (file.delete()) {
                        deletedCount++
                    }
                } catch (e: Exception) {
                    LxLog.w("ExcodaApplication", "Failed to delete preview file: ${file.name}", e)
                }
            }
            
            if (deletedCount > 0) {
                val sizeKb = deletedSize / 1024
                LxLog.i("ExcodaApplication", "Cleaned up $deletedCount preview files ($sizeKb KB)")
            }
        } catch (e: Exception) {
            LxLog.e("ExcodaApplication", "Failed to cleanup preview files", e)
        }
    }
}
