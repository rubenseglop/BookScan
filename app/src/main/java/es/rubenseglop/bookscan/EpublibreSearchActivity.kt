package es.rubenseglop.bookscan

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import org.json.JSONObject
import java.text.Normalizer

/**
 * Official ePubLibre catalogue rendered in its own WebView.
 * Search is submitted through the catalogue's own form/session.
 */
class EpublibreSearchActivity : Activity() {
    private lateinit var webView: WebView
    private lateinit var searchInput: EditText
    private var searchSubmitted = false
    private var pageReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val initialQuery = intent.getStringExtra(EXTRA_QUERY).orEmpty().trim()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(android.graphics.Color.rgb(16, 27, 45))
            setPadding(12, 8, 12, 0)
        }
        val header = TextView(this).apply {
            text = "‹   ePubLibre · Catálogo oficial"
            textSize = 18f
            setTextColor(android.graphics.Color.WHITE)
            setPadding(8, 12, 8, 12)
            setOnClickListener { finish() }
        }
        val searchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        searchInput = EditText(this).apply {
            setSingleLine(true)
            textSize = 16f
            setTextColor(android.graphics.Color.WHITE)
            setHintTextColor(android.graphics.Color.LTGRAY)
            hint = "Título, autor o ISBN"
            setText(initialQuery)
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    submitSearch()
                    true
                } else false
            }
        }
        val searchButton = TextView(this).apply {
            text = "BUSCAR"
            textSize = 14f
            setTextColor(android.graphics.Color.rgb(16, 27, 45))
            setPadding(16, 14, 16, 14)
            setBackgroundColor(android.graphics.Color.rgb(56, 217, 197))
            setOnClickListener { submitSearch() }
        }
        searchRow.addView(searchInput, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        searchRow.addView(searchButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadsImagesAutomatically = true
            settings.javaScriptCanOpenWindowsAutomatically = false
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    pageReady = url?.contains("epublibre.org") == true
                    if (!searchSubmitted && initialQuery.isNotBlank() && pageReady) {
                        // Give the catalogue scripts time to finish building its search form.
                        view?.postDelayed({ submitSearch() }, 600)
                    }
                }

                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val uri = request?.url ?: return false
                    val scheme = uri.scheme.orEmpty()
                    val host = uri.host.orEmpty()
                    if (scheme == "https" && (host == "epublibre.org" || host == "www.epublibre.org" || host.endsWith(".epublibre.org"))) {
                        return false
                    }
                    if (scheme == "http" && (host == "epublibre.org" || host.endsWith(".epublibre.org"))) {
                        view?.loadUrl("https://" + uri.host + uri.path + (uri.query?.let { "?$it" } ?: ""))
                        return true
                    }
                    if (scheme.equals("magnet", ignoreCase = true)) {
                        openMagnetLink(uri.toString())
                        return true
                    }
                    return true
                }
            }
        }

        root.addView(header)
        root.addView(searchRow)
        root.addView(webView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        setContentView(root)
        webView.loadUrl("https://www.epublibre.org/catalogo/index")
    }

    /**
     * Delegate magnet links to an installed torrent client without leaving
     * the ePubLibre WebView. The chooser lets the user pick their preferred app.
     */
    private fun openMagnetLink(magnetUri: String) {
        val magnetIntent = Intent(Intent.ACTION_VIEW).apply {
            data = android.net.Uri.parse(magnetUri)
        }

        if (magnetIntent.resolveActivity(packageManager) == null) {
            Toast.makeText(
                this,
                "No hay ninguna aplicación compatible con enlaces magnet instalada.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        try {
            startActivity(Intent.createChooser(magnetIntent, "Abrir enlace con"))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(
                this,
                "No se ha podido abrir el enlace. Comprueba que tienes un cliente torrent instalado.",
                Toast.LENGTH_LONG
            ).show()
        } catch (_: SecurityException) {
            Toast.makeText(
                this,
                "Android no permite abrir este enlace con las aplicaciones disponibles.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun submitSearch() {
        val term = Normalizer.normalize(searchInput.text.toString().trim(), Normalizer.Form.NFC)
        if (term.isBlank()) {
            Toast.makeText(this, "Escribe un título, autor o ISBN.", Toast.LENGTH_SHORT).show()
            return
        }
        if (!pageReady) {
            Toast.makeText(this, "El catálogo todavía está cargando.", Toast.LENGTH_SHORT).show()
            return
        }
        val quoted = JSONObject.quote(term)
        val script = """
            (function() {
              var fields = Array.from(document.querySelectorAll('input')).filter(function(e) {
                var type = (e.type || 'text').toLowerCase();
                var p = (e.placeholder || '').toLowerCase();
                var visible = !!(e.getClientRects().length && e.offsetWidth && e.offsetHeight);
                return visible && (type === 'text' || type === 'search') &&
                  (p.indexOf('título') >= 0 || p.indexOf('titulo') >= 0 ||
                   p.indexOf('autor') >= 0 || p.indexOf('colección') >= 0 ||
                   p.indexOf('coleccion') >= 0 || (e.name || '').toLowerCase() === 'bus');
              });
              var input = fields.find(function(e) {
                return /t[ií]tulo|autor|colecci[oó]n/i.test(e.placeholder || '');
              }) || fields.find(function(e) { return (e.name || '').toLowerCase() === 'bus'; });
              if (!input) return 'search-field-not-found';
              var form = input.form;
              if (!form) return 'search-form-not-found';
              input.focus();
              input.value = $quoted;
              input.dispatchEvent(new Event('input', { bubbles: true }));
              input.dispatchEvent(new Event('change', { bubbles: true }));
              var submit = form.querySelector('button[type="submit"],input[type="submit"],button:not([type])');
              if (submit) submit.click();
              else if (typeof form.requestSubmit === 'function') form.requestSubmit();
              else form.submit();
              return 'submitted';
            })();
        """.trimIndent()
        webView.evaluateJavascript(script) { result ->
            if (result?.contains("submitted") == true) {
                searchSubmitted = true
            } else {
                Toast.makeText(this, "No he encontrado el buscador del catálogo. Usa el buscador de esta barra para reintentar.", Toast.LENGTH_LONG).show()
            }
        }
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (::webView.isInitialized && webView.canGoBack()) webView.goBack() else finish()
    }

    override fun onDestroy() {
        if (::webView.isInitialized) {
            webView.stopLoading()
            webView.destroy()
        }
        super.onDestroy()
    }

    companion object {
        const val EXTRA_QUERY = "epublibre_query"
    }
}
