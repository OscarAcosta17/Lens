package com.oscar.lens.ui.camera

import android.graphics.Bitmap
import android.graphics.Matrix
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FlashAuto
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.GridOff
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import com.oscar.lens.domain.model.CaptureMode
import com.oscar.lens.domain.model.QuadPoints
import com.oscar.lens.ui.permissions.CameraPermissionGate
import com.oscar.lens.ui.theme.LensColors
import kotlinx.coroutines.delay
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@Composable
fun CameraScreen(
    viewModel: CameraViewModel,
    onClose: () -> Unit,
    onProceedToEditor: () -> Unit,
) {
    val context = LocalContext.current
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importFromUris(context.contentResolver, uris) { count ->
                if (count > 0) {
                    onProceedToEditor()
                }
            }
        }
    }

    CameraPermissionGate(
        onImportPhotos = {
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
        },
        onNavigateBack = onClose,
    ) {
        CameraCaptureContent(
            viewModel = viewModel,
            onClose = onClose,
            onOpenPhotoPicker = {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
            },
            onProceedToEditor = onProceedToEditor,
        )
    }
}

@Composable
private fun CameraCaptureContent(
    viewModel: CameraViewModel,
    onClose: () -> Unit,
    onOpenPhotoPicker: () -> Unit,
    onProceedToEditor: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsState()
    val batch by viewModel.batch.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var focusTapOffset by remember { mutableStateOf<Offset?>(null) }
    var showExposureControls by remember { mutableStateOf(false) }

    fun triggerPhotoCapture() {
        if (uiState.isCapturing) return
        val capture = imageCapture ?: return
        val dest = viewModel.createCaptureDestination()
        viewModel.setCapturing(true)
        val outputOptions = ImageCapture.OutputFileOptions.Builder(dest).build()
        capture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    viewModel.onPhotoCaptured(dest)
                }

                override fun onError(exception: ImageCaptureException) {
                    dest.delete()
                    viewModel.onCaptureFailed("Error al capturar: ${exception.message}")
                }
            },
        )
    }

    LaunchedEffect(uiState.autoCaptureTriggerToken) {
        if (uiState.autoCaptureTriggerToken > 0L) {
            triggerPhotoCapture()
        }
    }

    LaunchedEffect(uiState.errorMessage) {
        val msg = uiState.errorMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearError()
    }

    LaunchedEffect(focusTapOffset) {
        if (focusTapOffset != null) {
            delay(1100L)
            focusTapOffset = null
        }
    }

    LaunchedEffect(uiState.flashMode, camera) {
        val cam = camera ?: return@LaunchedEffect
        val capture = imageCapture ?: return@LaunchedEffect
        when (uiState.flashMode) {
            FlashModeOption.OFF -> {
                cam.cameraControl.enableTorch(false)
                capture.flashMode = ImageCapture.FLASH_MODE_OFF
            }
            FlashModeOption.AUTO -> {
                cam.cameraControl.enableTorch(false)
                capture.flashMode = ImageCapture.FLASH_MODE_AUTO
            }
            FlashModeOption.ON -> {
                cam.cameraControl.enableTorch(false)
                capture.flashMode = ImageCapture.FLASH_MODE_ON
            }
            FlashModeOption.TORCH -> {
                capture.flashMode = ImageCapture.FLASH_MODE_OFF
                cam.cameraControl.enableTorch(true)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            analysisExecutor.shutdown()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LensColors.CameraSurface),
    ) {
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(camera, previewView) {
                        detectTapGestures { offset ->
                            val pv = previewView ?: return@detectTapGestures
                            val cam = camera ?: return@detectTapGestures
                            focusTapOffset = offset
                            val point = pv.meteringPointFactory.createPoint(offset.x, offset.y)
                            val action = FocusMeteringAction.Builder(
                                point,
                                FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE,
                            )
                                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                .build()
                            cam.cameraControl.startFocusAndMetering(action)
                        }
                    },
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        previewView = this

                        val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                        cameraProviderFuture.addListener({
                            val provider = cameraProviderFuture.get()
                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = surfaceProvider
                            }
                            val capture = ImageCapture.Builder()
                                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                                .build()

                            var lastAnalysisMs = 0L
                            val analysis = ImageAnalysis.Builder()
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()
                                .also { imageAnalysis ->
                                    imageAnalysis.setAnalyzer(analysisExecutor) { proxy ->
                                        val now = System.currentTimeMillis()
                                        if (now - lastAnalysisMs >= 160L) {
                                            lastAnalysisMs = now
                                            val bmp = proxy.toRotatedDownscaledBitmap(maxEdge = 480)
                                            if (bmp != null) {
                                                try {
                                                    viewModel.onLiveFrameAnalyzed(bmp)
                                                } finally {
                                                    if (!bmp.isRecycled) bmp.recycle()
                                                }
                                            }
                                        }
                                        proxy.close()
                                    }
                                }

                            try {
                                provider.unbindAll()
                                val bound = provider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    capture,
                                    analysis,
                                )
                                camera = bound
                                imageCapture = capture

                                val expState = bound.cameraInfo.exposureState
                                if (expState.isExposureCompensationSupported) {
                                    val range = expState.exposureCompensationRange
                                    viewModel.updateExposureRange(
                                        range.lower..range.upper,
                                        expState.exposureCompensationIndex,
                                    )
                                }
                            } catch (e: Exception) {
                                viewModel.onCaptureFailed("No se pudo iniciar la cámara: ${e.message}")
                            }
                        }, ContextCompat.getMainExecutor(ctx))
                    }
                },
            )

            CameraOverlayCanvas(
                liveQuad = uiState.liveQuad,
                showGrid = uiState.showGrid,
                captureMode = uiState.captureMode,
                focusOffset = focusTapOffset,
            )

            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(LensColors.CameraControlsScrim)
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Cerrar cámara",
                        tint = Color.White,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = viewModel::cycleFlashMode) {
                        val icon = when (uiState.flashMode) {
                            FlashModeOption.OFF -> Icons.Outlined.FlashOff
                            FlashModeOption.AUTO -> Icons.Outlined.FlashAuto
                            FlashModeOption.ON -> Icons.Outlined.FlashOn
                            FlashModeOption.TORCH -> Icons.Outlined.FlashlightOn
                        }
                        Icon(
                            imageVector = icon,
                            contentDescription = "Flash: ${uiState.flashMode.label}",
                            tint = if (uiState.flashMode == FlashModeOption.TORCH) {
                                LensColors.FocusRing
                            } else {
                                Color.White
                            },
                        )
                    }

                    IconButton(onClick = viewModel::toggleGrid) {
                        Icon(
                            imageVector = if (uiState.showGrid) Icons.Outlined.GridOn else Icons.Outlined.GridOff,
                            contentDescription = "Cuadrícula de composición",
                            tint = if (uiState.showGrid) Color.White else Color.White.copy(alpha = 0.55f),
                        )
                    }

                    IconButton(onClick = viewModel::toggleAutoDetect) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = "Detección automática de bordes",
                            tint = if (uiState.autoDetectEnabled) LensColors.QuadLiveStroke else Color.White.copy(alpha = 0.55f),
                        )
                    }

                    IconButton(onClick = viewModel::toggleAutoCapture) {
                        Icon(
                            imageVector = Icons.Outlined.Timer,
                            contentDescription = if (uiState.autoCaptureEnabled) {
                                "Autocaptura activada"
                            } else {
                                "Autocaptura desactivada"
                            },
                            tint = if (uiState.autoCaptureEnabled) LensColors.QuadLiveStroke else Color.White.copy(alpha = 0.55f),
                        )
                    }

                    if (uiState.exposureRange.first < uiState.exposureRange.last) {
                        IconButton(onClick = { showExposureControls = !showExposureControls }) {
                            Icon(
                                imageVector = Icons.Outlined.WbSunny,
                                contentDescription = "Ajustar exposición",
                                tint = if (showExposureControls) LensColors.FocusRing else Color.White,
                            )
                        }
                    }
                }
            }

            // Bottom controls
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(LensColors.CameraControlsScrim)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AnimatedVisibility(
                    visible = showExposureControls && uiState.exposureRange.first < uiState.exposureRange.last,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "EV ${uiState.exposureIndex}",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.width(48.dp),
                        )
                        Slider(
                            value = uiState.exposureIndex.toFloat(),
                            onValueChange = { raw ->
                                val idx = raw.toInt()
                                viewModel.setExposureIndex(idx)
                                camera?.cameraControl?.setExposureCompensationIndex(idx)
                            },
                            valueRange = uiState.exposureRange.first.toFloat()..uiState.exposureRange.last.toFloat(),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                AnimatedVisibility(
                    visible = uiState.autoCaptureEnabled && uiState.autoCaptureProgress > 0.08f,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.padding(bottom = 8.dp),
                    ) {
                        Text(
                            text = "Mantén firme… autocaptura",
                            color = LensColors.QuadLiveStroke,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        )
                    }
                }

                // Lens capture mode selector
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                ) {
                    CaptureMode.entries.forEach { mode ->
                        FilterChip(
                            selected = uiState.captureMode == mode,
                            onClick = { viewModel.selectMode(mode) },
                            label = { Text(mode.displayName) },
                            colors = FilterChipDefaults.filterChipColors(
                                labelColor = Color.White.copy(alpha = 0.8f),
                                selectedLabelColor = Color.Black,
                                selectedContainerColor = Color.White,
                            ),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Shutter row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onOpenPhotoPicker,
                        modifier = Modifier.size(52.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PhotoLibrary,
                            contentDescription = "Importar desde fotos",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp),
                        )
                    }

                    // Shutter button with optional auto-capture stability ring
                    Box(
                        modifier = Modifier.size(84.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (uiState.autoCaptureEnabled && uiState.autoCaptureProgress > 0.02f) {
                            CircularProgressIndicator(
                                progress = { uiState.autoCaptureProgress },
                                modifier = Modifier.fillMaxSize(),
                                color = LensColors.QuadLiveStroke,
                                strokeWidth = 3.dp,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .border(4.dp, Color.White, CircleShape)
                                .padding(6.dp)
                                .clip(CircleShape)
                                .background(if (uiState.isCapturing) Color.Gray else Color.White)
                                .clickable(enabled = !uiState.isCapturing) {
                                    triggerPhotoCapture()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (uiState.isCapturing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(26.dp),
                                    color = Color.Black,
                                    strokeWidth = 2.5.dp,
                                )
                            }
                        }
                    }

                    // Batch review button
                    if (batch.captures.isNotEmpty()) {
                        val lastThumb = batch.captures.last().originalPath
                        Button(
                            onClick = onProceedToEditor,
                            shape = RoundedCornerShape(24.dp),
                        ) {
                            BadgedBox(
                                badge = {
                                    Badge { Text("${batch.captures.size}") }
                                },
                            ) {
                                AsyncImage(
                                    model = File(lastThumb),
                                    contentDescription = "Última captura",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(6.dp)),
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                                contentDescription = "Revisar lote",
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(52.dp))
                    }
                }
            }

            if (uiState.isImporting) {
                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = Color.White)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("Importando imágenes…", color = Color.White)
                        }
                    }
                }
            }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding(),
        )
    }
}

@Composable
private fun CameraOverlayCanvas(
    liveQuad: QuadPoints?,
    showGrid: Boolean,
    captureMode: CaptureMode,
    focusOffset: Offset?,
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        if (showGrid) {
            val gridColor = Color.White.copy(alpha = 0.22f)
            drawLine(gridColor, Offset(w / 3f, 0f), Offset(w / 3f, h), strokeWidth = 1.dp.toPx())
            drawLine(gridColor, Offset(2f * w / 3f, 0f), Offset(2f * w / 3f, h), strokeWidth = 1.dp.toPx())
            drawLine(gridColor, Offset(0f, h / 3f), Offset(w, h / 3f), strokeWidth = 1.dp.toPx())
            drawLine(gridColor, Offset(0f, 2f * h / 3f), Offset(w, 2f * h / 3f), strokeWidth = 1.dp.toPx())
        }

        if (captureMode == CaptureMode.ID_CARD) {
            val cardW = w * 0.82f
            val cardH = cardW / 1.586f
            val left = (w - cardW) / 2f
            val top = (h - cardH) / 2f
            drawRect(
                color = Color.White.copy(alpha = 0.45f),
                topLeft = Offset(left, top),
                size = androidx.compose.ui.geometry.Size(cardW, cardH),
                style = Stroke(width = 2.dp.toPx()),
            )
        }

        if (captureMode == CaptureMode.BOOK) {
            val spreadW = w * 0.90f
            val spreadH = h * 0.56f
            val left = (w - spreadW) / 2f
            val top = (h - spreadH) / 2f
            drawRect(
                color = Color.White.copy(alpha = 0.35f),
                topLeft = Offset(left, top),
                size = androidx.compose.ui.geometry.Size(spreadW, spreadH),
                style = Stroke(width = 1.5.dp.toPx()),
            )
            drawLine(
                color = LensColors.QuadLiveStroke.copy(alpha = 0.8f),
                start = Offset(w / 2f, top),
                end = Offset(w / 2f, top + spreadH),
                strokeWidth = 2.dp.toPx(),
            )
        }

        if (liveQuad != null) {
            val tl = Offset(liveQuad.topLeft.x * w, liveQuad.topLeft.y * h)
            val tr = Offset(liveQuad.topRight.x * w, liveQuad.topRight.y * h)
            val br = Offset(liveQuad.bottomRight.x * w, liveQuad.bottomRight.y * h)
            val bl = Offset(liveQuad.bottomLeft.x * w, liveQuad.bottomLeft.y * h)

            val path = Path().apply {
                moveTo(tl.x, tl.y)
                lineTo(tr.x, tr.y)
                lineTo(br.x, br.y)
                lineTo(bl.x, bl.y)
                close()
            }
            drawPath(path, color = LensColors.QuadLiveFill)
            drawPath(path, color = LensColors.QuadLiveStroke, style = Stroke(width = 2.5.dp.toPx()))
        }

        if (focusOffset != null) {
            drawCircle(
                color = LensColors.FocusRing,
                radius = 30.dp.toPx(),
                center = focusOffset,
                style = Stroke(width = 2.dp.toPx()),
            )
        }
    }
}

private fun ImageProxy.toRotatedDownscaledBitmap(maxEdge: Int): Bitmap? {
    return try {
        val raw = toBitmap()
        val rotation = imageInfo.rotationDegrees
        val longEdge = maxOf(raw.width, raw.height).coerceAtLeast(1)
        val scale = minOf(1f, maxEdge.toFloat() / longEdge.toFloat())
        val matrix = Matrix().apply {
            if (rotation != 0) postRotate(rotation.toFloat())
            if (scale < 1f) postScale(scale, scale)
        }
        if (matrix.isIdentity) {
            raw
        } else {
            val out = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
            if (out !== raw) raw.recycle()
            out
        }
    } catch (_: Throwable) {
        null
    }
}
