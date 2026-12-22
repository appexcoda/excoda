package app.excoda.ui.reader.alphatab

import alphaTab.TabRhythmMode

enum class AlphaTabTabRhythmMode {
    AUTOMATIC,
    SHOW_WITH_BARS,
    SHOW_WITH_BEAMS,
    HIDDEN,
    ;

    fun toTabRhythmMode(): TabRhythmMode = when (this) {
        AUTOMATIC -> TabRhythmMode.Automatic
        SHOW_WITH_BARS -> TabRhythmMode.ShowWithBars
        SHOW_WITH_BEAMS -> TabRhythmMode.ShowWithBeams
        HIDDEN -> TabRhythmMode.Hidden
    }
}
