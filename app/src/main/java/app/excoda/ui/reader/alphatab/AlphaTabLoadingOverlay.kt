package app.excoda.ui.reader.alphatab

internal object AlphaTabLoadingOverlay {
    fun shouldShow(state: AlphaTabReaderUiState, rendered: Boolean): Boolean = when (state) {
        AlphaTabReaderUiState.Loading -> true
        is AlphaTabReaderUiState.Ready -> !rendered
        is AlphaTabReaderUiState.Failed -> false
    }

    fun shouldShowChrome(state: AlphaTabReaderUiState, revealed: Boolean): Boolean = when (state) {
        AlphaTabReaderUiState.Loading -> false
        is AlphaTabReaderUiState.Ready -> revealed
        is AlphaTabReaderUiState.Failed -> false
    }
}
