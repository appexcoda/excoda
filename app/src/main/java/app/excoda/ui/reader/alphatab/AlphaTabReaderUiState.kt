package app.excoda.ui.reader.alphatab

sealed interface AlphaTabReaderUiState {
    data object Loading : AlphaTabReaderUiState

    data class Failed(val reason: ScoreReadFailure) : AlphaTabReaderUiState

    data class Ready(
        val committedPage: Int,
        val pageCount: Int,
        val columns: Int,
        val isPlaying: Boolean,
        val isPlayerReady: Boolean,
        val isLoopActive: Boolean,
        val measureCount: Int,
    ) : AlphaTabReaderUiState
}
