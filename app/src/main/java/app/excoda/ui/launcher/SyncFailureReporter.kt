package app.excoda.ui.launcher

import app.excoda.data.sync.SyncPhase
import app.excoda.data.sync.SyncRunState
import kotlinx.coroutines.flow.StateFlow

internal class SyncFailureReporter(
    private val syncState: StateFlow<SyncRunState>,
    private val claim: (SyncRunState) -> Boolean,
    private val report: (LauncherSnackbar) -> Unit,
) {
    suspend fun collect() {
        var previous: SyncPhase? = null
        syncState.collect { run ->
            if (previous == SyncPhase.Running && run.phase == SyncPhase.Idle) {
                report(LauncherSnackbar.SyncSucceeded)
            }
            val errorName = run.errorName
            if (errorName != null && claim(run)) {
                report(syncFailureSnackbarOf(errorName))
            }
            previous = run.phase
        }
    }
}
