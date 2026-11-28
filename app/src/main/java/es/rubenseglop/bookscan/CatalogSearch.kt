package es.rubenseglop.bookscan

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

private data class CatalogBook(
    val title: String,
    val authors: String,
    val year: String,
    val source: String,
    val url: String,
    val description: String
)

@Composable
fun BookScanCatalogCard(query: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var books by remember { mutableStateOf<List<CatalogBook>>(emptyList()) }
    var message by remember { mutableStateOf("Busca en Open Library y Google Books para identificar ediciones.") }
    var loading by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Button(
            onClick = {
                scope.launch {
                    loading = true
                    message = "Consultando catálogos bibliográficos…"
                    books = emptyList()
                    try {
                        val found = withContext(Dispatchers.IO) { queryCatalogs(query.trim()) }
                        books = found
                        message = if (found.isEmpty()) "No se encontraron coincidencias. Prueba con menos palabras o con el ISBN."
                            else "Coincidencias encontradas: " + found.size + ". Comprueba título, autor y edición."
                    } catch (e: Exception) {
                        message = "Error de búsqueda: " + (e.localizedMessage ?: "comprueba la conexión")
                    } finally {
                        loading = false
                    }
                }
            },
            enabled = query.isNotBlank() && !loading,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (loading) CircularProgressIndicator()
            else Text("Buscar en catálogos bibliográficos")
        }
        Text(message, color = Color(0xFF9BAAC0), style = MaterialTheme.typography.bodySmall)
        books.forEach { book ->
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1B2A40)),
                modifier = Modifier.fillMaxWidth().clickable {
                    context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(book.url)))
                }
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(book.title, color = Color.White, style = MaterialTheme.typography.titleSmall)
                    if (book.authors.isNotBlank()) Text(book.authors, color = Color(0xFF38D9C5))
                    Text(listOf(book.source, book.year).filter { it.isNotBlank() }.joinToString(" · "),
                        color = Color(0xFF9BAAC0), style = MaterialTheme.typography.labelSmall)
                    if (book.description.isNotBlank()) Text(book.description, color = Color(0xFF9BAAC0),
                        style = MaterialTheme.typography.bodySmall, maxLines = 3)
                    Text("Abrir ficha del libro ↗", color = Color(0xFF38D9C5), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

private fun queryCatalogs(query: String): List<CatalogBook> {
    val encoded = URLEncoder.encode(query, "UTF-8")
    val output = mutableListOf<CatalogBook>()
    val isbn = query.replace(Regex("[^0-9Xx]"), "")
    val isIsbn = isbn.length == 10 || isbn.length == 13
    val openUrl = if (isIsbn) "https://openlibrary.org/search.json?isbn=" + encoded + "&limit=8"
        else "https://openlibrary.org/search.json?q=" + encoded + "&limit=8"
    val open = getCatalogJson(openUrl)
    val docs = open.optJSONArray("docs")
    if (docs != null) {
        for (i in 0 until docs.length()) {
            val item = docs.optJSONObject(i) ?: continue
            val key = item.optString("key")
            if (key.isBlank()) continue
            output.add(CatalogBook(
                item.optString("title"),
                strings(item.optJSONArray("author_name")),
                item.optString("first_publish_year"),
                "Open Library",
                "https://openlibrary.org" + key,
                ""
            ))
        }
    }
    val googleQuery = if (isIsbn) "isbn:" + encoded else encoded
    val google = getCatalogJson("https://www.googleapis.com/books/v1/volumes?q=" + googleQuery + "&maxResults=8")
    val items = google.optJSONArray("items")
    if (items != null) {
        for (i in 0 until items.length()) {
            val info = items.optJSONObject(i)?.optJSONObject("volumeInfo") ?: continue
            val link = info.optString("infoLink").ifBlank { "https://books.google.com/" }
            output.add(CatalogBook(
                info.optString("title"),
                strings(info.optJSONArray("authors")),
                info.optString("publishedDate").take(4),
                "Google Books",
                link,
                info.optString("description")
            ))
        }
    }
    return output.filter { it.title.isNotBlank() && it.url.startsWith("https://") }
        .distinctBy { (it.title + it.authors).lowercase(Locale.ROOT) }.take(12)
}

private fun getCatalogJson(address: String): JSONObject {
    val connection = URL(address).openConnection() as HttpURLConnection
    connection.connectTimeout = 12000
    connection.readTimeout = 15000
    connection.setRequestProperty("User-Agent", "BookScan-Android")
    connection.setRequestProperty("Accept", "application/json")
    return try {
        val code = connection.responseCode
        if (code !in 200..299) throw IllegalStateException("HTTP " + code)
        JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
    } finally {
        connection.disconnect()
    }
}

private fun strings(array: org.json.JSONArray?): String {
    if (array == null) return ""
    return (0 until array.length()).map { array.optString(it) }.filter { it.isNotBlank() }.joinToString(", ")
}
