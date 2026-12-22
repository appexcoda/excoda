package app.excoda.ui.reader.pdf

import androidx.compose.foundation.pager.PagerState
import app.excoda.ui.reader.ReaderNavigator

class PdfReaderNavigator(
    private val pagerState: PagerState,
    private val turn: PdfPageTurn,
    private val landscape: Boolean,
    override val pageCount: Int,
) : ReaderNavigator {
    val viewCount: Int get() = pdfPageViewCount(turn, landscape, pageCount)

    val pagesPerRow: Int get() = if (landscape) 2 else 1

    val currentViewIndex: Int get() = pagerState.currentPage.coerceIn(0, (viewCount - 1).coerceAtLeast(0))

    val currentView: PdfPageView get() = pdfPageView(turn, landscape, currentViewIndex, pageCount)

    override val currentPage: Int get() = currentView.left

    override suspend fun goToPage(page: Int) {
        if (pageCount <= 0) return
        pagerState.scrollToPage(pdfViewIndexOfPage(turn, landscape, page, pageCount))
    }

    override suspend fun next() {
        pagerState.scrollToPage((currentViewIndex + 1).coerceAtMost((viewCount - 1).coerceAtLeast(0)))
    }

    override suspend fun previous() {
        pagerState.scrollToPage((currentViewIndex - 1).coerceAtLeast(0))
    }

    override suspend fun first() {
        pagerState.scrollToPage(0)
    }

    override suspend fun last() {
        pagerState.scrollToPage((viewCount - 1).coerceAtLeast(0))
    }
}
