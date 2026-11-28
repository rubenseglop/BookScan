package es.rubenseglop.bookscan

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject

/**
 * Official ePubLibre catalogue rendered in its own WebView.
 *
 * Search uses the site's own POST form, preserving its CSRF token and
 * the site's own filtering/session behavior. BookScan does not scrape
 * or proxy book files.
 */
class EpublibreSearchActivity : Activity() {
    private lateinit var webView: WebView
    private lateinit var progress: ProgressBar
    private var searchSubmitted = false
    private var searchTerm: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        searchTerm = intent.getStringExtra(EXTRA_QUERY).orEmpty().trim()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(android.graphics.Color.rgb(16, 27, 45))
        }
        val header = TextView(this).apply {
            text = "‹   ePubLibre · Catálogo oficial"
            textSize = 18f
            setTextColor(android.graphics.Color.WHITE)
            setPadding(20, 18, 16, 18)
            setOnClickListener { finish() }
        }
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
            setVisibility(View.GONE)
        }
        webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadsImagesAutomatically = true
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.userAgentString = settings.userAgentString + " BookScan/1.2.1"
            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                    progress.setVisibility(View.VISIBLE)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    progress.setVisibility(View.GONE)
                    if (!searchSubmitted && searchTerm.isNotBlank() &&
                        url?.startsWith("https://www.epublibre.org/catalogo/index") == true) {
                        searchSubmitted = true
                        val quoted = JSONObject.quote(searchTerm)
                        view?.evaluateJavascript(
                            "(function(){var i=document.querySelector('input[name=\\\"bus\\\"]');" +
                                "if(!i){return 'search-field-not-found';}" +
                                "i.value=$quoted;var f=i.form;" +
                                "if(f){f.submit();return 'submitted';}" +
                                "return 'search-form-not-found';})()",
                            null
                        )
                    }
                }

                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val uri = request?.url ?: return false
                    val scheme = uri.scheme.orEmpty()
                    val host = uri.host.orEmpty()
                    if (scheme == "https" && (host == "epublibre.org" || host == "www.epublibre.org" || host.endsWith(".epublibre.org"))) {
                        return false
                    }
                    if (scheme == "http" && host.endsWith("epublibre.org")) {
                        view?.loadUrl("https://" + uri.host + uri.path + (uri.query?.let { "?$it" } ?: ""))
                        return true
                    }
                    if (scheme == "magnet") {
                        Toast.makeText(this@EpublibreSearchActivity,
                            "ePubLibre utiliza enlaces magnet. BookScan no descarga ni gestiona esos archivos.",
                            Toast.LENGTH_LONG).show()
                        return true
                    }
                    return true
                }
            }
        }

        root.addView(header, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        root.addView(progress, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 4
        ))
        root.addView(webView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        setContentView(root)
        webView.loadUrl("https://www.epublibre.org/catalogo/index")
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
