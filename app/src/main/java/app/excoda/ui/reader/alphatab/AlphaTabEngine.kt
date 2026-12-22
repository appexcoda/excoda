@file:OptIn(kotlin.contracts.ExperimentalContracts::class, ExperimentalUnsignedTypes::class)

package app.excoda.ui.reader.alphatab

import alphaTab.AlphaTabView
import alphaTab.PlayerMode
import alphaTab.Settings
import alphaTab.collections.DoubleList
import alphaTab.midi.MidiTickLookup
import alphaTab.model.Score
import alphaTab.rendering.utils.BoundsLookup
import alphaTab.synth.PlaybackRange
import alphaTab.synth.PlayerState

class AlphaTabEngineEvents(
    val onRenderStarted: (isPartial: Boolean) -> Unit,
    val onRenderFinished: () -> Unit,
    val onPostRenderFinished: () -> Unit,
    val onPageChanged: (Int) -> Unit,
    val onError: (Throwable) -> Unit,
    val onPlayerReady: () -> Unit,
    val onPlayerStateChanged: (PlayerState) -> Unit,
    val onPlayerFinished: () -> Unit,
    val onLayoutHeightChanged: () -> Unit,
)

interface AlphaTabEngine {
    val settings: Settings

    val measuredHeightPx: Int

    val pageCount: Int

    val currentPage: Int

    val playerState: PlayerState

    val boundsLookup: BoundsLookup?

    val displayScale: Float

    val highDpiFactor: Float

    val tickCache: MidiTickLookup?

    var playbackRange: PlaybackRange?

    var tickPosition: Double

    var isLooping: Boolean

    var userScrollingEnabled: Boolean

    fun syncCoreSettings()

    fun commitSettings(settings: Settings)

    fun goToPage(page: Int)

    fun renderScore(score: Score, trackIndexes: DoubleList)

    fun playPause()

    fun pause()

    fun play()

    fun setPlaybackSpeed(speed: Double)

    fun setMetronomeVolume(volume: Double)

    fun setCountInVolume(volume: Double)

    fun postDelayed(action: Runnable, delayMillis: Long)

    fun removeCallbacks(action: Runnable)
}

internal data class AlphaTabCursorColors(val barCursorFill: Int, val beatCursorFill: Int)

internal class AndroidAlphaTabEngine(
    view: AlphaTabView,
    private val events: AlphaTabEngineEvents,
    cursorColors: AlphaTabCursorColors,
) : AlphaTabEngine {
    private val alphaTabView = view

    override val settings: Settings get() = alphaTabView.settings

    override val measuredHeightPx: Int get() = alphaTabView.measuredHeight

    override val pageCount: Int get() = alphaTabView.pageCount

    override val currentPage: Int get() = alphaTabView.currentPage

    override val playerState: PlayerState get() = alphaTabView.api.playerState

    override val boundsLookup: BoundsLookup? get() = alphaTabView.api.boundsLookup

    override val displayScale: Float
        get() = alphaTabView.settings.display.scale.coerceAtLeast(0.01).toFloat()

    override val highDpiFactor: Float get() = alphaTabView.highDpiFactor.toFloat()

    override val tickCache: MidiTickLookup? get() = alphaTabView.api.tickCache

    override var playbackRange: PlaybackRange?
        get() = alphaTabView.api.playbackRange
        set(value) {
            alphaTabView.api.playbackRange = value
        }

    override var tickPosition: Double
        get() = alphaTabView.api.tickPosition
        set(value) {
            alphaTabView.api.tickPosition = value
        }

    override var isLooping: Boolean
        get() = alphaTabView.api.isLooping
        set(value) {
            alphaTabView.api.isLooping = value
        }

    override var userScrollingEnabled: Boolean
        get() = alphaTabView.isUserScrollingEnabled
        set(value) {
            alphaTabView.isUserScrollingEnabled = value
        }

    init {
        alphaTabView.barCursorFillColor = cursorColors.barCursorFill
        alphaTabView.beatCursorFillColor = cursorColors.beatCursorFill
        alphaTabView.selectionFillColor = cursorColors.barCursorFill
        @Suppress("IgnoredReturnValue")
        alphaTabView.api.renderStarted.on { events.onRenderStarted(it) }
        @Suppress("IgnoredReturnValue")
        alphaTabView.api.renderFinished.on { events.onRenderFinished() }
        @Suppress("IgnoredReturnValue")
        alphaTabView.api.postRenderFinished.on { events.onPostRenderFinished() }
        @Suppress("IgnoredReturnValue")
        alphaTabView.api.pageChanged.on { page -> events.onPageChanged(page.toInt()) }
        @Suppress("IgnoredReturnValue")
        alphaTabView.api.error.on { error -> events.onError(error) }
        @Suppress("IgnoredReturnValue")
        alphaTabView.api.playerReady.on { events.onPlayerReady() }
        @Suppress("IgnoredReturnValue")
        alphaTabView.api.playerStateChanged.on { event -> events.onPlayerStateChanged(event.state) }
        @Suppress("IgnoredReturnValue")
        alphaTabView.api.playerFinished.on { events.onPlayerFinished() }
        alphaTabView.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            val height = bottom - top
            val oldHeight = oldBottom - oldTop
            if (height > 0 && height != oldHeight) {
                events.onLayoutHeightChanged()
            }
        }
    }

    override fun syncCoreSettings() {
        settings.core.enableLazyLoading = true
        settings.player.playerMode = PlayerMode.EnabledSynthesizer
        alphaTabView.syncCoreSettings()
    }

    override fun commitSettings(settings: Settings) {
        alphaTabView.api.settings = settings
        alphaTabView.api.updateSettings()
    }

    override fun goToPage(page: Int) {
        alphaTabView.goToPage(page)
    }

    override fun renderScore(score: Score, trackIndexes: DoubleList) {
        alphaTabView.api.renderScore(score, trackIndexes)
    }

    override fun playPause() {
        alphaTabView.api.playPause()
    }

    override fun pause() {
        alphaTabView.api.pause()
    }

    override fun play() {
        alphaTabView.api.play()
    }

    override fun setPlaybackSpeed(speed: Double) {
        alphaTabView.api.playbackSpeed = speed
    }

    override fun setMetronomeVolume(volume: Double) {
        alphaTabView.api.metronomeVolume = volume
    }

    override fun setCountInVolume(volume: Double) {
        alphaTabView.api.countInVolume = volume
    }

    override fun postDelayed(action: Runnable, delayMillis: Long) {
        alphaTabView.postDelayed(action, delayMillis)
    }

    override fun removeCallbacks(action: Runnable) {
        alphaTabView.removeCallbacks(action)
    }
}
