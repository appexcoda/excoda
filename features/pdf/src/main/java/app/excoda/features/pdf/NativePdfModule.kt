package app.excoda.features.pdf

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import app.excoda.core.fab.FabMenuHost
import app.excoda.core.facegestures.FaceGestureController
import app.excoda.core.facegestures.FaceGestureHost
import app.excoda.core.launcher.api.FileModule
import app.excoda.core.launcher.api.FileModuleDescriptor
import app.excoda.core.launcher.api.FileModuleRegistry
import app.excoda.core.logging.LxLog
import app.excoda.core.reader.AutoEnableGesturesEffect
import app.excoda.core.settings.GlobalSettingsRepository
import app.excoda.core.settings.SettingsContributor
import app.excoda.core.settings.SettingsRepository
import kotlinx.coroutines.launch

object NativePdfModule : FileModule {
    override val descriptor: FileModuleDescriptor = object : FileModuleDescriptor {
        override val supportedExtensions: Set<String> = setOf("pdf")
        override val displayName: String = "Native PDF"
        override val supportsFaceGestures: Boolean = true
    }

    private lateinit var globalSettingsRepository: GlobalSettingsRepository
    private lateinit var settingsRepository: SettingsRepository

    fun initialize(
        globalSettings: GlobalSettingsRepository,
        settings: SettingsRepository
    ) {
        globalSettingsRepository = globalSettings
        settingsRepository = settings
    }

    init {
        FileModuleRegistry.register(this)
    }

    @Composable
    override fun Content(
        fileUri: String,
        faceGestureHost: FaceGestureHost,
        faceGestureController: FaceGestureController,
        fabMenuHost: FabMenuHost,
        onShowSnackbar: (String, Boolean) -> Unit,
        onSwitchFile: (Uri) -> Unit,
        onRegisterSaveCallback: (suspend () -> Boolean) -> Unit,
        onShowSettings: () -> Unit,
    ) {
        val context = LocalContext.current
        val viewModel: PdfReaderViewModel = hiltViewModel()

        if (viewModel.needsResetForFile(fileUri)) {
            viewModel.resetTransientAnnotationStates()
        }

        val autoEnableGestures by globalSettingsRepository.autoEnableGestures
            .collectAsState(initial = false)
        val gestureConsentGiven by globalSettingsRepository.gestureConsentGiven
            .collectAsState(initial = false)

        DisposableEffect(fileUri) {
            onDispose {
                LxLog.i("NativePdfModule", "Disposing PDF session for $fileUri")
                viewModel.clearCurrentUri()
            }
        }

        LaunchedEffect(fileUri) {
            viewModel.loadDocument(context, fileUri.toUri(), settingsRepository)
        }

        AutoEnableGesturesEffect(
            faceGestureController = faceGestureController,
            autoEnableGestures = autoEnableGestures,
            gestureConsentGiven = gestureConsentGiven,
            fileUri = fileUri,
            isDocumentReady = viewModel.isInitialised,
            tag = "PdfReader"
        )

        Box(modifier = Modifier.fillMaxSize()) {
            val scope = rememberCoroutineScope()
            PdfReader(
                viewModel = viewModel,
                faceGestureHost = faceGestureHost,
                faceGestureController = faceGestureController,
                gestureConsentGiven = gestureConsentGiven,
                onSetGestureConsent = { given ->
                    scope.launch {
                        globalSettingsRepository.setGestureConsentGiven(given)
                    }
                },
                onPageChange = { _ -> },
                onShowSnackbar = onShowSnackbar
            )
        }
    }

    override fun settingsContributors(): List<SettingsContributor> = emptyList()
}
