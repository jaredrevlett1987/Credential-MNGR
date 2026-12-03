package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.R
import com.example.scanner.CameraXOcrProcessingService
import com.example.scanner.LiveOcrFrameHint
import kotlinx.coroutines.delay
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@Composable
fun CameraCaptureScreen(
    ocrService: CameraXOcrProcessingService,
    onBack: () -> Unit,
    onConfirmForOcr: (Uri, File) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionRequestedOnce by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            hasCameraPermission = granted
            permissionRequestedOnce = true
        }
    )

    // Re-check permission whenever returning from App Settings
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                hasCameraPermission =
                    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                        PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    var capturedFile by remember { mutableStateOf<File?>(null) }
    var capturedUri by remember { mutableStateOf<Uri?>(null) }
    var handedOffToOcr by remember { mutableStateOf(false) }

    // Ensure un-submitted temporary captures are always shredded on exit
    DisposableEffect(Unit) {
        onDispose {
            if (!handedOffToOcr) {
                runCatching { capturedFile?.delete() }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF070D11))
    ) {
        when {
            !hasCameraPermission -> {
                CameraPermissionGate(
                    showSettingsOption = permissionRequestedOnce,
                    onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                    onOpenSettings = {
                        val intent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null)
                        )
                        context.startActivity(intent)
                    },
                    onBack = onBack
                )
            }

            capturedFile != null && capturedUri != null -> {
                CapturedPhotoPreview(
                    photoUri = capturedUri!!,
                    onRetake = {
                        runCatching { capturedFile?.delete() }
                        capturedFile = null
                        capturedUri = null
                    },
                    onConfirmOcr = {
                        val uri = capturedUri
                        val file = capturedFile
                        if (uri != null && file != null) {
                            handedOffToOcr = true
                            onConfirmForOcr(uri, file)
                        }
                    },
                    onBack = {
                        runCatching { capturedFile?.delete() }
                        capturedFile = null
                        capturedUri = null
                        onBack()
                    }
                )
            }

            else -> {
                CameraXDocumentViewfinder(
                    ocrService = ocrService,
                    onBack = onBack,
                    onPhotoCaptured = { file, uri ->
                        capturedFile = file
                        capturedUri = uri
                    }
                )
            }
        }
    }
}

@Composable
private fun CameraXDocumentViewfinder(
    ocrService: CameraXOcrProcessingService,
    onBack: () -> Unit,
    onPhotoCaptured: (File, Uri) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var cameraProviderRef by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }

    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var canSwitchLens by remember { mutableStateOf(false) }
    var hasFlashUnit by remember { mutableStateOf(false) }
    var torchEnabled by remember { mutableStateOf(false) }
    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_AUTO) }

    var isCapturing by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var focusTapOffset by remember { mutableStateOf<Offset?>(null) }
    var liveHint by remember { mutableStateOf(LiveOcrFrameHint()) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { cameraProviderRef?.unbindAll() }
            cameraExecutor.shutdown()
        }
    }

    LaunchedEffect(focusTapOffset) {
        if (focusTapOffset != null) {
            delay(900L)
            focusTapOffset = null
        }
    }

    // Bind CameraX Preview + ImageCapture whenever PreviewView, lensFacing, or lifecycle changes
    LaunchedEffect(previewViewRef, lensFacing, lifecycleOwner) {
        val pv = previewViewRef ?: return@LaunchedEffect
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener(
            {
                runCatching {
                    val cameraProvider = providerFuture.get()
                    cameraProviderRef = cameraProvider

                    val hasBack = cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
                    val hasFront = cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
                    canSwitchLens = hasBack && hasFront

                    val targetSelector = when {
                        lensFacing == CameraSelector.LENS_FACING_BACK && hasBack ->
                            CameraSelector.DEFAULT_BACK_CAMERA
                        lensFacing == CameraSelector.LENS_FACING_FRONT && hasFront ->
                            CameraSelector.DEFAULT_FRONT_CAMERA
                        hasBack -> CameraSelector.DEFAULT_BACK_CAMERA
                        hasFront -> CameraSelector.DEFAULT_FRONT_CAMERA
                        else -> throw IllegalStateException("No camera hardware detected on this device.")
                    }

                    val preview = Preview.Builder()
                        .build()
                        .also { it.surfaceProvider = pv.surfaceProvider }

                    val capture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                        .setFlashMode(flashMode)
                        .build()

                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also { imageAnalysis ->
                            imageAnalysis.setAnalyzer(
                                cameraExecutor,
                                ocrService.createLiveAnalyzer(
                                    isEnabled = { !isCapturing },
                                    onFrameHint = { hint -> liveHint = hint }
                                )
                            )
                        }

                    cameraProvider.unbindAll()
                    val camera = cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        targetSelector,
                        preview,
                        capture,
                        analysis
                    )

                    boundCamera = camera
                    imageCapture = capture
                    hasFlashUnit = camera.cameraInfo.hasFlashUnit()
                    torchEnabled = false
                    cameraError = null
                }.onFailure { err ->
                    cameraError = err.localizedMessage ?: "Unable to initialize camera."
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    // Update flash mode dynamically without rebinding camera
    LaunchedEffect(flashMode, imageCapture) {
        imageCapture?.flashMode = flashMode
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // CameraX PreviewView
        AndroidView(
            factory = { ctx ->
                PreviewView(ctx).apply {
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                }.also { previewViewRef = it }
            },
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(boundCamera, previewViewRef) {
                    detectTapGestures { offset ->
                        val pv = previewViewRef ?: return@detectTapGestures
                        val cam = boundCamera ?: return@detectTapGestures
                        focusTapOffset = offset
                        val meteringPoint = pv.meteringPointFactory.createPoint(offset.x, offset.y)
                        val action = FocusMeteringAction.Builder(meteringPoint)
                            .setAutoCancelDuration(3, TimeUnit.SECONDS)
                            .build()
                        cam.cameraControl.startFocusAndMetering(action)
                    }
                }
        )

        // Document framing reticle overlay
        DocumentReticleOverlay(
            focusPoint = focusTapOffset,
            emeraldAccent = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxSize()
        )

        // Top Translucent Control Bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xD9070D11), Color.Transparent)
                    )
                )
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0x88101920))
                            .testTag("camera_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = Color.White
                        )
                    }

                    Column {
                        Text(
                            text = stringResource(R.string.camera_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        Surface(
                            color = Color(0xCC0D3D2E),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.camera_badge_privacy),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFA7F3D0),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (hasFlashUnit) {
                        IconButton(
                            onClick = {
                                val next = !torchEnabled
                                torchEnabled = next
                                boundCamera?.cameraControl?.enableTorch(next)
                            },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (torchEnabled) MaterialTheme.colorScheme.primary
                                    else Color(0x88101920)
                                )
                                .testTag("camera_torch_button")
                        ) {
                            Icon(
                                imageVector = if (torchEnabled) Icons.Filled.FlashlightOn
                                else Icons.Filled.FlashlightOff,
                                contentDescription = stringResource(R.string.cd_toggle_torch),
                                tint = if (torchEnabled) MaterialTheme.colorScheme.onPrimary
                                else Color.White
                            )
                        }

                        IconButton(
                            onClick = {
                                flashMode = when (flashMode) {
                                    ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
                                    ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_OFF
                                    else -> ImageCapture.FLASH_MODE_AUTO
                                }
                            },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0x88101920))
                                .testTag("camera_flash_button")
                        ) {
                            Icon(
                                imageVector = when (flashMode) {
                                    ImageCapture.FLASH_MODE_ON -> Icons.Filled.FlashOn
                                    ImageCapture.FLASH_MODE_OFF -> Icons.Filled.FlashOff
                                    else -> Icons.Filled.FlashAuto
                                },
                                contentDescription = stringResource(R.string.cd_cycle_flash),
                                tint = Color.White
                            )
                        }
                    }
                }
            }
        }

        // Camera initialization error banner if any
        if (!cameraError.isNullOrBlank()) {
            Card(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
                    .widthIn(max = 420.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Camera Unavailable",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = cameraError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    OutlinedButton(onClick = onBack) {
                        Text("Return to Scanner")
                    }
                }
            }
        }

        // Bottom Capture Dock
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color(0xE6070D11), Color(0xFF070D11))
                    )
                )
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Live ML Kit OCR detection status pill
            val hasCredentialsInFrame = liveHint.potentialCredentialsCount > 0
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (hasCredentialsInFrame) Color(0xE60D3D2E) else Color(0xBF101920),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (hasCredentialsInFrame) MaterialTheme.colorScheme.primary
                    else Color(0x664A6070)
                ),
                modifier = Modifier.testTag("camera_live_ocr_status")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(
                                if (hasCredentialsInFrame) MaterialTheme.colorScheme.primary
                                else Color(0xFF94A8B8)
                            )
                    )
                    Text(
                        text = when {
                            hasCredentialsInFrame -> {
                                val count = liveHint.potentialCredentialsCount
                                val label = if (count == 1) "1 credential" else "$count credentials"
                                val serviceSuffix = liveHint.detectedServiceHint?.let { " • $it" }.orEmpty()
                                "ML Kit OCR: $label spotted$serviceSuffix"
                            }
                            liveHint.textLinesDetected > 0 ->
                                "ML Kit OCR: Reading ${liveHint.textLinesDetected} lines…"
                            else -> "ML Kit OCR: Ready — point at document"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (hasCredentialsInFrame) Color(0xFFA7F3D0) else Color(0xFFD0E2EC)
                    )
                }
            }

            Text(
                text = stringResource(R.string.camera_hint),
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFD0E2EC),
                textAlign = TextAlign.Center
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Spacer(modifier = Modifier.size(52.dp))

                // Tactile Emerald Shutter Button
                Box(
                    modifier = Modifier
                        .size(78.dp)
                        .clip(CircleShape)
                        .border(3.dp, MaterialTheme.colorScheme.primary, CircleShape)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(
                            if (isCapturing) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                            else Color.White
                        )
                        .clickable(enabled = !isCapturing && imageCapture != null && cameraError == null) {
                            val captureUseCase = imageCapture ?: return@clickable
                            isCapturing = true
                            val dir = File(context.cacheDir, "scans").apply { mkdirs() }
                            val photoFile = File(dir, "camerax_${System.currentTimeMillis()}.jpg")
                            val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile).build()
                            captureUseCase.takePicture(
                                outputOptions,
                                ContextCompat.getMainExecutor(context),
                                object : ImageCapture.OnImageSavedCallback {
                                    override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                                        isCapturing = false
                                        val savedUri = output.savedUri ?: FileProvider.getUriForFile(
                                            context,
                                            "${context.packageName}.fileprovider",
                                            photoFile
                                        )
                                        onPhotoCaptured(photoFile, savedUri)
                                    }

                                    override fun onError(exception: ImageCaptureException) {
                                        isCapturing = false
                                        runCatching { photoFile.delete() }
                                        cameraError = exception.localizedMessage
                                            ?: "Failed to capture photo."
                                    }
                                }
                            )
                        }
                        .testTag("camera_shutter_button"),
                    contentAlignment = Alignment.Center
                ) {
                    if (isCapturing) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(28.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.CameraAlt,
                            contentDescription = stringResource(R.string.cd_capture_photo),
                            tint = Color(0xFF0A1116),
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                // Lens Switch Button
                if (canSwitchLens) {
                    IconButton(
                        onClick = {
                            lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                                CameraSelector.LENS_FACING_FRONT
                            } else {
                                CameraSelector.LENS_FACING_BACK
                            }
                        },
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(Color(0x99182530))
                            .testTag("camera_switch_lens_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Cameraswitch,
                            contentDescription = stringResource(R.string.cd_switch_camera),
                            tint = Color.White
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.size(52.dp))
                }
            }
        }
    }
}

@Composable
private fun DocumentReticleOverlay(
    focusPoint: Offset?,
    emeraldAccent: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val frameWidth = size.width * 0.86f
        val frameHeight = (size.height * 0.50f).coerceAtMost(frameWidth * 1.35f)
        val left = (size.width - frameWidth) / 2f
        val top = (size.height - frameHeight) / 2f - size.height * 0.03f
        val right = left + frameWidth
        val bottom = top + frameHeight

        // Soft vignette bars around framing zone
        val scrim = Color(0x70050A0E)
        drawRect(color = scrim, topLeft = Offset.Zero, size = Size(size.width, top))
        drawRect(color = scrim, topLeft = Offset(0f, bottom), size = Size(size.width, size.height - bottom))
        drawRect(color = scrim, topLeft = Offset(0f, top), size = Size(left, frameHeight))
        drawRect(color = scrim, topLeft = Offset(right, top), size = Size(size.width - right, frameHeight))

        // Subtle inner document border
        drawRoundRect(
            color = emeraldAccent.copy(alpha = 0.28f),
            topLeft = Offset(left, top),
            size = Size(frameWidth, frameHeight),
            cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
            style = Stroke(width = 1.dp.toPx())
        )

        // Precision emerald corner brackets
        val bracketLen = 28.dp.toPx()
        val strokePx = 3.5.dp.toPx()

        // Top-Left
        drawLine(emeraldAccent, Offset(left, top + bracketLen), Offset(left, top), strokePx, StrokeCap.Round)
        drawLine(emeraldAccent, Offset(left, top), Offset(left + bracketLen, top), strokePx, StrokeCap.Round)
        // Top-Right
        drawLine(emeraldAccent, Offset(right - bracketLen, top), Offset(right, top), strokePx, StrokeCap.Round)
        drawLine(emeraldAccent, Offset(right, top), Offset(right, top + bracketLen), strokePx, StrokeCap.Round)
        // Bottom-Left
        drawLine(emeraldAccent, Offset(left, bottom - bracketLen), Offset(left, bottom), strokePx, StrokeCap.Round)
        drawLine(emeraldAccent, Offset(left, bottom), Offset(left + bracketLen, bottom), strokePx, StrokeCap.Round)
        // Bottom-Right
        drawLine(emeraldAccent, Offset(right - bracketLen, bottom), Offset(right, bottom), strokePx, StrokeCap.Round)
        drawLine(emeraldAccent, Offset(right, bottom), Offset(right, bottom - bracketLen), strokePx, StrokeCap.Round)

        // Subtle center horizontal alignment guide
        drawLine(
            color = emeraldAccent.copy(alpha = 0.22f),
            start = Offset(left + 20.dp.toPx(), top + frameHeight / 2f),
            end = Offset(right - 20.dp.toPx(), top + frameHeight / 2f),
            strokeWidth = 1.dp.toPx()
        )

        // Tap-to-focus ring indicator
        if (focusPoint != null) {
            drawCircle(
                color = emeraldAccent,
                radius = 28.dp.toPx(),
                center = focusPoint,
                style = Stroke(width = 2.dp.toPx())
            )
        }
    }
}

@Composable
private fun CapturedPhotoPreview(
    photoUri: Uri,
    onRetake: () -> Unit,
    onConfirmOcr: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("preview_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back)
                )
            }
            Column {
                Text(
                    text = stringResource(R.string.camera_review_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = stringResource(R.string.camera_review_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(MaterialTheme.shapes.large)
                .background(Color(0xFF0A1116))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = photoUri,
                contentDescription = "Captured document preview",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = onRetake,
                modifier = Modifier
                    .weight(0.42f)
                    .height(52.dp)
                    .testTag("camera_retake_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.camera_retake))
            }

            Button(
                onClick = onConfirmOcr,
                modifier = Modifier
                    .weight(0.58f)
                    .height(52.dp)
                    .testTag("camera_confirm_ocr_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.DocumentScanner,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.camera_process_ocr))
            }
        }
    }
}

@Composable
private fun CameraPermissionGate(
    showSettingsOption: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp)
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                .testTag("permission_back_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.cd_back)
            )
        }

        Card(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .widthIn(max = 460.dp),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.CameraAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp)
                    )
                }

                Text(
                    text = stringResource(R.string.camera_permission_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = stringResource(R.string.camera_permission_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(4.dp))

                Button(
                    onClick = onRequestPermission,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("camera_grant_permission_button")
                ) {
                    Text(stringResource(R.string.camera_permission_grant))
                }

                AnimatedVisibility(
                    visible = showSettingsOption,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    OutlinedButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("camera_open_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.camera_permission_settings))
                    }
                }
            }
        }
    }
}
