package app.excoda.data.registra

import android.content.Context
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

interface PreviewUriIssuer {
    fun issue(file: File): String
}

@Singleton
class FileProviderPreviewUriIssuer @Inject constructor(@ApplicationContext private val context: Context) :
    PreviewUriIssuer {

    override fun issue(file: File): String =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file).toString()
}
