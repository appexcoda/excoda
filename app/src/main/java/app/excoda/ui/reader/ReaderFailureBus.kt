package app.excoda.ui.reader

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import javax.inject.Inject
import javax.inject.Singleton

enum class ReaderFailureReason { NOT_FOUND, PERMISSION_DENIED, UNSUPPORTED }

data class ReaderDocumentFailure(val uri: String, val reason: ReaderFailureReason, val message: String)

@Singleton
class ReaderFailureBus @Inject constructor() {
    private val channel = Channel<ReaderDocumentFailure>(Channel.BUFFERED)

    val failures: Flow<ReaderDocumentFailure> = channel.receiveAsFlow()

    fun report(failure: ReaderDocumentFailure) {
        channel.trySend(failure)
    }
}
