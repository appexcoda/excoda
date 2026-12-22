package app.excoda.data.files

import android.util.Log
import kotlinx.coroutines.CancellationException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UriGrantReconciler @Inject constructor(
    private val reader: UriGrantReader,
    private val sources: Set<@JvmSuppressWildcards UriReferenceSource>,
    private val sweeper: UriGrantSweeper,
) {
    suspend fun reconcile() {
        val candidates = capturedGrants() ?: return
        val referenced = mutableSetOf<String>()
        for (source in sources) {
            try {
                referenced += source.referencedUris()
            } catch (e: CancellationException) {
                throw e
            } catch (expected: Exception) {
                Log.w(TAG, "a uri reference source failed; sweeping nothing rather than its grants", expected)
                return
            }
        }
        try {
            sweeper.sweep(referenced, candidates)
        } catch (e: CancellationException) {
            throw e
        } catch (expected: Exception) {
            Log.w(TAG, "sweep failed", expected)
        }
    }

    private suspend fun capturedGrants(): Set<String>? = try {
        reader.persistedReadGrantUris()
    } catch (e: CancellationException) {
        throw e
    } catch (expected: Exception) {
        Log.w(TAG, "the grant snapshot failed; sweeping nothing rather than its grants", expected)
        null
    }

    private companion object {
        const val TAG = "UriGrantReconciler"
    }
}
