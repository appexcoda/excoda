package app.excoda.ui.reader.pdf

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

class PdfDocumentSource @Inject constructor(@ApplicationContext private val context: Context) {
    internal var createCore: (ParcelFileDescriptor) -> PdfRendererCore = ::PdfRendererCore

    suspend fun open(uri: Uri): PdfOpenResult {
        var adopted: PdfRendererCore? = null
        try {
            return withContext(Dispatchers.IO) {
                when (val descriptor = openDescriptor(uri)) {
                    is DescriptorOpen.Failure -> PdfOpenResult.Failed(descriptor.reason)

                    is DescriptorOpen.Opened -> openRenderer(descriptor.fileDescriptor).also { opened ->
                        if (opened is PdfOpenResult.Opened) adopted = opened.document
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            val orphaned = adopted
            if (orphaned != null) {
                withContext(NonCancellable) {
                    close(orphaned)
                }
            }
            throw cancelled
        }
    }

    private fun openDescriptor(uri: Uri): DescriptorOpen = try {
        val descriptor = context.contentResolver.openFileDescriptor(uri, "r")
        if (descriptor == null) {
            DescriptorOpen.Failure(PdfOpenFailure.UNSUPPORTED)
        } else {
            DescriptorOpen.Opened(descriptor)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (expected: Exception) {
        Log.w(TAG, "descriptor open failed (${expected.javaClass.name})")
        DescriptorOpen.Failure(descriptorFailureOf(expected))
    }

    private suspend fun openRenderer(descriptor: ParcelFileDescriptor): PdfOpenResult {
        val core = createCore(descriptor)
        return try {
            core.openRenderer()
            if (core.pageCount > 0) {
                PdfOpenResult.Opened(core)
            } else {
                core.close()
                PdfOpenResult.Failed(PdfOpenFailure.UNSUPPORTED)
            }
        } catch (e: CancellationException) {
            core.close()
            throw e
        } catch (expected: Exception) {
            Log.w(TAG, "renderer open failed", expected)
            core.close()
            PdfOpenResult.Failed(PdfOpenFailure.UNSUPPORTED)
        }
    }

    suspend fun close(document: PdfRendererCore) = withContext(Dispatchers.IO) {
        try {
            document.close()
        } catch (e: CancellationException) {
            throw e
        } catch (expected: Exception) {
            Log.w(TAG, "close failed, the descriptor may still be held", expected)
        }
    }

    private sealed interface DescriptorOpen {
        data class Opened(val fileDescriptor: ParcelFileDescriptor) : DescriptorOpen
        data class Failure(val reason: PdfOpenFailure) : DescriptorOpen
    }

    private companion object {
        const val TAG = "PdfDocumentSource"
    }
}
