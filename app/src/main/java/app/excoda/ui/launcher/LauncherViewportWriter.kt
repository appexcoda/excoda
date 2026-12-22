package app.excoda.ui.launcher

import app.excoda.data.settings.LauncherStateStore
import app.excoda.data.settings.SequentialWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

class LauncherViewportWriter(
    private val stateStore: LauncherStateStore,
    writeScope: CoroutineScope,
    private val settleScope: CoroutineScope,
) {
    private companion object {
        val SETTLE: Duration = 300.milliseconds
        const val APP_WIDE_TAB = 0L
    }

    private val writes = SequentialWriter(writeScope)
    private val lock = Any()
    private var pendingCard: CardPosition? = null
    private var pendingTabRow: CardPosition? = null
    private var settleJob: Job? = null

    fun onCardPosition(tabId: Long, firstIndex: Int, firstOffset: Int) {
        synchronized(lock) {
            pendingCard = CardPosition(tabId, firstIndex, firstOffset)
        }
        schedule()
    }

    fun onTabRowPosition(firstIndex: Int, firstOffset: Int) {
        synchronized(lock) {
            pendingTabRow = CardPosition(APP_WIDE_TAB, firstIndex, firstOffset)
        }
        schedule()
    }

    fun onCardPositionFinal(tabId: Long, firstIndex: Int, firstOffset: Int) {
        synchronized(lock) {
            pendingCard = CardPosition(tabId, firstIndex, firstOffset)
        }
        flushNow()
    }

    fun onTabRowPositionFinal(firstIndex: Int, firstOffset: Int) {
        synchronized(lock) {
            pendingTabRow = CardPosition(APP_WIDE_TAB, firstIndex, firstOffset)
        }
        flushNow()
    }

    fun flushNow() {
        val card: CardPosition?
        val tabRow: CardPosition?
        synchronized(lock) {
            settleJob?.cancel()
            settleJob = null
            card = pendingCard
            tabRow = pendingTabRow
            pendingCard = null
            pendingTabRow = null
        }
        card?.let(::writeCard)
        tabRow?.let(::writeTabRow)
    }

    fun onTabSelected(tabId: Long?) {
        flushNow()
        writes.enqueue { stateStore.writeSelectedTab(tabId) }
    }

    fun onFileOpened(tabId: Long, scoreId: Long, unfilteredIndex: Int?) {
        flushNow()
        if (unfilteredIndex != null) {
            writes.enqueue { stateStore.writeTabPosition(tabId, unfilteredIndex, 0) }
        }
        writes.enqueue { stateStore.writeLastOpened(tabId, scoreId) }
    }

    private fun schedule() {
        synchronized(lock) {
            settleJob?.cancel()
            settleJob = settleScope.launch {
                delay(SETTLE)
                flushNow()
            }
        }
    }

    private fun writeCard(position: CardPosition) {
        writes.enqueue { stateStore.writeTabPosition(position.tabId, position.firstIndex, position.firstOffset) }
    }

    private fun writeTabRow(position: CardPosition) {
        writes.enqueue { stateStore.writeTabRowPosition(position.firstIndex, position.firstOffset) }
    }
}
