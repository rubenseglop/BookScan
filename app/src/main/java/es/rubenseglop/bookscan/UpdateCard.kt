package es.rubenseglop.bookscan

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val UpdateMint = Color(0xFF38D9C5)
private val UpdatePanel = Color(0xFF1B2A40)
private val UpdateMuted = Color(0xFF9BAAC0)

@Composable
fun BookScanUpdateCard(context: Context) {
    val scope = rememberCoroutineScope()
    var update by remember { mutableStateOf<BookScanUpdate?>(null) }
    var status by remember { mutableStateOf("Comprobando GitHub…") }
    var checking by remember { mutableStateOf(false) }
    var installing by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableStateOf(0f) }
    var downloadedBytes by remember { mutableStateOf(0L) }
    var totalBytes by remember { mutableStateOf(-1L) }
    var showUpdateDialog by remember { mutableStateOf(false) }

    suspend fun check() {
        checking = true
        status = "Comprobando actualizaciones…"
        try {
            update = withContext(Dispatchers.IO) { checkBookScanUpdate(BuildConfig.VERSION_NAME) }
            status = if (update == null) "BookScan está actualizado (v" + BuildConfig.VERSION_NAME + ")." else "Hay una nueva versión disponible."
        } catch (e: Exception) {
            status = "No se pudo comprobar: " + (e.localizedMessage ?: "sin conexión")
        } finally {
            checking = false
        }
    }

    LaunchedEffect(Unit) { check() }
    LaunchedEffect(update) { if (update != null) showUpdateDialog = true }


    if (showUpdateDialog) {
        update?.let { available ->
            AlertDialog(
                onDismissRequest = { showUpdateDialog = false },
                title = { Text("Nueva versión disponible") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("BookScan v${available.version} ya está disponible.")
                        if (available.notes.isNotBlank()) Text(available.notes.take(700), color = UpdateMuted, style = MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = {
                    TextButton(enabled = !installing, onClick = {
                        showUpdateDialog = false
                        scope.launch {
                            installing = true
                            try {
                                installBookScanUpdate(context, available.apkUrl) { downloaded, total ->
                                    scope.launch {
                                        downloadedBytes = downloaded
                                        totalBytes = total
                                        if (total > 0) downloadProgress = downloaded.toFloat() / total * 100f
                                    }
                                }
                                status = "APK descargada. Confirma la instalación en Android."
                            } catch (e: Exception) {
                                status = e.localizedMessage ?: "No se pudo iniciar la instalación."
                            } finally { installing = false }
                        }
                    }) { Text("Actualizar") }
                },
                dismissButton = { TextButton(onClick = { showUpdateDialog = false }) { Text("Más tarde") } }
            )
        }
    }

    Card(colors = CardDefaults.cardColors(containerColor = UpdatePanel)) {
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = UpdateMint)
                Text("Actualizaciones", color = Color.White, style = MaterialTheme.typography.titleMedium)
            }
            Text(status, color = UpdateMuted, style = MaterialTheme.typography.bodySmall)
            if (installing) {
                if (totalBytes > 0) {
                    androidx.compose.material3.LinearProgressIndicator(progress = downloadProgress / 100f, modifier = Modifier.fillMaxWidth())
                    Text("${downloadProgress.toInt()} % · ${"%.1f".format(downloadedBytes / 1048576f)} / ${"%.1f".format(totalBytes / 1048576f)} MB", color = UpdateMuted, style = MaterialTheme.typography.bodySmall)
                } else {
                    androidx.compose.material3.LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text("Descargando APK…", color = UpdateMuted, style = MaterialTheme.typography.bodySmall)
                }
            }
            update?.let { available ->
                Text("BookScan v" + available.version, color = UpdateMint, style = MaterialTheme.typography.titleSmall)
                if (available.notes.isNotBlank()) {
                    Text(available.notes.take(600), color = UpdateMuted, style = MaterialTheme.typography.bodySmall)
                }
                Button(
                    onClick = {
                        scope.launch {
                            installing = true
                            try {
                                installBookScanUpdate(context, available.apkUrl)
                                status = "APK descargada. Confirma la instalación en Android."
                            } catch (e: Exception) {
                                status = e.localizedMessage ?: "No se pudo iniciar la instalación."
                            } finally {
                                installing = false
                            }
                        }
                    },
                    enabled = !installing,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = UpdateMint, contentColor = Color(0xFF101B2D))
                ) {
                    if (installing) CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color(0xFF101B2D))
                    else Icon(Icons.Rounded.Download, contentDescription = null)
                    Text("  Descargar e instalar")
                }
            }
            TextButton(onClick = { scope.launch { check() } }, enabled = !checking) {
                Text(if (checking) "Comprobando…" else "Buscar actualizaciones")
            }
        }
    }
}
