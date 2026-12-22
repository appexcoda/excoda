package app.excoda.ui.settings.registra

import android.content.Context
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.excoda.R
import app.excoda.data.registra.RegistraQrData
import app.excoda.data.registra.decodeRegistraQrData
import app.excoda.ui.CameraFailureObserver
import app.excoda.ui.PermissionPhase
import app.excoda.ui.PermissionState
import app.excoda.ui.openAppSettings
import app.excoda.ui.rememberCameraPermissionState
import com.google.common.util.concurrent.ListenableFuture
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

private object QrScannerLayout {
    const val WIDTH_FRACTION = 0.95f
    const val HEIGHT_FRACTION = 0.8f
    val SURFACE_PADDING = 16.dp
    val FIELD_GAP = 12.dp
    val TONAL_ELEVATION = 6.dp
}

@Composable
fun QrScannerDialog(
    onDismiss: () -> Unit,
    onScanned: (url: String, apiKey: String) -> Unit,
    modifier: Modifier = Modifier,
    cameraFutureOverride: ListenableFuture<ProcessCameraProvider>? = null,
    permissionOverride: PermissionState? = null,
) {
    val context = LocalContext.current
    val permission = permissionOverride ?: rememberCameraPermissionState()
    BasicAlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = modifier
                .fillMaxWidth(QrScannerLayout.WIDTH_FRACTION)
                .fillMaxHeight(QrScannerLayout.HEIGHT_FRACTION),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = QrScannerLayout.TONAL_ELEVATION,
            shadowElevation = QrScannerLayout.TONAL_ELEVATION,
        ) {
            when (permission.phase) {
                PermissionPhase.Granted -> ScannerBody(
                    modifier = Modifier.fillMaxSize(),
                    onScanned = onScanned,
                    cameraFutureOverride = cameraFutureOverride,
                )

                PermissionPhase.Pending -> PermissionPendingBody(
                    modifier = Modifier.fillMaxSize(),
                )

                PermissionPhase.Askable,
                PermissionPhase.SettingsOnly,
                -> PermissionDeniedBody(
                    modifier = Modifier.fillMaxSize(),
                    canAskAgain = permission.phase == PermissionPhase.Askable,
                    onRequest = permission.request,
                    onOpenSettings = { context.openAppSettings() },
                )
            }
        }
    }
}

@Composable
private fun ScannerBody(
    modifier: Modifier = Modifier,
    onScanned: (url: String, apiKey: String) -> Unit,
    cameraFutureOverride: ListenableFuture<ProcessCameraProvider>? = null,
) {
    var invalidQrSeen by remember { mutableStateOf(false) }
    var cameraFailed by remember { mutableStateOf(false) }
    Box(modifier) {
        QrScanner(
            modifier = Modifier.fillMaxSize(),
            onQrScanned = { data -> onScanned(data.url, data.key) },
            onQrInvalid = { invalidQrSeen = true },
            onBindFailed = { cameraFailed = true },
            cameraFutureOverride = cameraFutureOverride,
        )
        if (cameraFailed) {
            Text(
                text = stringResource(R.string.registra_qr_camera_failed),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(QrScannerLayout.SURFACE_PADDING),
            )
        } else if (invalidQrSeen) {
            Text(
                text = stringResource(R.string.registra_qr_unrecognized),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(QrScannerLayout.SURFACE_PADDING),
            )
        }
    }
}

@Composable
private fun PermissionPendingBody(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.registra_qr_permission_rationale),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
private fun PermissionDeniedBody(
    modifier: Modifier = Modifier,
    canAskAgain: Boolean,
    onRequest: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(QrScannerLayout.FIELD_GAP),
        ) {
            Text(
                text = stringResource(R.string.registra_qr_permission_rationale),
                style = MaterialTheme.typography.bodyLarge,
            )
            Button(onClick = if (canAskAgain) onRequest else onOpenSettings) {
                Text(
                    stringResource(
                        if (canAskAgain) {
                            R.string.camera_permission_grant_action
                        } else {
                            R.string.camera_permission_open_settings_action
                        },
                    ),
                )
            }
        }
    }
}

@Composable
private fun QrScanner(
    modifier: Modifier = Modifier,
    onQrScanned: (RegistraQrData) -> Unit,
    onQrInvalid: () -> Unit,
    onBindFailed: () -> Unit,
    cameraFutureOverride: ListenableFuture<ProcessCameraProvider>? = null,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraProviderFuture = remember(cameraFutureOverride) {
        cameraFutureOverride ?: ProcessCameraProvider.getInstance(context)
    }
    val hasScanned = remember { AtomicBoolean(false) }
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val disposed = remember { AtomicBoolean(false) }
    val failureObserver = remember { AtomicReference<CameraFailureObserver?>(null) }
    val currentBindFailed by rememberUpdatedState(onBindFailed)

    DisposableEffect(cameraProviderFuture) {
        cameraProviderFuture.addListener(
            {
                if (!disposed.get()) {
                    cameraProvider = runCatching { cameraProviderFuture.get() }.getOrNull()
                }
            },
            ContextCompat.getMainExecutor(context),
        )
        onDispose {
            disposed.set(true)
            failureObserver.getAndSet(null)?.stop()
            cameraProvider?.unbindAll()
            analysisExecutor.shutdown()
        }
    }

    AndroidView(
        factory = { ctx ->
            val previewView = PreviewView(ctx)
            cameraProviderFuture.addListener(
                bindCamera(
                    context = ctx,
                    providerFuture = cameraProviderFuture,
                    lifecycleOwner = lifecycleOwner,
                    previewView = previewView,
                    executor = analysisExecutor,
                    disposed = disposed,
                    hasScanned = hasScanned,
                    onQrScanned = onQrScanned,
                    onQrInvalid = onQrInvalid,
                    onBindFailed = { currentBindFailed() },
                    onBound = { failureObserver.set(it) },
                ),
                ContextCompat.getMainExecutor(ctx),
            )
            previewView
        },
        modifier = modifier,
    )
}

private fun bindCamera(
    context: Context,
    providerFuture: ListenableFuture<ProcessCameraProvider>,
    lifecycleOwner: LifecycleOwner,
    previewView: PreviewView,
    executor: Executor,
    disposed: AtomicBoolean,
    hasScanned: AtomicBoolean,
    onQrScanned: (RegistraQrData) -> Unit,
    onQrInvalid: () -> Unit,
    onBindFailed: () -> Unit,
    onBound: (CameraFailureObserver) -> Unit,
): Runnable = Runnable {
    val provider = runCatching { providerFuture.get() }.getOrNull()
    if (provider == null) {
        if (!disposed.get()) onBindFailed()
        return@Runnable
    }
    if (disposed.get()) {
        runCatching { provider.unbindAll() }
        return@Runnable
    }
    val preview = Preview.Builder().build().also {
        it.surfaceProvider = previewView.surfaceProvider
    }
    val imageAnalysis = ImageAnalysis.Builder()
        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
        .build()
        .also {
            it.setAnalyzer(
                executor,
                QrFrameAnalyzer(
                    reader = MultiFormatReader(),
                    mainExecutor = ContextCompat.getMainExecutor(context),
                    disposed = disposed,
                    hasScanned = hasScanned,
                    onQrScanned = onQrScanned,
                    onQrInvalid = onQrInvalid,
                ),
            )
        }
    try {
        provider.unbindAll()
        val camera = provider.bindToLifecycle(
            lifecycleOwner,
            CameraSelector.DEFAULT_BACK_CAMERA,
            preview,
            imageAnalysis,
        )
        onBound(
            CameraFailureObserver(camera, lifecycleOwner) {
                runCatching { provider.unbindAll() }
                onBindFailed()
            },
        )
    } catch (expected: Exception) {
        ContextCompat.getMainExecutor(context).execute { onBindFailed() }
    }
}

private class QrFrameAnalyzer(
    private val reader: MultiFormatReader,
    private val mainExecutor: Executor,
    private val disposed: AtomicBoolean,
    private val hasScanned: AtomicBoolean,
    private val onQrScanned: (RegistraQrData) -> Unit,
    private val onQrInvalid: () -> Unit,
) : ImageAnalysis.Analyzer {
    override fun analyze(imageProxy: ImageProxy) {
        if (!hasScanned.get()) {
            val result = imageProxy.processQrCode(reader)
            if (result != null) {
                val data = decodeRegistraQrData(result)
                if (data == null) {
                    mainExecutor.execute {
                        if (!disposed.get()) onQrInvalid()
                    }
                } else if (hasScanned.compareAndSet(false, true) && !disposed.get()) {
                    mainExecutor.execute {
                        if (!disposed.get()) onQrScanned(data)
                    }
                }
            }
        }
        imageProxy.close()
    }
}

private fun ImageProxy.processQrCode(reader: MultiFormatReader): String? {
    val plane = planes[0]
    val buffer = plane.buffer
    val data = ByteArray(buffer.remaining())
    buffer.get(data)
    val source = PlanarYUVLuminanceSource(data, plane.rowStride, height, 0, 0, width, height, false)
    return try {
        reader.decode(BinaryBitmap(HybridBinarizer(source))).text
    } catch (_: Exception) {
        null
    }
}
