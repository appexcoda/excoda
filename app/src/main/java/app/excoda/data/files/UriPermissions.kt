package app.excoda.data.files

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

fun interface UriPermissionGranter {
    suspend fun grant(uri: Uri): Boolean
}

fun interface UriPermissionReleaser {
    suspend fun release(uris: List<String>)
}

fun interface UriGrantReader {
    suspend fun persistedReadGrantUris(): Set<String>
}

fun interface UriGrantSweeper {
    suspend fun sweep(keptUris: Set<String>, candidates: Set<String>)
}

fun interface UriReferenceSource {
    suspend fun referencedUris(): Set<String>
}

fun interface WritableUriPermissionGranter {
    suspend fun grantReadWrite(uri: Uri): Boolean
}

class ContentResolverUriPermissionGranter @Inject constructor(@ApplicationContext private val context: Context) :
    UriPermissionGranter {
    override suspend fun grant(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        guard(uri) {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}

class ContentResolverWritableUriPermissionGranter @Inject constructor(
    @ApplicationContext private val context: Context,
) : WritableUriPermissionGranter {
    override suspend fun grantReadWrite(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        guard(uri) {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
    }
}

private fun guard(uri: Uri, block: () -> Unit): Boolean = try {
    block()
    true
} catch (expected: Exception) {
    Log.w(TAG, "a persistable grant was refused for $uri", expected)
    false
}

private const val TAG = "UriPermissions"
