@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package app.excoda.ui.reader.pdf

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.excoda.R
import app.excoda.ui.reader.alphatab.AlphaTabSectionHeader
import app.excoda.ui.reader.alphatab.AlphaTabSegmentedRow

private object PdfSheetLayout {
    const val PADDING_DP = 24
    const val SPACING_DP = 16
    const val SHEET_WIDTH_FRACTION = 0.75f
    const val DRAG_HANDLE_DP = 48
}

object PdfSheetTestTags {
    const val SHEET_CONTENT = "pdfSheetContent"
    const val SEGMENTED_PAGE_TURN = "pdfPageTurnRow"
}

@Composable
fun PdfStyleSheet(pageTurn: PdfPageTurn, onPageTurnSelect: (PdfPageTurn) -> Unit, onDismiss: () -> Unit) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    val windowWidthDp = with(LocalDensity.current) {
        LocalWindowInfo.current.containerSize.width.toDp()
    }
    val currentSheetWidthDp = minOf(windowWidthDp, BottomSheetDefaults.SheetMaxWidth)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetMaxWidth = currentSheetWidthDp * PdfSheetLayout.SHEET_WIDTH_FRACTION,
        contentWindowInsets = { WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom) },
    ) {
        val density = LocalDensity.current
        val safeDrawing = WindowInsets.safeDrawing
        val statusBarTop = with(density) { safeDrawing.getTop(density).toDp() }
        val navigationBarBottom = with(density) { safeDrawing.getBottom(density).toDp() }
        val windowHeightDp = with(density) {
            LocalWindowInfo.current.containerSize.height.toDp()
        }
        val sheetContentMaxHeight = (
            windowHeightDp -
                statusBarTop -
                navigationBarBottom -
                PdfSheetLayout.DRAG_HANDLE_DP.dp
            ).coerceAtLeast(0.dp)
        Column(
            modifier = Modifier
                .heightIn(max = sheetContentMaxHeight)
                .padding(all = PdfSheetLayout.PADDING_DP.dp)
                .verticalScroll(rememberScrollState())
                .testTag(PdfSheetTestTags.SHEET_CONTENT),
            verticalArrangement = Arrangement.spacedBy(PdfSheetLayout.SPACING_DP.dp),
        ) {
            AlphaTabSectionHeader(stringResource(R.string.pdf_sheet_section_page_turn))
            AlphaTabSegmentedRow(
                choices = listOf(
                    stringResource(R.string.pdf_page_turn_spread),
                    stringResource(R.string.pdf_page_turn_one_page),
                ),
                selectedIndex = if (pageTurn == PdfPageTurn.SPREAD) 0 else 1,
                enabled = true,
                testTag = PdfSheetTestTags.SEGMENTED_PAGE_TURN,
                onSelected = { chosen ->
                    onPageTurnSelect(if (chosen == 0) PdfPageTurn.SPREAD else PdfPageTurn.ONE_PAGE)
                },
            )
        }
    }
}
