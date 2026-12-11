package app.nastolki.prototype.feature.lookup

import app.nastolki.prototype.data.lookup.CameraLaunchGuard
import app.nastolki.prototype.data.lookup.RetailCodeFormat
import app.nastolki.prototype.data.lookup.cameraLookupBarcode
import android.Manifest
import android.content.pm.PackageManager
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

@Composable
internal fun NativeLookupCamera(onCode: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val available = remember(context) { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }
    var guard by remember { mutableStateOf(CameraLaunchGuard()) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        guard = guard.permission(it)
    }
    if (guard.mayBind) {
        CameraViewport(onCode, modifier)
    } else {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            when {
                !available -> Text("Камера не найдена. Можно ввести цифры с коробки.")
                guard.denied -> Text("Нет доступа к камере. Разреши его в настройках или введи код вручную.")
            }
            if (available) Button(
                onClick = {
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                    guard = guard.request(available, granted)
                    if (guard.awaitingPermission) launcher.launch(Manifest.permission.CAMERA)
                },
                enabled = !guard.awaitingPermission,
            ) { Text("Включить камеру") }
        }
    }
}

@Composable
private fun CameraViewport(onCode: (String) -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    val currentCode by rememberUpdatedState(onCode)
    val main = remember(context) { ContextCompat.getMainExecutor(context) }
    val view = remember(context) {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
    }
    var hint by remember { mutableStateOf<String?>("Включаю камеру…") }
    DisposableEffect(context, lifecycle, view) {
        val active = AtomicBoolean(true)
        val analyzer = Executors.newSingleThreadExecutor()
        val options = BarcodeScannerOptions.Builder().setBarcodeFormats(
            Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E,
        ).build()
        val scanner = BarcodeScanning.getClient(options)
        val future = ProcessCameraProvider.getInstance(context)
        val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
        val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
        var provider: ProcessCameraProvider? = null
        val processing = AtomicBoolean(false)
        analysis.setAnalyzer(analyzer) { frame ->
            if (!active.get() || !processing.compareAndSet(false, true)) {
                frame.close()
            } else scanFrame(frame, scanner, processing, active) { code ->
                main.execute { if (active.get()) currentCode(code) }
            }
        }
        future.addListener({
            if (active.get()) {
                try {
                    val camera = future.get()
                    val selector = if (camera.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) CameraSelector.DEFAULT_BACK_CAMERA
                        else CameraSelector.DEFAULT_FRONT_CAMERA
                    camera.bindToLifecycle(lifecycle, selector, preview, analysis)
                    provider = camera
                    hint = null
                } catch (_: SecurityException) {
                    hint = "Нет доступа к камере. Можно ввести код вручную."
                } catch (_: Exception) {
                    hint = "Камера не включилась. Можно ввести код вручную."
                }
            }
        }, main)
        onDispose {
            active.set(false)
            analysis.clearAnalyzer()
            provider?.unbind(preview, analysis)
            analyzer.shutdown()
            // The outstanding Task owns its image until completion, even when the sheet has closed.
            scanner.close()
        }
    }
    Box(
        modifier.fillMaxWidth().height(165.dp).clip(RoundedCornerShape(9.dp)).background(Color(0xFF18120C)),
        contentAlignment = Alignment.Center,
    ) {
        AndroidView(factory = { view }, modifier = Modifier.matchParentSize())
        Canvas(Modifier.matchParentSize()) {
            val w = size.width * .78f
            val h = size.height * .36f
            drawRect(Color(0xFFE8B64C), Offset((size.width - w) / 2, (size.height - h) / 2),
                Size(w, h), style = Stroke(2.dp.toPx()))
        }
        hint?.let { Text(it, color = Color(0xFFFFE3A3), modifier = Modifier.padding(horizontal = 14.dp)) }
    }
}

@OptIn(markerClass = [ExperimentalGetImage::class])
private fun scanFrame(
    frame: ImageProxy,
    scanner: BarcodeScanner,
    processing: AtomicBoolean,
    active: AtomicBoolean,
    accepted: (String) -> Unit,
) {
    fun closeFrame() {
        frame.close()
        processing.set(false)
    }
    val mediaImage = frame.image
    if (mediaImage == null) { closeFrame(); return }
    try {
        scanner.process(InputImage.fromMediaImage(mediaImage, frame.imageInfo.rotationDegrees))
            .addOnSuccessListener { items ->
                if (active.get()) items.firstNotNullOfOrNull { barcode ->
                    val format = when (barcode.format) {
                        Barcode.FORMAT_EAN_13 -> RetailCodeFormat.EAN_13
                        Barcode.FORMAT_EAN_8 -> RetailCodeFormat.EAN_8
                        Barcode.FORMAT_UPC_A -> RetailCodeFormat.UPC_A
                        Barcode.FORMAT_UPC_E -> RetailCodeFormat.UPC_E
                        else -> return@firstNotNullOfOrNull null
                    }
                    barcode.rawValue?.let { cameraLookupBarcode(it, format) }
                }?.let(accepted)
            }.addOnCompleteListener { closeFrame() }
    } catch (_: RuntimeException) {
        closeFrame()
    }
}
