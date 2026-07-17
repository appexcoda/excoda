package app.excoda.features.registra

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContract

fun getMimeTypeForFile(fileName: String): String {
    return when (fileName.substringAfterLast('.', "").lowercase()) {
        "pdf" -> "application/pdf"
        "gp", "gpx", "gp3", "gp4", "gp5" -> "application/octet-stream"
        "musicxml" -> "application/vnd.recordare.musicxml+xml"
        "xml" -> "application/xml"
        "mscz" -> "application/vnd.recordare.musicxml.mscz"
        else -> "application/octet-stream"
    }
}

class CreateCustomDocument : ActivityResultContract<Pair<String, String>, Uri?>() {
    override fun createIntent(context: Context, input: Pair<String, String>): Intent {
        return Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(input.second)
            .putExtra(Intent.EXTRA_TITLE, input.first)
    }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? {
        return if (resultCode == Activity.RESULT_OK) intent?.data else null
    }
}
