@file:OptIn(kotlin.contracts.ExperimentalContracts::class, ExperimentalUnsignedTypes::class)

package app.excoda.ui.reader.alphatab

import alphaTab.LayoutMode
import alphaTab.NotationElement
import alphaTab.Settings
import alphaTab.collections.DoubleList
import alphaTab.model.Color

object AlphaTabSettingsWriter {
    fun apply(settings: Settings, style: AlphaTabStyleSettings, plan: AlphaTabDisplayPlan) {
        settings.display.layoutMode = LayoutMode.Paginated
        settings.display.columns = plan.columns.toDouble()
        settings.display.pageHeight = plan.pageHeight
        settings.display.reservedPageBottomHeight = plan.reservedPageBottomHeight
        settings.display.scale = plan.scale
        settings.display.stretchForce = plan.stretchForce
        settings.display.barsPerRow = plan.barsPerRow
        settings.display.firstSystemPaddingTop = plan.firstSystemPaddingTop
        settings.display.systemPaddingTop = plan.systemPaddingTop
        settings.display.systemPaddingBottom = plan.systemPaddingBottom
        settings.display.padding = DoubleList().apply { plan.padding.forEach { push(it.toDouble()) } }
        settings.display.resources.secondaryGlyphColor = Color(0.0, 0.0, 0.0, plan.secondaryGlyphAlpha)
        settings.notation.rhythmMode = style.tabRhythmMode.toTabRhythmMode()
        settings.notation.elements.apply {
            set(NotationElement.GuitarTuning, style.showTuning)
            set(NotationElement.EffectTempo, style.showTempo)
            set(NotationElement.ChordDiagrams, style.showChordDiagrams)
            set(NotationElement.EffectChordNames, style.showChordNames)
            set(NotationElement.EffectDynamics, style.showDynamics)
            set(NotationElement.EffectLyrics, style.showLyrics)
            set(NotationElement.EffectText, style.showText)
            set(NotationElement.EffectPickStroke, style.showPickStroke)
            set(NotationElement.EffectLetRing, style.showBeatBarre)
            set(NotationElement.EffectBeatBarre, style.showBeatBarre)
            set(NotationElement.TrackNames, false)
        }
    }
}
