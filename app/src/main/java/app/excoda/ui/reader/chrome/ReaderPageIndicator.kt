package app.excoda.ui.reader.chrome

object ReaderPageIndicator {
    fun label(firstVisiblePage: Int, pagesPerRow: Int, pageCount: Int): String {
        val first = firstVisiblePage.coerceIn(1, pageCount.coerceAtLeast(1))
        val last = (firstVisiblePage + pagesPerRow - 1).coerceAtMost(pageCount)
        return if (last <= first) {
            "$first / $pageCount"
        } else {
            "$first-$last / $pageCount"
        }
    }

    fun widestLabel(pagesPerRow: Int, pageCount: Int): String = label(
        firstVisiblePage = (pageCount - pagesPerRow + 1).coerceAtLeast(1),
        pagesPerRow = pagesPerRow,
        pageCount = pageCount,
    )
}
