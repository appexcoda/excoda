package app.excoda.core.reader

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import app.excoda.core.logging.LxLog
import java.security.MessageDigest

object DocumentId {
    fun fromUriWithMetadata(context: Context, uri: Uri): String {
        val contentResolver = context.contentResolver
        var metadata = uri.toString()
        try {
            contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIndex != -1) metadata += cursor.getLong(sizeIndex)

                    val dateIndex = cursor.getColumnIndex("last_modified")
                    if (dateIndex != -1) metadata += cursor.getLong(dateIndex)
                }
            }
        } catch (e: Exception) {
            LxLog.w("DocumentId", "Failed to get metadata for $uri", e)
        }

        return MessageDigest.getInstance("SHA-256")
            .digest(metadata.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }
}