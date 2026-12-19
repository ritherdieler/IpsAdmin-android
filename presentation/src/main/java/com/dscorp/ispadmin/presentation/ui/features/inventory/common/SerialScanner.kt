package com.dscorp.ispadmin.presentation.ui.features.inventory.common

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.dscorp.ispadmin.presentation.designsystem.components.ScreenTopBar
import com.dscorp.ispadmin.presentation.theme.IspShapes
import com.dscorp.ispadmin.presentation.theme.IspSpacing
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

const val SERIAL_CAMERA_RATIONALE = "Usamos la cámara solo para leer el código de barras con la serie del equipo. No guardamos fotos."
const val SERIAL_CAMERA_DENIED = "Sin permiso de cámara no podemos leer el código. Puedes escribir la serie."

object SerialScannerTestTags {
    const val MANUAL = "serial_scanner_manual"
    const val FIELD = "serial_scanner_field"
    const val USE = "serial_scanner_use"
    const val ALLOW = "serial_scanner_allow"
}

/** Reads the text of the first barcode of a camera frame. The only thing the screens know about ML Kit. */
interface SerialDetector : AutoCloseable {
    /** Calls [onText] once per frame with the first barcode's text, or not at all when the frame has none. Must close [image]. */
    fun detect(image: ImageProxy, onText: (String) -> Unit)

    override fun close() {}
}

/** ML Kit barcode reading with the bundled model: it works without Google Play downloads and without signal. */
class MlKitSerialDetector : SerialDetector {
    private val scanner = BarcodeScanning.getClient()

    override fun close() = scanner.close()

    @ExperimentalGetImage
    override fun detect(image: ImageProxy, onText: (String) -> Unit) {
        val media = image.image
        if (media == null) {
            image.close()
            return
        }
        scanner.process(InputImage.fromMediaImage(media, image.imageInfo.rotationDegrees))
            .addOnSuccessListener { codes -> codes.firstNotNullOfOrNull { it.rawValue?.takeIf { text -> text.isNotBlank() } }?.let(onText) }
            .addOnCompleteListener { image.close() }
    }
}

/**
 * Full-screen serial reader: camera preview that returns the first barcode it sees, plus «Escribir la serie» for a hand-typed one.
 * Reused by every warehouse screen that identifies equipment (technician's report, field pickups).
 * [onSerial] receives the raw text; the caller normalizes and validates it. [onDismiss] closes without a serial.
 */
@Composable
fun SerialScanner(
    title: String,
    onSerial: (String) -> Unit,
    onDismiss: () -> Unit,
    startManual: Boolean = false,
    detector: SerialDetector? = null,
) {
    // A detector made here is closed here; one passed in belongs to the caller.
    val own = remember { lazy { MlKitSerialDetector() } }
    DisposableEffect(own) { onDispose { if (own.isInitialized()) own.value.close() } }
    val active = detector ?: own.value
    BackHandler(onBack = onDismiss)
    val context = LocalContext.current
    var manual by rememberSaveable { mutableStateOf(startManual) }
    var hasPermission by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var denied by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        denied = !granted
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ScreenTopBar(title = title, icon = Icons.AutoMirrored.Rounded.ArrowBack, iconDescription = "Cerrar lector", onIconClick = onDismiss)
        when {
            manual -> ManualEntry(onSerial = onSerial, onUseCamera = { manual = false })
            hasPermission -> CameraPreview(active, onSerial, onManual = { manual = true })
            else -> PermissionRationale(denied, onAllow = { launcher.launch(Manifest.permission.CAMERA) }, onManual = { manual = true })
        }
    }
}

@Composable
private fun PermissionRationale(denied: Boolean, onAllow: () -> Unit, onManual: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(IspSpacing.lg), verticalArrangement = Arrangement.spacedBy(IspSpacing.md)) {
        Text("Para leer el código", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(if (denied) SERIAL_CAMERA_DENIED else SERIAL_CAMERA_RATIONALE, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = onAllow, modifier = Modifier.fillMaxWidth().height(48.dp).testTag(SerialScannerTestTags.ALLOW)) { Text("Permitir la cámara") }
        OutlinedButton(onClick = onManual, modifier = Modifier.fillMaxWidth().height(48.dp).testTag(SerialScannerTestTags.MANUAL)) { Text("Escribir la serie") }
    }
}

@Composable
private fun ManualEntry(onSerial: (String) -> Unit, onUseCamera: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(IspSpacing.lg), verticalArrangement = Arrangement.spacedBy(IspSpacing.md)) {
        Text("Escribe la serie tal como sale en la etiqueta del equipo.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
            value = text,
            onValueChange = { text = it.take(MAX_SERIAL_LENGTH) },
            modifier = Modifier.fillMaxWidth().testTag(SerialScannerTestTags.FIELD),
            label = { Text("Serie") },
            singleLine = true,
            shape = IspShapes.field,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
        )
        Button(onClick = { onSerial(text) }, enabled = text.isNotBlank(), modifier = Modifier.fillMaxWidth().height(48.dp).testTag(SerialScannerTestTags.USE)) { Text("Usar esta serie") }
        OutlinedButton(onClick = onUseCamera, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Escanear con la cámara") }
    }
}

@Composable
private fun CameraPreview(detector: SerialDetector, onSerial: (String) -> Unit, onManual: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val delivered = remember { AtomicBoolean(false) }
    val disposed = remember { AtomicBoolean(false) }
    var failed by remember { mutableStateOf(false) }
    var provider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            disposed.set(true)
            provider?.unbindAll()
            executor.shutdown()
        }
    }
    Column(Modifier.fillMaxSize().padding(IspSpacing.lg), verticalArrangement = Arrangement.spacedBy(IspSpacing.md)) {
        Box(Modifier.weight(1f).fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, IspShapes.card), contentAlignment = Alignment.Center) {
            if (failed) {
                Text("No se pudo iniciar la cámara. Escribe la serie.", Modifier.padding(IspSpacing.lg), style = MaterialTheme.typography.bodyMedium)
            } else {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            val future = ProcessCameraProvider.getInstance(ctx)
                            future.addListener({
                                // The screen may have left before the camera was ready: bind nothing on a dead executor.
                                if (disposed.get()) return@addListener
                                runCatching {
                                    val cameraProvider = future.get()
                                    val preview = Preview.Builder().build().also { it.setSurfaceProvider(surfaceProvider) }
                                    val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build().also { use ->
                                        use.setAnalyzer(executor) { image ->
                                            if (delivered.get()) {
                                                image.close()
                                            } else {
                                                detector.detect(image) { text ->
                                                    if (delivered.compareAndSet(false, true)) ContextCompat.getMainExecutor(context).execute { onSerial(text) }
                                                }
                                            }
                                        }
                                    }
                                    cameraProvider.unbindAll()
                                    cameraProvider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                                    provider = cameraProvider
                                }.onFailure { failed = true }
                            }, ContextCompat.getMainExecutor(ctx))
                        }
                    },
                )
            }
        }
        Text("Apunta al código de barras de la etiqueta.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(onClick = onManual, modifier = Modifier.fillMaxWidth().height(48.dp).testTag(SerialScannerTestTags.MANUAL)) { Text("Escribir la serie") }
    }
}

private const val MAX_SERIAL_LENGTH = 40
