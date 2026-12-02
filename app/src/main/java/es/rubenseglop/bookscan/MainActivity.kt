package es.rubenseglop.bookscan

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private val Navy = Color(0xFF101B2D)
private val Panel = Color(0xFF1B2A40)
private val Mint = Color(0xFF38D9C5)
private val Muted = Color(0xFF9BAAC0)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { BookScanScreen() }
    }
}

@Composable
private fun BookScanScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val libraryPrefs = remember { context.getSharedPreferences("bookscan_library", android.content.Context.MODE_PRIVATE) }
    var savedBooks by remember { mutableStateOf(libraryPrefs.getStringSet("books", emptySet())?.toList()?.sorted() ?: emptyList()) }
    var searchText by remember { mutableStateOf("") }
    var recognizedText by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Escanea un libro con la cámara o importa una fotografía") }
    var busy by remember { mutableStateOf(false) }
    var showLiveCamera by remember { mutableStateOf(false) }

    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) showLiveCamera = true else status = "Necesitas permitir el acceso a la cámara para escanear."
    }
    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            busy = true
            status = "Leyendo fotografía…"
            scope.launch {
                try {
                    val extracted = withContext(Dispatchers.IO) {
                        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                            .process(InputImage.fromFilePath(context, uri)).await().text
                    }
                    recognizedText = extracted
                    searchText = detectIsbn(extracted).ifBlank { suggestSearchText(extracted) }
                    status = if (extracted.isBlank()) "No se reconoció texto. Prueba otra imagen más nítida."
                        else "Fotografía procesada. Revisa el texto antes de buscar."
                } catch (e: Exception) {
                    status = "No se pudo leer la fotografía: ${e.localizedMessage ?: "error"}"
                } finally { busy = false }
            }
        }
    }

    if (showLiveCamera) {
        BookScanLiveCamera(
            onTextRecognized = { extracted ->
                recognizedText = extracted
                searchText = detectIsbn(extracted).ifBlank { suggestSearchText(extracted) }
                status = if (extracted.isBlank()) "No se reconoció texto en la captura."
                    else "Escaneo completado. Revisa los datos."
                showLiveCamera = false
            },
            onBarcodeRecognized = { isbn ->
                searchText = isbn
                status = "ISBN leído del código de barras. Ya puedes consultar los catálogos."
                showLiveCamera = false
            },
            onClose = { showLiveCamera = false }
        )
        return
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Mint, onPrimary = Navy, background = Navy, surface = Panel,
        onSurface = Color(0xFFF5F7FF), secondary = Mint
    )) {
        Surface(modifier = Modifier.fillMaxSize(), color = Navy) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(shape = RoundedCornerShape(18.dp), color = Panel, modifier = Modifier.size(58.dp)) {
                        Icon(Icons.Rounded.AutoStories, contentDescription = null, tint = Mint,
                            modifier = Modifier.padding(13.dp).fillMaxSize())
                    }
                    Column {
                        Text("BOOKSCAN", color = Color.White, fontWeight = FontWeight.Black,
                            style = MaterialTheme.typography.headlineSmall)
                        Text("Del escaparate a tu biblioteca", color = Muted)
                    }
                }

                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp)) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("1 · Escanea tu libro", color = Color.White, fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleLarge)
                        Text("Apunta al código de barras para detectar el ISBN en directo o captura la portada para reconocer el texto.",
                            color = Muted)
                        Button(
                            onClick = { cameraPermission.launch(Manifest.permission.CAMERA) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Navy),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = null)
                            Text("  Abrir escáner con cámara", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = { galleryPicker.launch("image/*") },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF34445B), contentColor = Color.White),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.Image, contentDescription = null)
                            Text("  Importar fotografía de galería")
                        }
                    }
                }

                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp)) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("2 · Comprueba el resultado", color = Color.White, fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleLarge)
                        OutlinedTextField(
                            value = searchText, onValueChange = { searchText = it },
                            modifier = Modifier.fillMaxWidth(), label = { Text("Título, autor o ISBN") },
                            placeholder = { Text("El ISBN o texto reconocido aparecerá aquí") },
                            minLines = 2, shape = RoundedCornerShape(14.dp)
                        )
                        if (busy) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Mint, strokeWidth = 2.dp)
                                Text(status, color = Muted)
                            }
                        } else Text(status, color = Muted, style = MaterialTheme.typography.bodySmall)
                        if (recognizedText.isNotBlank()) {
                            HorizontalDivider(color = Color(0xFF34445B))
                            Text("Texto detectado", color = Mint, fontWeight = FontWeight.SemiBold)
                            Text(recognizedText, color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                Button(
                    onClick = {
                        val entry = searchText.trim()
                        if (entry.isNotBlank() && entry !in savedBooks) {
                            savedBooks = (savedBooks + entry).sorted()
                            libraryPrefs.edit().putStringSet("books", savedBooks.toSet()).apply()
                            status = "Añadido a Mi biblioteca."
                        } else if (entry in savedBooks) status = "Este libro ya está en tu biblioteca."
                    },
                    enabled = searchText.isNotBlank() && !busy,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF34445B), contentColor = Color.White),
                    shape = RoundedCornerShape(15.dp)
                ) { Text("＋  Guardar en mi biblioteca") }
                if (savedBooks.isNotEmpty()) {
                    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("MI BIBLIOTECA · ${savedBooks.size}", color = Mint, fontWeight = FontWeight.Bold)
                            savedBooks.take(30).forEach { book ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(book, color = Color.White, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                                    TextButton(onClick = {
                                        savedBooks = savedBooks.filterNot { it == book }
                                        libraryPrefs.edit().putStringSet("books", savedBooks.toSet()).apply()
                                    }) { Text("Quitar", color = Muted) }
                                }
                            }
                            if (savedBooks.size > 30) Text("Se muestran los primeros 30 títulos.", color = Muted, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                Button(
                    onClick = { openSearch(context, searchText, true) },
                    enabled = searchText.isNotBlank() && !busy,
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Navy),
                    shape = RoundedCornerShape(15.dp)
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null)
                    Text("  Buscar en ePubLibre", fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = { openSearch(context, searchText, false) },
                    enabled = searchText.isNotBlank() && !busy,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Panel, contentColor = Color.White),
                    shape = RoundedCornerShape(15.dp)
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null)
                    Text("  Buscar también en toda la web")
                }
                Text("La búsqueda abre resultados web; BookScan no descarga libros automáticamente.",
                    color = Muted, style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.height(8.dp))
                BookScanCatalogCard(searchText)
                BookScanUpdateCard(context)
                Text("BOOKSCAN · " + BuildConfig.VERSION_NAME, color = Color(0xFF64748B),
                    style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

private fun detectIsbn(raw: String): String {
    val matches = Regex("(?<![0-9])(?:97[89])?[0-9][0-9Xx \\-]{8,18}[0-9Xx](?![0-9])").findAll(raw)
    return matches.map { it.value.replace(Regex("[^0-9Xx]"), "").uppercase() }
        .firstOrNull { it.length == 10 || it.length == 13 }.orEmpty()
}

private fun suggestSearchText(raw: String): String {
    val lines = raw.lines().map { it.trim() }.filter { it.length >= 3 }
        .filterNot { it.contains("ISBN", ignoreCase = true) }
        .filterNot { it.contains("©") || it.contains("copyright", ignoreCase = true) }
        .filterNot { it.matches(Regex("[0-9\\- ]{8,}")) }
    return lines.take(4).joinToString(" ").take(180)
}

private fun openSearch(context: android.content.Context, query: String, catalogOnly: Boolean) {
    if (catalogOnly) {
        context.startActivity(
            Intent(context, EpublibreSearchActivity::class.java)
                .putExtra(EpublibreSearchActivity.EXTRA_QUERY, query.trim())
        )
    } else {
        val url = "https://www.google.com/search?q=" + Uri.encode(query.trim())
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}
