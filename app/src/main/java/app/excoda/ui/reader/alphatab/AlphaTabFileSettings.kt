package app.excoda.ui.reader.alphatab

import app.excoda.data.settings.BooleanCodec
import app.excoda.data.settings.DoubleCodec
import app.excoda.data.settings.EnumCodec
import app.excoda.data.settings.IntCodec
import app.excoda.data.settings.ReaderFileSetting
import app.excoda.data.settings.ReaderFileValue
import app.excoda.data.settings.SettingCodec
import app.excoda.data.settings.foldSnapshot
import kotlin.math.abs

object AlphaTabFileSettings {
    val keys: List<ReaderFileSetting<AlphaTabStyleSettings, *>> = listOf(
        entry(
            "alphatab.scale",
            DoubleCodec,
            AlphaTabStyleSettings::scale,
        ) { s, v -> s.copy(scale = v) },
        entry(
            "alphatab.stretch",
            DoubleCodec,
            AlphaTabStyleSettings::stretch,
        ) { s, v -> s.copy(stretch = v) },
        entry(
            "alphatab.barsPerRow",
            IntCodec,
            AlphaTabStyleSettings::barsPerRow,
        ) { s, v -> s.copy(barsPerRow = v) },
        entry(
            "alphatab.staveProfile",
            EnumCodec(AlphaTabStaveProfile.entries),
            AlphaTabStyleSettings::staveProfile,
        ) { s, v -> s.copy(staveProfile = v) },
        entry(
            "alphatab.tabRhythmMode",
            EnumCodec(AlphaTabTabRhythmMode.entries),
            AlphaTabStyleSettings::tabRhythmMode,
        ) { s, v -> s.copy(tabRhythmMode = v) },
        entry(
            "alphatab.selectedTrackIndex",
            IntCodec,
            AlphaTabStyleSettings::selectedTrackIndex,
        ) { s, v -> s.copy(selectedTrackIndex = v) },
        entry(
            "alphatab.showTempo",
            BooleanCodec,
            AlphaTabStyleSettings::showTempo,
        ) { s, v -> s.copy(showTempo = v) },
        entry(
            "alphatab.showTuning",
            BooleanCodec,
            AlphaTabStyleSettings::showTuning,
        ) { s, v -> s.copy(showTuning = v) },
        entry(
            "alphatab.showDynamics",
            BooleanCodec,
            AlphaTabStyleSettings::showDynamics,
        ) { s, v -> s.copy(showDynamics = v) },
        entry(
            "alphatab.showLyrics",
            BooleanCodec,
            AlphaTabStyleSettings::showLyrics,
        ) { s, v -> s.copy(showLyrics = v) },
        entry(
            "alphatab.showText",
            BooleanCodec,
            AlphaTabStyleSettings::showText,
        ) { s, v -> s.copy(showText = v) },
        entry(
            "alphatab.showBeatBarre",
            BooleanCodec,
            AlphaTabStyleSettings::showBeatBarre,
        ) { s, v -> s.copy(showBeatBarre = v) },
        entry(
            "alphatab.showPickStroke",
            BooleanCodec,
            AlphaTabStyleSettings::showPickStroke,
        ) { s, v -> s.copy(showPickStroke = v) },
        entry(
            "alphatab.showChordDiagrams",
            BooleanCodec,
            AlphaTabStyleSettings::showChordDiagrams,
        ) { s, v -> s.copy(showChordDiagrams = v) },
        entry(
            "alphatab.showChordNames",
            BooleanCodec,
            AlphaTabStyleSettings::showChordNames,
        ) { s, v -> s.copy(showChordNames = v) },
    )

    fun restore(rows: Map<String, String>): AlphaTabStyleSettings =
        snapped(keys.foldSnapshot(rows, AlphaTabStyleSettings()))

    private fun <T> entry(
        id: String,
        codec: SettingCodec<T>,
        getter: (AlphaTabStyleSettings) -> T,
        setter: (AlphaTabStyleSettings, T) -> AlphaTabStyleSettings,
    ): ReaderFileSetting<AlphaTabStyleSettings, T> = ReaderFileSetting(ReaderFileValue(id, codec), getter, setter)

    private fun snapped(style: AlphaTabStyleSettings): AlphaTabStyleSettings = style.copy(
        scale = snap(style.scale, AlphaTabStyleSettings.SCALE_CHOICES),
        stretch = snap(style.stretch, AlphaTabStyleSettings.STRETCH_CHOICES),
        barsPerRow = snap(style.barsPerRow, AlphaTabStyleSettings.BARS_PER_ROW_CHOICES),
    )

    private fun <T : Number> snap(value: T, choices: List<T>): T =
        choices.minByOrNull { abs(it.toDouble() - value.toDouble()) } ?: value
}
