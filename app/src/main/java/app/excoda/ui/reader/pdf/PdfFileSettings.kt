package app.excoda.ui.reader.pdf

import app.excoda.data.settings.EnumCodec
import app.excoda.data.settings.IntCodec
import app.excoda.data.settings.ReaderFileValue

object PdfFileSettings {
    val lastPage = ReaderFileValue("pdf.lastPage", IntCodec)
    val pageTurn = ReaderFileValue("pdf.pageTurn", EnumCodec(PdfPageTurn.entries))
}
