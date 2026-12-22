package app.excoda.ui.reader.alphatab

import androidx.compose.ui.unit.Dp
import kotlin.math.roundToInt

data class AlphaTabDisplayPlan(
    val columns: Int,
    val scale: Double,
    val pageHeight: Double,
    val reservedPageBottomHeight: Double,
    val stretchForce: Double,
    val barsPerRow: Double,
    val firstSystemPaddingTop: Double,
    val systemPaddingTop: Double,
    val systemPaddingBottom: Double,
    val padding: List<Int>,
    val secondaryGlyphAlpha: Double,
) {
    companion object {
        const val SECONDARY_GLYPH_ALPHA = 150.0
        const val AUTOMATIC_BARS = -1.0

        fun of(
            style: AlphaTabStyleSettings,
            landscape: Boolean,
            measuredHeightPx: Int,
            density: Float,
            toolbarStrip: Dp,
        ): AlphaTabDisplayPlan = AlphaTabDisplayPlan(
            columns = AlphaTabLayout.columnsFor(landscape),
            scale = style.scale,
            pageHeight = AlphaTabLayout.pageHeightFor(measuredHeightPx, density, style.scale),
            reservedPageBottomHeight = AlphaTabLayout.pageHeightFor(
                (toolbarStrip.value * density).roundToInt(),
                density,
                style.scale,
            ),
            stretchForce = style.stretch,
            barsPerRow = if (style.isAutomaticBarsPerRow) {
                AUTOMATIC_BARS
            } else {
                style.barsPerRow.toDouble()
            },
            firstSystemPaddingTop = style.firstSystemPaddingTop.toDouble(),
            systemPaddingTop = style.systemPaddingTop.toDouble(),
            systemPaddingBottom = style.systemPaddingBottom.toDouble(),
            padding = style.padding,
            secondaryGlyphAlpha = SECONDARY_GLYPH_ALPHA,
        )
    }
}

data class AlphaTabLoopRange(val startIndex: Int, val endIndex: Int) {
    companion object {
        fun of(startMeasure: Int, endMeasure: Int, measureTotal: Int): AlphaTabLoopRange? {
            if (measureTotal <= 0) return null
            val last = measureTotal - 1
            val start = (startMeasure - 1).coerceIn(0, last)
            val end = (endMeasure - 1).coerceIn(start, last)
            return AlphaTabLoopRange(start, end)
        }
    }
}

object AlphaTabPageTarget {
    fun onRender(pageCount: Int, currentPage: Int, pendingPage: Int?): Int? = when {
        pageCount <= 0 -> null
        pageCount in 1..currentPage -> AlphaTabLayout.FIRST_PAGE
        else -> pendingPage ?: currentPage
    }
}
