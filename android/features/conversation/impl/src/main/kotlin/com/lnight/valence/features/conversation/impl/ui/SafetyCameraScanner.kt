package com.lnight.valence.features.conversation.impl.ui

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
@Suppress("LongMethod")
internal fun SafetyCameraScanner(
    torchEnabled: Boolean,
    onTorchAvailabilityChanged: (Boolean) -> Unit,
    onQrCodeDetected: (String) -> Unit,
    onUnavailable: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView =
        remember(context) {
            PreviewView(context).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
            }
        }
    var camera by remember { mutableStateOf<Camera?>(null) }
    AndroidView(factory = { previewView }, modifier = modifier)
    DisposableEffect(context, lifecycleOwner, previewView) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val analysisExecutor = Executors.newSingleThreadExecutor()
        var active = true
        var boundProvider: ProcessCameraProvider? = null
        var boundPreview: Preview? = null
        var boundAnalysis: ImageAnalysis? = null
        val currentQrCodeDetected = onQrCodeDetected
        cameraProviderFuture.addListener(
            {
                if (active) {
                    try {
                        val provider = cameraProviderFuture.get()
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
                                .apply {
                                    setAnalyzer(
                                        analysisExecutor,
                                        SafetyQrCodeAnalyzer(currentQrCodeDetected),
                                    )
                                }
                        val boundCamera =
                            provider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                analysis,
                            )
                        boundProvider = provider
                        boundPreview = preview
                        boundAnalysis = analysis
                        camera = boundCamera
                        onTorchAvailabilityChanged(boundCamera.cameraInfo.hasFlashUnit())
                    } catch (_: Exception) {
                        onUnavailable()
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
            camera = null
            analysisExecutor.shutdown()
        }
    }
    LaunchedEffect(torchEnabled, camera) {
        camera?.cameraControl?.enableTorch(torchEnabled)
    }
}
