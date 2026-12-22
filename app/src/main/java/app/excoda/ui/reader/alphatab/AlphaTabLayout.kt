package app.excoda.ui.reader.alphatab

import app.excoda.ui.reader.chrome.ReaderPageIndicator

object AlphaTabLayout {
    const val PORTRAIT_COLUMNS = 1
    const val LANDSCAPE_COLUMNS = 2
    const val FIRST_PAGE = 0

    fun columnsFor(landscape: Boolean): Int = if (landscape) LANDSCAPE_COLUMNS else PORTRAIT_COLUMNS

    fun pageHeightFor(viewHeightPx: Int, density: Float, scale: Double): Double = when {
        viewHeightPx <= 0 -> 0.0
        density <= 0f -> 0.0
        scale <= 0.0 -> 0.0
        else -> viewHeightPx / density / scale
    }

    fun atLeastOne(columns: Int): Int = if (columns < 1) 1 else columns

    fun rowOf(committedPage: Int, columns: Int): Int = committedPage.coerceAtLeast(0) / atLeastOne(columns)

    fun lastPageOf(pageCount: Int): Int = pageCount.coerceAtLeast(1) - 1

    fun nextPageOf(committedPage: Int, columns: Int, pageCount: Int): Int? {
        val next = committedPage + atLeastOne(columns)
        return next.takeIf { it < pageCount }
    }

    fun previousPageOf(committedPage: Int, columns: Int): Int? =
        (committedPage - atLeastOne(columns)).takeIf { it >= 0 }

    fun firstVisiblePageOf(committedPage: Int, columns: Int): Int =
        rowOf(committedPage, columns) * atLeastOne(columns) + 1

    fun firstPageOfSpread(page: Int, columns: Int): Int = rowOf(page, columns) * atLeastOne(columns)

    fun indicatorLabel(committedPage: Int, columns: Int, pageCount: Int): String =
        ReaderPageIndicator.label(firstVisiblePageOf(committedPage, columns), atLeastOne(columns), pageCount)
}
