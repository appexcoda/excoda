@file:OptIn(kotlin.contracts.ExperimentalContracts::class, ExperimentalUnsignedTypes::class)

package app.excoda.ui.reader.alphatab

import alphaTab.model.Score
import alphaTab.rendering.utils.BoundsLookup
import alphaTab.synth.PlaybackRange
import alphaTab.synth.PlayerState
import app.excoda.ui.theme.ReaderChromeTokens
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.Duration.Companion.milliseconds

class AlphaTabSession(
    engineFactory: (AlphaTabEngineEvents) -> AlphaTabEngine,
    private val density: Float,
    private val listener: AlphaTabSessionListener,
) {
    private val engine: AlphaTabEngine by lazy {
        engineFactory(
            AlphaTabEngineEvents(
                onRenderStarted = { onRenderStarted() },
                onRenderFinished = { onRenderFinished() },
                onPostRenderFinished = { onPostRenderFinished() },
                onPageChanged = { page -> onPageCommitted(page) },
                onError = { error ->
                    if (!released) listener.onFailed(ScoreReadFailure.UNSUPPORTED_FORMAT, error)
                },
                onPlayerReady = {
                    if (!released) {
                        isPlayerReady = true
                        listener.onPlayerReady()
                    }
                },
                onPlayerStateChanged = { state -> onPlayerStateChanged(state) },
                onPlayerFinished = { onPlayerFinished() },
                onLayoutHeightChanged = { applySettings() },
            ),
        )
    }

    private var score: Score? = null
    private var staffVisibility = emptyList<StaffVisibility>()
    private var style = AlphaTabStyleSettings()
    private var pendingPage: Int? = null
    private var columns = AlphaTabLayout.PORTRAIT_COLUMNS
    private var loopStartTick = NO_LOOP
    private var released = false
    private var playbackStopped = false

    private val _rendered = MutableStateFlow(false)
    val rendered: StateFlow<Boolean> = _rendered.asStateFlow()

    private val _revealed = MutableStateFlow(false)
    val revealed: StateFlow<Boolean> = _revealed.asStateFlow()

    private val mutableInkFrame = MutableStateFlow<AlphaTabInkFrame?>(null)
    internal val inkFrame: StateFlow<AlphaTabInkFrame?> = mutableInkFrame.asStateFlow()

    private val mutableRenderInProgress = MutableStateFlow(false)
    internal val renderInProgress: StateFlow<Boolean> = mutableRenderInProgress.asStateFlow()

    private val loopRestartLatch = LoopRestartLatch()
    private val loopRestartTimeoutRunnable = Runnable {
        if (loopRestartLatch.isLatched) {
            loopRestartLatch.release()
            resyncPlaying()
        }
    }

    var committedPage: Int = AlphaTabLayout.FIRST_PAGE
        private set

    var pageCount: Int = 1
        private set

    var isPlaying: Boolean = false
        private set

    var isPlayerReady: Boolean = false
        private set

    var isLoopActive: Boolean = false
    private var chromePressActive: Boolean = false
    private var countInActive: Boolean = false

    var measureCount: Int = 0
        private set

    init {
        engine.syncCoreSettings()
    }

    fun attach(
        score: Score,
        style: AlphaTabStyleSettings,
        restorePage: Int?,
        playbackSpeed: Double,
        metronomeActive: Boolean,
        countInActive: Boolean,
        landscape: Boolean,
        staffVisibility: List<StaffVisibility>,
    ) {
        if (released) return
        this.score = score
        this.staffVisibility = staffVisibility
        this.style = style
        this.columns = AlphaTabLayout.columnsFor(landscape)
        pendingPage = restorePage
        engine.setPlaybackSpeed(playbackSpeed)
        this.countInActive = countInActive
        engine.setMetronomeVolume(if (metronomeActive) METRONOME_ON_VOLUME else MUTED_VOLUME)
        engine.setCountInVolume(if (countInActive) COUNT_IN_ON_VOLUME else MUTED_VOLUME)
        endPlayback()
        _rendered.value = false
        _revealed.value = false
        measureCount = score.masterBars.length.toInt()
        listener.onMeasureCountChanged(measureCount)
        applySettings()
    }

    private fun endPlayback() {
        engine.pause()
        engine.playbackRange = null
        loopStartTick = NO_LOOP
        loopRestartLatch.release()
        engine.removeCallbacks(loopRestartTimeoutRunnable)
        setSheetInteraction(enabled = true)
        if (isLoopActive) listener.onLoopChanged(false)
        isLoopActive = false
    }

    fun sync(style: AlphaTabStyleSettings, landscape: Boolean) {
        if (released || score == null) return
        if (this.style == style && columns == AlphaTabLayout.columnsFor(landscape)) return
        this.style = style
        this.columns = AlphaTabLayout.columnsFor(landscape)
        applySettings()
    }

    fun firstPage() = goToPage(AlphaTabLayout.FIRST_PAGE)

    fun lastPage() = goToPage(AlphaTabLayout.lastPageOf(pageCount))

    fun nextPage() = AlphaTabLayout.nextPageOf(committedPage, columns, pageCount)?.let(::goToPage)

    fun previousPage() = AlphaTabLayout.previousPageOf(committedPage, columns)?.let(::goToPage)

    fun goToPage(page: Int) {
        if (released) return
        engine.goToPage(page.coerceIn(AlphaTabLayout.FIRST_PAGE, AlphaTabLayout.lastPageOf(pageCount)))
    }

    fun playPause() {
        if (released || !isPlayerReady) return
        playbackStopped = false
        engine.playPause()
    }

    fun stopPlayback() {
        if (released) return
        playbackStopped = true
        engine.pause()
    }

    fun setPlaybackSpeed(speed: Double) {
        if (released) return
        engine.setPlaybackSpeed(speed)
    }

    fun setMetronome(enabled: Boolean) {
        if (released) return
        engine.setMetronomeVolume(if (enabled) METRONOME_ON_VOLUME else MUTED_VOLUME)
    }

    fun setCountIn(enabled: Boolean) {
        if (released) return
        countInActive = enabled
        engine.setCountInVolume(if (enabled) COUNT_IN_ON_VOLUME else MUTED_VOLUME)
    }

    fun setLoop(startMeasure: Int, endMeasure: Int) {
        if (released) return
        val ticks = loopTicksFor(startMeasure, endMeasure) ?: return
        loopStartTick = ticks.first
        engine.isLooping = false
        engine.playbackRange = PlaybackRange().apply {
            this.startTick = ticks.first
            this.endTick = ticks.second
        }
        engine.tickPosition = ticks.first
        setSheetInteraction(enabled = false)
        isLoopActive = true
        listener.onLoopChanged(true)
    }

    fun clearLoop() {
        if (released) return
        engine.pause()
        engine.playbackRange = null
        loopStartTick = NO_LOOP
        loopRestartLatch.release()
        resyncPlaying()
        engine.removeCallbacks(loopRestartTimeoutRunnable)
        setSheetInteraction(enabled = true)
        isLoopActive = false
        listener.onLoopChanged(false)
    }

    fun beginChromePress() {
        if (released || chromePressActive) return
        chromePressActive = true
        if (!isLoopActive) {
            setSheetInteraction(enabled = false)
        }
    }

    fun endChromePress() {
        if (released || !chromePressActive) return
        chromePressActive = false
        if (!isLoopActive) {
            setSheetInteraction(enabled = true)
        }
    }

    fun release() {
        if (released) return
        released = true
        engine.pause()
        engine.removeCallbacks(loopRestartTimeoutRunnable)
        score = null
    }

    private fun loopTicksFor(startMeasure: Int, endMeasure: Int): Pair<Double, Double>? {
        val bars = score?.masterBars
        val cache = engine.tickCache
        val range = AlphaTabLoopRange.of(startMeasure, endMeasure, bars?.length?.toInt() ?: 0)
        if (bars == null || cache == null || range == null) return null
        val startTick = cache.getMasterBar(bars[range.startIndex]).start
        val endTick = cache.getMasterBar(bars[range.endIndex]).end - 1.0
        return startTick to endTick
    }

    private fun applySettings() {
        val current = score ?: return
        if (engine.measuredHeightPx <= 0) return
        if (pendingPage == null) pendingPage = engine.currentPage
        val plan = AlphaTabDisplayPlan.of(
            style = style,
            landscape = columns > 1,
            measuredHeightPx = engine.measuredHeightPx,
            density = density,
            toolbarStrip = ReaderChromeTokens.TOOLBAR_STRIP,
        )
        AlphaTabSettingsWriter.apply(engine.settings, style, plan)
        engine.commitSettings(engine.settings)
        engine.userScrollingEnabled = false
        AlphaTabStaffVisibility.apply(current, style.staveProfile, staffVisibility)
        engine.renderScore(
            current,
            AlphaTabTrackSelection.indexesFor(style.selectedTrackIndex, current.tracks.length.toInt()),
        )
    }

    private fun onRenderStarted() {
        if (released) return
        mutableRenderInProgress.value = true
        _rendered.value = false
    }

    private fun onRenderFinished() {
        if (released) return
        pageCount = engine.pageCount
        listener.onColumnsChanged(columns)
        listener.onPageCountChanged(pageCount)
        val target = AlphaTabPageTarget.onRender(pageCount, engine.currentPage, pendingPage)
        pendingPage = null
        if (target != null) goToPage(target)
    }

    private fun onPostRenderFinished() {
        if (released) return
        mutableInkFrame.value = AlphaTabInkFrame(engine.boundsLookup, engine.highDpiFactor, engine.displayScale)
        mutableRenderInProgress.value = false
        _rendered.value = true
        _revealed.value = true
    }

    private fun onPageCommitted(page: Int) {
        if (released) return
        committedPage = page
        listener.onPageChanged(page)
    }

    private fun onPlayerStateChanged(state: PlayerState) {
        if (released) return
        val playing = state == PlayerState.Playing
        if (!loopRestartLatch.onPlayerState(playing)) return
        reportPlaying(playing)
    }

    private fun resyncPlaying() {
        if (released) return
        reportPlaying(engine.playerState == PlayerState.Playing)
    }

    private fun reportPlaying(playing: Boolean) {
        if (isPlaying == playing) return
        isPlaying = playing
        listener.onPlayingChanged(isPlaying)
    }

    private fun setSheetInteraction(enabled: Boolean) {
        engine.settings.player.enableSeekToClick = enabled
        engine.settings.player.enablePlaybackRangeSelection = enabled
        engine.settings.player.resetPlaybackRangeOnClick = enabled
    }

    private fun onPlayerFinished() {
        if (released || playbackStopped || loopStartTick == NO_LOOP) return
        loopRestartLatch.arm()
        engine.removeCallbacks(loopRestartTimeoutRunnable)
        engine.postDelayed(loopRestartTimeoutRunnable, LOOP_RESTART_TIMEOUT.inWholeMilliseconds)
        engine.tickPosition = loopStartTick
        if (countInActive) {
            engine.setCountInVolume(MUTED_VOLUME)
        }
        engine.play()
        if (countInActive) {
            engine.setCountInVolume(COUNT_IN_ON_VOLUME)
        }
    }

    private companion object {
        val LOOP_RESTART_TIMEOUT = 1_500.milliseconds
        const val NO_LOOP = -1.0
        const val METRONOME_ON_VOLUME = 1.0
        const val COUNT_IN_ON_VOLUME = 1.0
        const val MUTED_VOLUME = 0.0
    }
}

internal data class AlphaTabInkFrame(val boundsLookup: BoundsLookup?, val highDpiFactor: Float, val displayScale: Float)

interface AlphaTabSessionListener {
    fun onPageChanged(page: Int)

    fun onPageCountChanged(count: Int)

    fun onColumnsChanged(columns: Int)

    fun onPlayingChanged(playing: Boolean)

    fun onLoopChanged(looping: Boolean)

    fun onPlayerReady()

    fun onMeasureCountChanged(measures: Int)

    fun onFailed(reason: ScoreReadFailure, cause: Throwable)
}
