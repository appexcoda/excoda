package app.excoda.data.registra

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

@Singleton
class RegistraScratchCleaner @Inject constructor(@ApplicationContext private val context: Context) {

    suspend fun clean() {
        withContext(Dispatchers.IO) {
            val staleBefore = System.currentTimeMillis() - MAX_AGE.inWholeMilliseconds
            File(context.cacheDir, DIRECTORY)
                .listFiles()
                ?.forEach { entry ->
                    if (entry.lastModified() < staleBefore) entry.deleteRecursively()
                }
        }
    }

    companion object {
        const val DIRECTORY = "registra"
        val MAX_AGE: Duration = 48.hours
    }
}
