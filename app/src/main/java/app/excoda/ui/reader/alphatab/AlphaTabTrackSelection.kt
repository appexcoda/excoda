@file:OptIn(kotlin.contracts.ExperimentalContracts::class, ExperimentalUnsignedTypes::class)

package app.excoda.ui.reader.alphatab

import alphaTab.collections.DoubleList
import alphaTab.model.Score
import app.excoda.data.files.DocumentType

object AlphaTabTrackSelection {
    const val ALL_TRACKS = -1

    fun namesOf(score: Score): List<String?> {
        val tracks = score.tracks
        return (0 until tracks.length.toInt()).map { index -> tracks[index].name.ifEmpty { null } }
    }

    fun indexesFor(selectedTrackIndex: Int, trackCount: Int): DoubleList = DoubleList().apply {
        when {
            trackCount <= 0 -> Unit
            selectedTrackIndex == ALL_TRACKS -> for (index in 0 until trackCount) push(index.toDouble())
            selectedTrackIndex in 0 until trackCount -> push(selectedTrackIndex.toDouble())
            else -> push(0.0)
        }
    }

    fun offersAllTracks(documentType: DocumentType?): Boolean =
        documentType == DocumentType.MUSICXML || documentType == DocumentType.XML

    fun isControlEnabled(trackCount: Int, documentType: DocumentType?): Boolean =
        trackCount > 1 || offersAllTracks(documentType)

    fun choiceIndexFor(selectedTrackIndex: Int, offersAll: Boolean): Int {
        if (selectedTrackIndex == ALL_TRACKS) return if (offersAll) ALL_TRACKS_CHOICE else FIRST_TRACK
        val offset = if (offersAll) 1 else 0
        return selectedTrackIndex.coerceAtLeast(FIRST_TRACK) + offset
    }

    fun selectedIndexFor(choiceIndex: Int, offersAll: Boolean, trackCount: Int): Int {
        val isAllChoice = offersAll && choiceIndex == ALL_TRACKS_CHOICE
        val index = if (isAllChoice) ALL_TRACKS else choiceIndex - if (offersAll) 1 else 0
        val inRange = index in 0 until trackCount
        return if (index == ALL_TRACKS || inRange) index else FIRST_TRACK
    }

    private const val ALL_TRACKS_CHOICE = 0
    private const val FIRST_TRACK = 0
}
