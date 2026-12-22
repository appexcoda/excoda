package app.excoda.data.backup

import app.excoda.data.db.AlphaTabInkEntity
import app.excoda.data.db.AppSettingEntity
import app.excoda.data.db.LauncherStateEntity
import app.excoda.data.db.PdfInkEntity
import app.excoda.data.db.PdfPageCropEntity
import app.excoda.data.db.PdfTextNoteEntity
import app.excoda.data.db.ReaderFileSettingEntity
import app.excoda.data.db.ScoreEntity
import app.excoda.data.db.TabEntity
import app.excoda.data.db.TabStateEntity
import kotlinx.serialization.Serializable

@Serializable
data class BackupFile(
    val formatVersion: Int,
    val appVersionName: String,
    val tabs: List<TabEntity>,
    val scores: List<ScoreEntity>,
    val launcherState: LauncherStateEntity?,
    val tabStates: List<TabStateEntity>,
    val readerFileSettings: List<ReaderFileSettingEntity>,
    val pdfInk: List<PdfInkEntity>,
    val alphaTabInk: List<AlphaTabInkEntity>,
    val pdfTextNotes: List<PdfTextNoteEntity>,
    val pdfPageCrops: List<PdfPageCropEntity>,
    val appSettings: List<AppSettingEntity>,
) {
    companion object {
        const val FORMAT_VERSION = 1
    }
}
