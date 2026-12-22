package app.excoda.ui.registra

import android.content.Context
import android.net.Uri
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.excoda.R
import app.excoda.data.registra.registraMimeType
import app.excoda.ui.CertificateAcceptanceDialog
import app.excoda.ui.LocalNetworkPermissionPanel
import app.excoda.ui.PendingSnackbarEffect
import app.excoda.ui.PermissionState
import app.excoda.ui.SnackbarHostWithClose
import app.excoda.ui.openAppSettings
import app.excoda.ui.rememberLocalNetworkPermissionState
import kotlinx.coroutines.flow.Flow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegistraScreen(
    onClose: () -> Unit,
    onOpenDocument: (String, String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RegistraViewModel = hiltViewModel(),
    permissionOverride: PermissionState? = null,
) {
    val state = viewModel.uiState.collectAsStateWithLifecycle().value
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val permission = permissionOverride ?: rememberLocalNetworkPermissionState()

    val downloader = rememberLauncherForActivityResult(
        contract = CreateCustomDocument(),
    ) { uri -> if (uri != null) viewModel.download(uri) }

    PendingSnackbarEffect(
        queue = viewModel.snackbars,
        snackbarHostState = snackbarHostState,
        onShown = { viewModel.onSnackbarShown() },
    ) { event -> eventText(context, event) }

    CollectEvents(viewModel.events, onOpenDocument)

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHostWithClose(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.registra_title)) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.settings_back_cd),
                        )
                    }
                },
            )
        },
    ) { padding ->
        if (permission.granted) {
            RegistraTabs(state, viewModel, Modifier.padding(padding).fillMaxSize())
        } else {
            LocalNetworkPermissionPanel(
                phase = permission.phase,
                rationaleRes = R.string.registra_local_network_rationale,
                onRequest = permission.request,
                onOpenSettings = { context.openAppSettings() },
                modifier = Modifier.padding(padding).fillMaxSize(),
            )
        }
    }

    RegistraDialogs(state, viewModel, downloader)

    state.certificate?.let { info ->
        CertificateAcceptanceDialog(
            info = info,
            onAccept = viewModel::onCertificateAccepted,
            onReject = viewModel::onCertificateRejected,
        )
    }
}

@Composable
private fun RegistraTabs(state: RegistraUiState, viewModel: RegistraViewModel, modifier: Modifier = Modifier) {
    val listState = rememberLazyListState()
    var scrolledFor by rememberSaveable { mutableIntStateOf(-1) }
    LaunchedEffect(state.resultsGeneration) {
        if (state.results.isNotEmpty() && state.resultsGeneration != scrolledFor) {
            listState.scrollToItem(0)
            scrolledFor = state.resultsGeneration
        }
    }
    Column(modifier) {
        PrimaryTabRow(selectedTabIndex = state.tab.ordinal) {
            Tab(
                selected = state.tab == RegistraTab.SEARCH,
                onClick = { viewModel.setTab(RegistraTab.SEARCH) },
                text = { Text(stringResource(R.string.registra_search_tab)) },
            )
            Tab(
                selected = state.tab == RegistraTab.UPLOAD,
                onClick = { viewModel.setTab(RegistraTab.UPLOAD) },
                text = { Text(stringResource(R.string.registra_upload_tab)) },
            )
        }
        when (state.tab) {
            RegistraTab.SEARCH -> RegistraSearchTab(state, viewModel, listState, Modifier.weight(1f))
            RegistraTab.UPLOAD -> RegistraUploadTab(state, viewModel, Modifier.weight(1f))
        }
    }
}

@Composable
private fun RegistraDialogs(
    state: RegistraUiState,
    viewModel: RegistraViewModel,
    downloader: ManagedActivityResultLauncher<Pair<String, String>, Uri?>,
) {
    state.actionTarget?.let { target ->
        ResultActionsDialog(
            fileName = target.fileName,
            isDownloading = state.isDownloading,
            isPreviewing = state.isPreviewing,
            onPreview = viewModel::preview,
            onDownload = {
                viewModel.armDownload(target)
                downloader.launch(target.fileName to registraMimeType(target.fileName))
            },
            onClose = viewModel::dismissResultActions,
        )
    }

    state.overwrite?.let { overwrite ->
        OverwriteDialog(
            existingFileName = overwrite.existingFileName,
            isBusy = state.isUploading || state.isDownloading,
            onConfirm = viewModel::confirmOverwrite,
            onDismiss = viewModel::dismissOverwrite,
        )
    }
}

@Composable
internal fun CollectEvents(events: Flow<RegistraEvent>, onOpenDocument: (String, String) -> Unit) {
    LaunchedEffect(events) {
        events.collect { event ->
            when (event) {
                is RegistraEvent.OpenDocument -> onOpenDocument(event.uri, event.extension)
            }
        }
    }
}

private fun eventText(context: Context, event: RegistraSnackbar): String = when (event) {
    is RegistraSnackbar.Downloaded -> context.getString(R.string.registra_download_success, event.name)

    is RegistraSnackbar.Uploaded -> context.getString(R.string.registra_upload_success, event.name)

    is RegistraSnackbar.OperationFailed -> failureText(context, event.reason, event.detail)

    is RegistraSnackbar.OverwriteUploadFailed -> context.getString(R.string.registra_overwrite_upload_failed) +
        " " +
        failureText(context, event.reason, event.detail)

    is RegistraSnackbar.OverwriteUploadCancelled ->
        context.getString(R.string.registra_overwrite_upload_cancelled, event.name)
}
