package app.excoda.ui.reader.pdf

enum class PdfPageTurn { SPREAD, ONE_PAGE }

data class PdfPageView(val left: Int, val right: Int?) {
    val pages: List<Int> get() = listOfNotNull(left, right)
}

fun pdfPageViewCount(turn: PdfPageTurn, landscape: Boolean, pageCount: Int): Int = when {
    pageCount <= 0 -> 0
    !landscape -> pageCount
    turn == PdfPageTurn.SPREAD -> (pageCount + 1) / 2
    else -> (pageCount - 1).coerceAtLeast(1)
}

fun pdfPageView(turn: PdfPageTurn, landscape: Boolean, index: Int, pageCount: Int): PdfPageView = when {
    pageCount <= 0 -> PdfPageView(0, null)
    !landscape -> PdfPageView(index.coerceIn(0, pageCount - 1), null)
    turn == PdfPageTurn.SPREAD -> spreadView(index, pageCount)
    else -> onePageView(index, pageCount)
}

private fun spreadView(index: Int, pageCount: Int): PdfPageView {
    val view = index.coerceIn(0, pdfPageViewCount(PdfPageTurn.SPREAD, landscape = true, pageCount = pageCount) - 1)
    return PdfPageView(view * 2, (view * 2 + 1).takeIf { it < pageCount })
}

private fun onePageView(index: Int, pageCount: Int): PdfPageView {
    val view = index.coerceIn(0, pdfPageViewCount(PdfPageTurn.ONE_PAGE, landscape = true, pageCount = pageCount) - 1)
    return PdfPageView(view, (view + 1).takeIf { it < pageCount })
}

fun pdfViewIndexOfPage(turn: PdfPageTurn, landscape: Boolean, page: Int, pageCount: Int): Int = when {
    pageCount <= 0 -> 0
    !landscape -> page.coerceIn(0, pageCount - 1)
    turn == PdfPageTurn.SPREAD -> page.coerceIn(0, pageCount - 1) / 2
    else -> page.coerceIn(0, pageCount - 1).coerceAtMost(pdfPageViewCount(turn, landscape, pageCount) - 1)
}
