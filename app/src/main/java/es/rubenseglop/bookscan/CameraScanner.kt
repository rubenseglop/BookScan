package es.rubenseglop.bookscan

import android.content.Context
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun BookScanLiveCamera(
    onTextRecognized: (String) -> Unit,
    onBarcodeRecognized: (String) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val capture = remember { mutableStateOf<ImageCapture?>(null) }
    var cameraReady by remember { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Apunta al código ISBN o a la portada") }
    val barcodeAlreadyFound = remember { AtomicBoolean(false) }

    DisposableEffect(lifecycleOwner) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        val listener = Runnable {
            try {
                val provider = providerFuture.get()
                val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                val imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
                val analysis = ImageAnalysis.Builder()
                    .setTargetResolution(Size(1280, 720))
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                val scanner = BarcodeScanning.getClient()
                analysis.setAnalyzer(executor) { proxy ->
                    val mediaImage = proxy.image
                    if (mediaImage == null || barcodeAlreadyFound.get()) {
                        proxy.close()
                    } else {
                        val input = InputImage.fromMediaImage(mediaImage, proxy.imageInfo.rotationDegrees)
                        scanner.process(input)
                            .addOnSuccessListener { codes ->
                                val isbn = codes.firstNotNullOfOrNull { code ->
                                    val raw = code.rawValue?.filter { it.isDigit() || it == 'X' || it == 'x' }
                                    raw?.takeIf { it.length == 10 || it.length == 13 }
                                }
                                if (isbn != null && barcodeAlreadyFound.compareAndSet(false, true)) {
                                    previewView.post {
                                        message = "ISBN detectado: $isbn"
                                        onBarcodeRecognized(isbn)
                                    }
                                }
                            }
                            .addOnCompleteListener { proxy.close() }
                    }
                }
                provider.unbindAll()
                provider.bindToLifecycle(
                    lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture, analysis
                )
                capture.value = imageCapture
                cameraReady = true
            } catch (e: Exception) {
                message = "No se pudo iniciar la cámara: ${e.localizedMessage ?: "error"}"
            }
        }
        providerFuture.addListener(listener, ContextCompat.getMainExecutor(context))
        onDispose {
            try { ProcessCameraProvider.getInstance(context).get().unbindAll() } catch (_: Exception) {}
            executor.shutdown()
        }
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(message, color = Color.White)
            if (scanning) CircularProgressIndicator(color = Color(0xFF38D9C5))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onClose, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF34445B))) {
                    Text("Cerrar")
                }
                Button(
                    enabled = cameraReady && !scanning,
                    onClick = {
                        val imageCapture = capture.value ?: return@Button
                        scanning = true
                        message = "Capturando y leyendo texto…"
                        val folder = File(context.cacheDir, "bookscan").apply { mkdirs() }
                        val photo = File(folder, "scan-${System.currentTimeMillis()}.jpg")
                        val options = ImageCapture.OutputFileOptions.Builder(photo).build()
                        imageCapture.takePicture(options, executor, object : ImageCapture.OnImageSavedCallback {
                            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                                try {
                                    val image = InputImage.fromFilePath(context, android.net.Uri.fromFile(photo))
                                    com.google.mlkit.vision.text.TextRecognition
                                        .getClient(com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS)
                                        .process(image)
                                        .addOnSuccessListener { result ->
                                            previewView.post {
                                                scanning = false
                                                message = if (result.text.isBlank()) "No se reconoció texto. Prueba otra vez con más luz."
                                                    else "Texto reconocido correctamente."
                                                onTextRecognized(result.text)
                                            }
                                        }
                                        .addOnFailureListener { error ->
                                            previewView.post { scanning = false; message = "Error OCR: ${error.localizedMessage}" }
                                        }
                                } catch (e: Exception) {
                                    previewView.post { scanning = false; message = "No se pudo leer la captura." }
                                }
                            }
                            override fun onError(exception: ImageCaptureException) {
                                previewView.post { scanning = false; message = "Error al capturar: ${exception.message}" }
                            }
                        })
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38D9C5), contentColor = Color(0xFF101B2D)),
                    shape = RoundedCornerShape(14.dp)
                ) { Text("Capturar y leer ISBN / texto") }
            }
        }
    }
}
