package com.kennzeichen.app.ui.screen

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.util.Size
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.google.mlkit.vision.common.InputImage
import android.graphics.Rect as AndroidRect
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.kennzeichen.app.ui.AppSettings
import com.kennzeichen.app.ui.OcrBox
import com.kennzeichen.app.ui.OcrElement
import com.kennzeichen.app.ui.OcrSymbol
import com.kennzeichen.app.ui.ScanStabilizer
import com.kennzeichen.app.ui.component.ArrowSign
import com.kennzeichen.app.ui.component.InfoSign
import com.kennzeichen.app.ui.component.Roadside
import com.kennzeichen.app.ui.component.Sign
import com.kennzeichen.app.ui.parsePlate
import com.kennzeichen.app.ui.theme.LocalSignTones
import com.kennzeichen.app.ui.theme.Outdoors
import com.kennzeichen.app.ui.theme.StatusBarIcons
import java.util.concurrent.Executors
import com.google.mlkit.vision.text.Text as RecognizedText

/** Points the camera at a plate and hands its code back. Nothing is saved or sent. */
@Composable
fun PlateScanScreen(
    codes: Set<String>,
    onScanned: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(context.hasCameraPermission()) }
    var refused by rememberSaveable { mutableStateOf(false) }
    // the system does not ask again, only the settings help
    var permanently by rememberSaveable { mutableStateOf(false) }
    var asked by rememberSaveable { mutableStateOf(false) }
    var broken by remember { mutableStateOf(false) }

    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        granted = allowed
        refused = !allowed
        val activity = context.findActivity()
        permanently = !allowed && activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
    }
    LaunchedEffect(Unit) {
        if (!granted && !asked) {
            asked = true
            request.launch(Manifest.permission.CAMERA)
        }
    }
    // the permission may have been given in the settings meanwhile
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) granted = context.hasCameraPermission()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    BackHandler(onBack = onBack)

    when {
        broken -> CameraProblem("Die Kamera geht gerade nicht.", null, {}, onBack)
        granted -> CameraView(codes, onScanned, onBack, onError = { broken = true })
        refused -> CameraProblem(
            if (permanently) {
                "Zum Scannen braucht die App die Kamera. Erlaube sie in den Einstellungen unter „Berechtigungen“."
            } else {
                "Zum Scannen braucht die App die Kamera. Bilder werden nicht gespeichert."
            },
            if (permanently) "Einstellungen öffnen" else "Nochmal versuchen",
            {
                if (permanently) {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    )
                } else {
                    request.launch(Manifest.permission.CAMERA)
                }
            },
            onBack
        )
        // behind the permission dialog
        else -> Box(Modifier.fillMaxSize().background(Color.Black))
    }
}

@Composable
private fun CameraProblem(text: String, retry: String?, onRetry: () -> Unit, onBack: () -> Unit) {
    Roadside {
        InfoSign(text)
        if (retry != null) ArrowSign(retry, onRetry)
        ArrowSign(
            "Lieber eintippen",
            onBack,
            color = LocalSignTones.current.white,
            contentColor = LocalSignTones.current.onWhite
        )
    }
}

/** The hole in the dimmed preview, shaped roughly like a plate. Used for drawing and for reading. */
private fun Density.guideFrame(view: IntSize): Rect {
    val width = minOf(view.width * 0.9f, 520.dp.toPx(), view.height * 0.5f * 4f)
    val height = width / 4f
    val left = (view.width - width) / 2
    val top = (view.height - height) / 2
    return Rect(left, top, left + width, top + height)
}

@Composable
private fun CameraView(codes: Set<String>, onScanned: (String) -> Unit, onBack: () -> Unit, onError: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var size by remember { mutableStateOf(IntSize.Zero) }
    val currentCodes by rememberUpdatedState(codes)
    val currentOnScanned by rememberUpdatedState(onScanned)
    val preview = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            // draws like a normal view, so it fades with the page
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    StatusBarIcons(dark = false)

    DisposableEffect(owner) {
        val density = Density(context)
        val executor = Executors.newSingleThreadExecutor()
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val stabilizer = ScanStabilizer()
        var closed = false
        var done = false
        var release = {}
        var analysis: ImageAnalysis? = null
        // turning the phone upside down does not restart the activity
        val displays = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val turned = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                val display = preview.display ?: return
                if (display.displayId == displayId) analysis?.targetRotation = display.rotation
            }
        }
        displays.registerDisplayListener(turned, Handler(Looper.getMainLooper()))

        @ExperimentalGetImage
        fun analyze(proxy: ImageProxy) {
            val image = proxy.image
            if (image == null || closed || done) {
                proxy.close()
                return
            }
            val rotation = proxy.imageInfo.rotationDegrees
            val visible = uprightCrop(proxy, rotation)
            recognizer.process(InputImage.fromMediaImage(image, rotation))
                .addOnSuccessListener { text ->
                    val view = size
                    if (closed || done || view == IntSize.Zero) return@addOnSuccessListener
                    // the preview shows exactly the cropped part of the image, only scaled
                    val guide = density.guideFrame(view)
                    val x = visible.width / view.width
                    val y = visible.height / view.height
                    val frame = OcrBox(
                        visible.left + guide.left * x, visible.top + guide.top * y,
                        visible.left + guide.right * x, visible.top + guide.bottom * y
                    )
                    stabilizer.offer(parsePlate(elements(text), currentCodes, frame))?.let { code ->
                        done = true
                        buzz(context)
                        currentOnScanned(code)
                    }
                }
                // also closes on failure; the next frame only comes then
                .addOnCompleteListener { proxy.close() }
        }

        val future = ProcessCameraProvider.getInstance(context)
        val bind = Runnable {
            val viewPort = preview.viewPort
            if (closed || viewPort == null) return@Runnable
            try {
                val provider = future.get()
                val show = Preview.Builder().build().also { it.setSurfaceProvider(preview.surfaceProvider) }
                val reader = ImageAnalysis.Builder()
                    .setResolutionSelector(
                        ResolutionSelector.Builder()
                            .setResolutionStrategy(
                                ResolutionStrategy(Size(1280, 960), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
                            )
                            .build()
                    )
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                reader.setAnalyzer(executor) @ExperimentalGetImage { analyze(it) }
                val camera = if (provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                    CameraSelector.DEFAULT_BACK_CAMERA
                } else {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                }
                provider.bindToLifecycle(
                    owner, camera,
                    UseCaseGroup.Builder().setViewPort(viewPort).addUseCase(show).addUseCase(reader).build()
                )
                analysis = reader
                release = {
                    reader.clearAnalyzer()
                    provider.unbind(show, reader)
                }
            } catch (e: Exception) {
                onError()
            }
        }
        // the view port is only known once the preview has its size
        val sized = object : View.OnLayoutChangeListener {
            override fun onLayoutChange(v: View, l: Int, t: Int, r: Int, b: Int, ol: Int, ot: Int, or: Int, ob: Int) {
                if (preview.viewPort == null) return
                preview.removeOnLayoutChangeListener(this)
                preview.post(bind)
            }
        }
        future.addListener({
            if (preview.viewPort != null) bind.run() else preview.addOnLayoutChangeListener(sized)
        }, ContextCompat.getMainExecutor(context))

        onDispose {
            closed = true
            displays.unregisterDisplayListener(turned)
            preview.removeOnLayoutChangeListener(sized)
            release()
            executor.shutdown()
            recognizer.close()
        }
    }

    Outdoors {
        val tones = LocalSignTones.current
        Box(Modifier.fillMaxSize().background(Color.Black).onSizeChanged { size = it }) {
            AndroidView(factory = { preview }, modifier = Modifier.fillMaxSize())
            Canvas(Modifier.fillMaxSize()) {
                val frame = guideFrame(IntSize(this.size.width.toInt(), this.size.height.toInt()))
                val corner = CornerRadius(frame.height * 0.11f)
                val outside = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(Rect(0f, 0f, this@Canvas.size.width, this@Canvas.size.height))
                    addRoundRect(androidx.compose.ui.geometry.RoundRect(frame, corner))
                }
                drawPath(outside, Color.Black.copy(alpha = 0.55f))
                drawRoundRect(tones.white, frame.topLeft, frame.size, corner, style = Stroke(4.dp.toPx()))
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Sign(tones.blue, tones.onBlue, Modifier.align(Alignment.Start), onClick = onBack) {
                    Box(Modifier.heightIn(min = 48.dp).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                        Text("‹ Zurück", style = MaterialTheme.typography.titleMedium)
                    }
                }
                InfoSign("Kennzeichen in den Rahmen halten", Modifier.widthIn(max = 420.dp))
            }
        }
    }
}

/** The part of the camera image the preview shows, in the coordinates of the upright image. */
private fun uprightCrop(proxy: ImageProxy, rotation: Int): OcrBox {
    val crop = proxy.cropRect
    val width = proxy.width.toFloat()
    val height = proxy.height.toFloat()
    val left = crop.left.toFloat()
    val top = crop.top.toFloat()
    val right = crop.right.toFloat()
    val bottom = crop.bottom.toFloat()
    return when (rotation) {
        90 -> OcrBox(height - bottom, left, height - top, right)
        180 -> OcrBox(width - right, height - bottom, width - left, height - top)
        270 -> OcrBox(top, width - right, bottom, width - left)
        else -> OcrBox(left, top, right, bottom)
    }
}

private fun elements(text: RecognizedText): List<OcrElement> =
    text.textBlocks.flatMap { it.lines }.flatMap { it.elements }.mapNotNull { element ->
        val box = element.boundingBox?.toOcrBox() ?: return@mapNotNull null
        val symbols = element.symbols.map { symbol -> symbol.boundingBox?.toOcrBox()?.let { OcrSymbol(symbol.text, it) } }
        // without the box of every character, better none
        OcrElement(element.text, box, if (null in symbols) emptyList() else symbols.filterNotNull())
    }

private fun AndroidRect.toOcrBox() = OcrBox(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat())

/** A short tap: the plate has been read. */
@Suppress("DEPRECATION")
private fun buzz(context: Context) {
    if (!AppSettings.vibration(context)) return
    val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
    if (!vibrator.hasVibrator()) return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        vibrator.vibrate(VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE))
    } else {
        vibrator.vibrate(40)
    }
}

private fun Context.hasCameraPermission() =
    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

private fun Context.findActivity(): Activity? =
    generateSequence(this) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()
