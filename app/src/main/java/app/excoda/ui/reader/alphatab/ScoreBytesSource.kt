@file:OptIn(kotlin.contracts.ExperimentalContracts::class, ExperimentalUnsignedTypes::class)

package app.excoda.ui.reader.alphatab

import alphaTab.AlphaTabError
import alphaTab.Settings
import alphaTab.core.ecmaScript.Uint8Array
import alphaTab.importer.ScoreLoader
import alphaTab.model.Score
import android.content.Context
import android.net.Uri
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.io.IOException
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

class ScoreBytesSource @Inject constructor(@ApplicationContext private val context: Context) {
    suspend fun read(uri: Uri): ScoreBytesResult = withContext(Dispatchers.IO) {
        try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes == null) {
                ScoreBytesResult.Failed(ScoreReadFailure.NOT_FOUND)
            } else {
                ScoreBytesResult.Read(bytes)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: FileNotFoundException) {
            ScoreBytesResult.Failed(ScoreReadFailure.NOT_FOUND)
        } catch (_: SecurityException) {
            ScoreBytesResult.Failed(ScoreReadFailure.PERMISSION_DENIED)
        } catch (_: IOException) {
            ScoreBytesResult.Failed(ScoreReadFailure.NOT_FOUND)
        } catch (expected: Exception) {
            Log.w(TAG, "read failed (${expected.javaClass.name})")
            ScoreBytesResult.Failed(ScoreReadFailure.UNKNOWN)
        }
    }

    private companion object {
        const val TAG = "ScoreBytesSource"
    }
}

sealed interface ScoreBytesResult {
    class Read(val bytes: ByteArray) : ScoreBytesResult

    data class Failed(val reason: ScoreReadFailure) : ScoreBytesResult
}

enum class ScoreReadFailure { NOT_FOUND, PERMISSION_DENIED, UNSUPPORTED_FORMAT, UNKNOWN }

class ScoreParser(private val dispatcher: CoroutineDispatcher = Dispatchers.Default) {
    suspend fun parse(bytes: ByteArray, settings: Settings): ScoreParseResult = withContext(dispatcher) {
        try {
            PARSE_GATE.withLock {
                ScoreParseResult.Parsed(
                    ScoreLoader.loadScoreFromBytes(Uint8Array(bytes.asUByteArray()), settings),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (expected: AlphaTabError) {
            Log.w("ScoreParser", "parse failed", expected)
            ScoreParseResult.Failed(ScoreReadFailure.UNSUPPORTED_FORMAT)
        } catch (expected: Exception) {
            Log.w("ScoreParser", "parse failed", expected)
            ScoreParseResult.Failed(ScoreReadFailure.UNSUPPORTED_FORMAT)
        }
    }

    private companion object {
        val PARSE_GATE = Mutex()
    }
}

sealed interface ScoreParseResult {
    class Parsed(val score: Score) : ScoreParseResult

    data class Failed(val reason: ScoreReadFailure) : ScoreParseResult
}
