package app.excoda.ui.reader.alphatab

data class AlphaTabStyleSettings(
    val scale: Double = DEFAULT_SCALE,
    val stretch: Double = DEFAULT_STRETCH,
    val barsPerRow: Int = DEFAULT_BARS_PER_ROW,
    val staveProfile: AlphaTabStaveProfile = AlphaTabStaveProfile.DEFAULT,
    val tabRhythmMode: AlphaTabTabRhythmMode = AlphaTabTabRhythmMode.AUTOMATIC,
    val selectedTrackIndex: Int = FIRST_TRACK,
    val firstSystemPaddingTop: Int = SYSTEM_PADDING,
    val systemPaddingTop: Int = SYSTEM_PADDING,
    val systemPaddingBottom: Int = SYSTEM_PADDING,
    val padding: List<Int> = DEFAULT_PADDING,
    val showTempo: Boolean = true,
    val showTuning: Boolean = true,
    val showDynamics: Boolean = true,
    val showLyrics: Boolean = true,
    val showText: Boolean = true,
    val showBeatBarre: Boolean = true,
    val showPickStroke: Boolean = true,
    val showChordDiagrams: Boolean = true,
    val showChordNames: Boolean = true,
) {
    val isAutomaticBarsPerRow: Boolean get() = barsPerRow == AUTOMATIC_BARS_PER_ROW

    companion object {
        const val AUTOMATIC_BARS_PER_ROW = -1
        const val FIRST_TRACK = 0
        const val DEFAULT_SCALE = 1.0
        const val DEFAULT_STRETCH = 1.0
        const val DEFAULT_BARS_PER_ROW = AUTOMATIC_BARS_PER_ROW
        const val SYSTEM_PADDING = 5
        val DEFAULT_PADDING = listOf(10, 5, 5, 5)
        val SCALE_CHOICES = listOf(0.5, 0.6, 0.7, 0.8, 0.9, 1.0, 1.25, 1.5)
        val STRETCH_CHOICES = SCALE_CHOICES
        val BARS_PER_ROW_CHOICES = buildList {
            add(AUTOMATIC_BARS_PER_ROW)
            addAll(1..5)
        }
    }
}
