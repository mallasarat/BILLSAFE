package `in`.billsafe.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import `in`.billsafe.app.ui.components.PopButton
import `in`.billsafe.app.ui.components.StickerBadge
import `in`.billsafe.app.ui.components.hardOffsetShadow
import `in`.billsafe.app.ui.theme.BillSafeColors
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

private val BILL_LIVE_KEYWORDS = listOf(
    "invoice", "tax", "total", "gst", "gstin", "bill", "receipt",
    "amount", "rs", "inr", "mrp", "qty", "date", "warranty", "cash", "subtotal", "amt", "memo",
    // Hindi / Devanagari keywords
    "बिल", "कुल", "रसीद", "योग", "राशि", "दिनांक", "जीएसटी",
    // Telugu keywords
    "బిల్లు", "మొత్తం", "రసీదు", "తేదీ", "జీఎస్టీ"
)

@OptIn(ExperimentalGetImage::class)
@Composable
fun CameraScanScreen(
    onBack: () -> Unit,
    onBillCaptured: (Uri) -> Unit,
    onUploadFallback: () -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionDenied by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        permissionDenied = !granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    if (!hasCameraPermission) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BillSafeColors.Ink)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(BillSafeColors.SignalRed),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.CameraAlt,
                        contentDescription = null,
                        tint = BillSafeColors.Ink,
                        modifier = Modifier.size(34.dp)
                    )
                }
                Text(
                    text = if (permissionDenied) "Camera access denied" else "Enable camera to scan",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Point your phone at any bill and BillSafe automatically detects and scans it top-to-bottom.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = BillSafeColors.DarkChipMuted.copy(alpha = 0.9f),
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                PopButton(
                    onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                    containerColor = BillSafeColors.SignalRed,
                    contentColor = Color.White,
                    shadowColor = BillSafeColors.Brand500,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Allow camera", fontWeight = FontWeight.ExtraBold)
                }
                PopButton(
                    onClick = onUploadFallback,
                    containerColor = Color.White,
                    contentColor = BillSafeColors.Ink,
                    shadowColor = BillSafeColors.Brand500,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Upload PDF or photo instead", fontWeight = FontWeight.Bold)
                }
                Text(
                    text = "Go back",
                    style = MaterialTheme.typography.labelLarge,
                    color = BillSafeColors.DarkChipMuted,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onBack)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
        return
    }

    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val liveRecognizer = remember { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .build()
    }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var torchEnabled by remember { mutableStateOf(false) }
    var autoScanEnabled by remember { mutableStateOf(true) }
    var isCapturing by remember { mutableStateOf(false) }
    var detectionStreak by remember { mutableIntStateOf(0) }
    var liveHint by remember { mutableStateOf("Place bill inside the lime frame") }
    var lastAnalyzedMs by remember { mutableLongStateOf(0L) }
    val captureLock = remember { AtomicBoolean(false) }

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    fun capturePhotoNow() {
        if (!captureLock.compareAndSet(false, true)) return
        isCapturing = true
        liveHint = "Hold steady — capturing bill…"
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val photoFile = File(dir, "billsafe_scan_${System.currentTimeMillis()}.jpg")
        val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile).build()

        imageCapture.takePicture(
            outputOptions,
            mainExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    val uri = runCatching {
                        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
                    }.getOrElse { Uri.fromFile(photoFile) }
                    onBillCaptured(uri)
                }

                override fun onError(exception: ImageCaptureException) {
                    captureLock.set(false)
                    isCapturing = false
                    detectionStreak = 0
                    liveHint = "Couldn't capture — tap shutter to retry"
                    onNotify("Camera capture failed: ${exception.message ?: "Retry"}")
                }
            }
        )
    }

    LaunchedEffect(previewView) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            val cameraProvider = runCatching { cameraProviderFuture.get() }.getOrNull() ?: return@addListener
            val preview = Preview.Builder().build().also {
                it.surfaceProvider = previewView.surfaceProvider
            }
            val analyzer = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()

            analyzer.setAnalyzer(analysisExecutor) { imageProxy ->
                val now = System.currentTimeMillis()
                val mediaImage = imageProxy.image
                if (!autoScanEnabled || captureLock.get() || mediaImage == null || now - lastAnalyzedMs < 900L) {
                    imageProxy.close()
                    return@setAnalyzer
                }
                lastAnalyzedMs = now
                val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
                liveRecognizer.process(inputImage)
                    .addOnSuccessListener { visionText ->
                        val raw = visionText.text
                        val lower = raw.lowercase()
                        val charCount = raw.count { it.isLetterOrDigit() }
                        val keywordHits = BILL_LIVE_KEYWORDS.count { lower.contains(it) }
                        val looksLikeBill = (charCount >= 40 && keywordHits >= 2) ||
                            (charCount >= 95 && keywordHits >= 1) ||
                            (charCount >= 140) // Handwritten/Telugu bills whose text may parse cleanly in full scan

                        mainExecutor.execute {
                            if (captureLock.get()) return@execute
                            if (looksLikeBill) {
                                detectionStreak += 1
                                if (detectionStreak >= 2) {
                                    liveHint = "Bill locked! Scanning now…"
                                    capturePhotoNow()
                                } else {
                                    liveHint = "Bill detected — hold still…"
                                }
                            } else {
                                detectionStreak = 0
                                liveHint = if (charCount > 15) {
                                    "Move slightly closer to show full bill"
                                } else {
                                    "Place bill inside the lime frame"
                                }
                            }
                        }
                    }
                    .addOnCompleteListener {
                        imageProxy.close()
                    }
            }

            runCatching {
                cameraProvider.unbindAll()
                camera = cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    imageCapture,
                    analyzer
                )
            }.onFailure { err ->
                onNotify("Could not start camera: ${err.message}")
            }
        }, mainExecutor)
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                ProcessCameraProvider.getInstance(context).get().unbindAll()
            } catch (_: Exception) {
                // Ignore if camera provider wasn't initialized yet
            }
            analysisExecutor.shutdown()
            liveRecognizer.close()
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "camLaser")
    val laserPos by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "camLaserY"
    )

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize()
        )

        // Viewfinder vignette + electric lime corner brackets + live laser beam
        Canvas(modifier = Modifier.fillMaxSize()) {
            val frameW = size.width * 0.84f
            val frameH = size.height * 0.60f
            val left = (size.width - frameW) / 2f
            val top = (size.height - frameH) / 2f - 28.dp.toPx()
            val right = left + frameW
            val bottom = top + frameH

            val scrim = Color.Black.copy(alpha = 0.42f)
            // Outer darkened bands
            drawRect(scrim, topLeft = Offset.Zero, size = Size(size.width, top))
            drawRect(scrim, topLeft = Offset(0f, bottom), size = Size(size.width, size.height - bottom))
            drawRect(scrim, topLeft = Offset(0f, top), size = Size(left, frameH))
            drawRect(scrim, topLeft = Offset(right, top), size = Size(size.width - right, frameH))

            // Subtle lime outline
            drawRoundRect(
                color = if (detectionStreak > 0) BillSafeColors.SignalRed else Color.White.copy(alpha = 0.55f),
                topLeft = Offset(left, top),
                size = Size(frameW, frameH),
                cornerRadius = CornerRadius(22.dp.toPx(), 22.dp.toPx()),
                style = Stroke(width = if (detectionStreak > 0) 3.dp.toPx() else 1.5.dp.toPx())
            )

            // Corner brackets
            val cLen = 30.dp.toPx()
            val cStroke = 5.dp.toPx()
            val bracketColor = BillSafeColors.SignalRed
            drawLine(bracketColor, Offset(left, top + cLen), Offset(left, top), cStroke, StrokeCap.Round)
            drawLine(bracketColor, Offset(left, top), Offset(left + cLen, top), cStroke, StrokeCap.Round)
            drawLine(bracketColor, Offset(right - cLen, top), Offset(right, top), cStroke, StrokeCap.Round)
            drawLine(bracketColor, Offset(right, top), Offset(right, top + cLen), cStroke, StrokeCap.Round)
            drawLine(bracketColor, Offset(left, bottom - cLen), Offset(left, bottom), cStroke, StrokeCap.Round)
            drawLine(bracketColor, Offset(left, bottom), Offset(left + cLen, bottom), cStroke, StrokeCap.Round)
            drawLine(bracketColor, Offset(right - cLen, bottom), Offset(right, bottom), cStroke, StrokeCap.Round)
            drawLine(bracketColor, Offset(right, bottom), Offset(right, bottom - cLen), cStroke, StrokeCap.Round)

            // Moving lime scan beam
            if (autoScanEnabled || isCapturing) {
                val y = top + frameH * laserPos
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            BillSafeColors.SignalRed.copy(alpha = 0.25f),
                            BillSafeColors.SignalRed.copy(alpha = 0.05f)
                        ),
                        startY = (y - 36.dp.toPx()).coerceAtLeast(top),
                        endY = (y + 10.dp.toPx()).coerceAtMost(bottom)
                    ),
                    topLeft = Offset(left + 4.dp.toPx(), (y - 36.dp.toPx()).coerceAtLeast(top)),
                    size = Size(frameW - 8.dp.toPx(), 44.dp.toPx().coerceAtMost(bottom - (y - 36.dp.toPx()).coerceAtLeast(top)))
                )
                drawLine(
                    color = BillSafeColors.SignalRed,
                    start = Offset(left + 8.dp.toPx(), y),
                    end = Offset(right - 8.dp.toPx(), y),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }

        // Top controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(BillSafeColors.Ink.copy(alpha = 0.85f))
                    .border(1.5.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(12.dp))
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
            }

            StickerBadge(
                text = if (autoScanEnabled) "AUTO-SCAN ON" else "MANUAL",
                background = if (autoScanEnabled) BillSafeColors.SignalRed else Color.White,
                contentColor = BillSafeColors.Ink,
                dotColor = if (autoScanEnabled) BillSafeColors.Brand500 else BillSafeColors.InkMuted,
                modifier = Modifier.clickable {
                    autoScanEnabled = !autoScanEnabled
                    detectionStreak = 0
                    liveHint = if (autoScanEnabled) "Place bill inside the lime frame" else "Tap shutter button to snap"
                }
            )

            IconButton(
                onClick = {
                    val hasFlash = camera?.cameraInfo?.hasFlashUnit() == true
                    if (hasFlash) {
                        torchEnabled = !torchEnabled
                        camera?.cameraControl?.enableTorch(torchEnabled)
                    } else {
                        onNotify("Flash not available on this device")
                    }
                },
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (torchEnabled) BillSafeColors.SignalRed else BillSafeColors.Ink.copy(alpha = 0.85f))
                    .border(1.5.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(12.dp))
            ) {
                Icon(
                    if (torchEnabled) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                    contentDescription = "Flash",
                    tint = if (torchEnabled) BillSafeColors.Ink else Color.White
                )
            }
        }

        // Bottom live status pill + shutter
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (detectionStreak > 0) BillSafeColors.SignalRed else BillSafeColors.Ink.copy(alpha = 0.88f)
                    )
                    .border(1.5.dp, BillSafeColors.Ink, RoundedCornerShape(12.dp))
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = liveHint,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = if (detectionStreak > 0) BillSafeColors.Ink else Color.White
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Upload fallback shortcut
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(BillSafeColors.Ink.copy(alpha = 0.88f))
                        .border(1.5.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                        .clickable(enabled = !isCapturing, onClick = onUploadFallback),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.FileUpload, contentDescription = "Upload", tint = Color.White)
                }

                // Lime shutter button
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .hardOffsetShadow(BillSafeColors.Brand500, 38.dp, 0.dp, 3.dp)
                        .clip(CircleShape)
                        .background(BillSafeColors.SignalRed)
                        .border(4.dp, BillSafeColors.Ink, CircleShape)
                        .clickable(enabled = !isCapturing, onClick = ::capturePhotoNow),
                    contentAlignment = Alignment.Center
                ) {
                    if (isCapturing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            color = BillSafeColors.Ink,
                            strokeWidth = 3.dp
                        )
                    } else {
                        Icon(
                            Icons.Rounded.CameraAlt,
                            contentDescription = "Capture bill",
                            tint = BillSafeColors.Ink,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }

                Spacer(Modifier.size(50.dp))
            }

            PopButton(
                onClick = onUploadFallback,
                containerColor = Color.White.copy(alpha = 0.14f),
                contentColor = Color.White,
                shadowColor = Color.Transparent,
                cornerRadius = 0.dp,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                enabled = !isCapturing
            ) {
                Text(
                    "Or pick a saved PDF / image",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )
            }
        }
    }
}
