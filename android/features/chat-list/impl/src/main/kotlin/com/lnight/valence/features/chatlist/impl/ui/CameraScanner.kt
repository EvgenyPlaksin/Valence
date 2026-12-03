package com.lnight.valence.features.chatlist.impl.ui

import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.concurrent.Executors

@Composable
internal fun CameraScanner(
    torchEnabled: Boolean,
    onTorchAvailabilityChanged: (Boolean) -> Unit,
    onQrCodeDetected: (String) -> Unit,
    onUnavailable: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember(context) { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    var camera by remember { mutableStateOf<Camera?>(null) }

    AndroidView(
        factory = { previewView },
        modifier = modifier,
    )

    BindCameraPreview(
        context = context,
        lifecycleOwner = lifecycleOwner,
        previewView = previewView,
        onQrCodeDetected = onQrCodeDetected,
        onUnavailable = onUnavailable,
        onTorchAvailabilityChanged = onTorchAvailabilityChanged,
        onCameraChanged = { camera = it },
    )

    LaunchedEffect(torchEnabled, camera) {
        camera?.cameraControl?.enableTorch(torchEnabled)
    }
}

@Composable
private fun BindCameraPreview(
    context: android.content.Context,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    previewView: PreviewView,
    onQrCodeDetected: (String) -> Unit,
    onUnavailable: () -> Unit,
    onTorchAvailabilityChanged: (Boolean) -> Unit,
    onCameraChanged: (Camera?) -> Unit,
) {
    val currentQrCodeDetected = rememberUpdatedState(onQrCodeDetected)
    val currentUnavailable = rememberUpdatedState(onUnavailable)
    val currentTorchAvailabilityChanged = rememberUpdatedState(onTorchAvailabilityChanged)
    DisposableEffect(context, lifecycleOwner, previewView) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val analysisExecutor = Executors.newSingleThreadExecutor()
        var active = true
        var boundProvider: ProcessCameraProvider? = null
        var boundPreview: Preview? = null
        var boundAnalysis: ImageAnalysis? = null
        cameraProviderFuture.addListener(
            {
                if (active) {
                    try {
                        val provider = cameraProviderFuture.get()
                        val binding =
                            bindCamera(
                                provider,
                                lifecycleOwner,
                                previewView,
                                analysisExecutor,
                                currentQrCodeDetected.value,
                            )
                        boundProvider = binding.provider
                        boundPreview = binding.preview
                        boundAnalysis = binding.analysis
                        onCameraChanged(binding.camera)
                        currentTorchAvailabilityChanged.value(binding.camera.cameraInfo.hasFlashUnit())
                    } catch (_: Exception) {
                        currentUnavailable.value()
                    }
                }
            },
            ContextCompat.getMainExecutor(context),
        )
        onDispose {
            active = false
            boundAnalysis?.clearAnalyzer()
            if (boundPreview != null && boundAnalysis != null) {
                boundProvider?.unbind(boundPreview, boundAnalysis)
            }
            onCameraChanged(null)
            analysisExecutor.shutdown()
        }
    }
}

private data class CameraBinding(
    val provider: ProcessCameraProvider,
    val preview: Preview,
    val analysis: ImageAnalysis,
    val camera: Camera,
)

private fun bindCamera(
    provider: ProcessCameraProvider,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    previewView: PreviewView,
    analysisExecutor: java.util.concurrent.Executor,
    onQrCodeDetected: (String) -> Unit,
): CameraBinding {
    val preview =
        Preview
            .Builder()
            .build()
            .apply { setSurfaceProvider(previewView.surfaceProvider) }
    val analysis =
        ImageAnalysis
            .Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
            .apply { setAnalyzer(analysisExecutor, QrCodeAnalyzer(onQrCodeDetected)) }
    val camera =
        provider.bindToLifecycle(
            lifecycleOwner,
            CameraSelector.DEFAULT_BACK_CAMERA,
            preview,
            analysis,
        )
    return CameraBinding(provider, preview, analysis, camera)
}
