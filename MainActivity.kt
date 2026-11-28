package com.adboost.browser

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var webView: WebView
    private lateinit var addressBar: EditText
    private lateinit var progress: ProgressBar
    private lateinit var status: TextView
    private lateinit var rootLayout: LinearLayout

    // Guarda popups de anúncios (muitos ads abrem em nova janela)
    private var popupContainer: FrameLayout? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Ativa WebView debugging (útil para testar)
        WebView.setWebContentsDebuggingEnabled(true)

        rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
        }

        // ========== BARRA DE ENDEREÇO ==========
        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(8, 8, 8, 4)
        }

        addressBar = EditText(this).apply {
            hint = "Digite um endereço ou pesquise"
            singleLine = true
            textSize = 14f
            imeOptions = EditorInfo.IME_ACTION_GO
            setText("https://www.google.com")
        }
        toolbar.addView(addressBar, LinearLayout.LayoutParams(0, 48, 1f))

        val goButton = Button(this).apply {
            text = "Ir"
            setOnClickListener { loadAddress(addressBar.text.toString()) }
        }
        toolbar.addView(goButton)

        // ========== BOTÕES DE NAVEGAÇÃO ==========
        val navBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(4, 0, 4, 0)
        }

        fun navButton(label: String, action: () -> Unit): Button {
            return Button(this).apply {
                text = label
                setOnClickListener { action() }
            }
        }

        navBar.addView(navButton("Voltar") {
            if (::webView.isInitialized && webView.canGoBack()) webView.goBack()
        })
        navBar.addView(navButton("Avançar") {
            if (::webView.isInitialized && webView.canGoForward()) webView.goForward()
        })
        navBar.addView(navButton("Recarregar") {
            if (::webView.isInitialized) webView.reload()
        })
        navBar.addView(navButton("Limpar Cache") {
            if (::webView.isInitialized) {
                webView.clearCache(false) // limpa só HTTP cache, mantém cookies
                status.text = "Cache limpo (cookies mantidos)"
            }
        })

        // ========== PROGRESSO + STATUS ==========
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            visibility = View.GONE
        }

        status = TextView(this).apply {
            text = "Pronto — Modo Anúncios Máximo"
            textSize = 11f
            setPadding(8, 2, 8, 4)
            setTextColor(Color.DKGRAY)
        }

        // ========== WEBVIEW PRINCIPAL ==========
        webView = createAdFriendlyWebView()

        rootLayout.addView(toolbar)
        rootLayout.addView(navBar)
        rootLayout.addView(progress, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 4
        ))
        rootLayout.addView(status)
        rootLayout.addView(webView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        setContentView(rootLayout)

        // Carrega página inicial
        webView.loadUrl("https://www.google.com")
    }

    /**
     * Cria um WebView configurado para máxima compatibilidade com anúncios.
     */
    @SuppressLint("SetJavaScriptEnabled")
    private fun createAdFriendlyWebView(): WebView {
        return WebView(this).apply {
            settings.apply {
                // --- Essenciais para anúncios ---
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                loadsImagesAutomatically = true
                blockNetworkImage = false
                blockNetworkLoads = false

                // --- Cookies e storage ---
                // (os cookies de terceiros são configurados abaixo)

                // --- Comportamento de mídia e popups ---
                mediaPlaybackRequiresUserGesture = false  // autoplay de ads
                javaScriptCanOpenWindowsAutomatically = true
                setSupportMultipleWindows(true)           // permite popups de anúncios

                // --- Conteúdo misto e segurança relaxada ---
                mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                allowFileAccess = false
                allowContentAccess = true
                allowUniversalAccessFromFileURLs = false
                allowFileAccessFromFileURLs = false

                // --- Cache e performance ---
                cacheMode = WebSettings.LOAD_DEFAULT
                setSupportZoom(true)
                builtInZoomControls = true
                displayZoomControls = false
                loadWithOverviewMode = true
                useWideViewPort = true

                // --- User-Agent de Chrome real (mobile) ---
                // Muitos ad networks e sites bloqueiam o UA padrão do WebView
                userAgentString =
                    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

                // Safe Browsing pode bloquear anúncios agressivos → desligado
                safeBrowsingEnabled = false

                // Desativa o "force dark" e outros ajustes que podem atrapalhar
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    forceDark = WebSettings.FORCE_DARK_OFF
                }
            }

            // Cookies de terceiros — CRÍTICO para a maioria das redes de anúncios
            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(true)
            cookieManager.setAcceptThirdPartyCookies(this, true)
            cookieManager.flush()

            // Não intercepta NENHUM recurso (não bloqueia ads, scripts, iframes, pixels)
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    // Sempre deixa o WebView carregar (não abre Chrome externo)
                    return false
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                    progress.visibility = View.VISIBLE
                    status.text = "A carregar... (anúncios liberados)"
                    if (url != null) addressBar.setText(url)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    progress.visibility = View.GONE
                    status.text = "Página carregada — anúncios liberados"
                    if (url != null) addressBar.setText(url)

                    // Injeta script leve que tenta tornar anúncios visíveis
                    // (remove alguns CSS comuns de "display:none" em containers de ads)
                    injectAdVisibilityHelper(view)
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: android.webkit.WebResourceError?
                ) {
                    if (request?.isForMainFrame == true) {
                        status.text = "Erro ao carregar a página"
                    }
                }
            }

            // Suporte a popups / novas janelas (muitos anúncios usam isso)
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    progress.progress = newProgress
                    progress.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
                }

                override fun onCreateWindow(
                    view: WebView?,
                    isDialog: Boolean,
                    isUserGesture: Boolean,
                    resultMsg: android.os.Message?
                ): Boolean {
                    // Cria um WebView secundário para o popup do anúncio
                    val popup = createAdFriendlyWebView()
                    showPopup(popup)

                    val transport = resultMsg?.obj as? WebView.WebViewTransport
                    transport?.webView = popup
                    resultMsg?.sendToTarget()
                    return true
                }

                override fun onCloseWindow(window: WebView?) {
                    hidePopup()
                }
            }
        }
    }

    /**
     * Script leve que tenta forçar a visibilidade de containers de anúncios
     * que alguns sites escondem com CSS.
     * Não força cliques — apenas tenta deixar o anúncio visível.
     */
    private fun injectAdVisibilityHelper(view: WebView?) {
        val js = """
            (function() {
                try {
                    // Seletores comuns de containers de anúncios
                    var selectors = [
                        'iframe[id*="google_ads"]',
                        'iframe[src*="doubleclick"]',
                        'iframe[src*="googlesyndication"]',
                        'div[id*="ad-"]',
                        'div[class*="ad-"]',
                        'div[id*="ads"]',
                        'div[class*="ads"]',
                        'ins.adsbygoogle',
                        '[data-ad-client]',
                        '[data-ad-slot]'
                    ];
                    selectors.forEach(function(sel) {
                        document.querySelectorAll(sel).forEach(function(el) {
                            el.style.setProperty('display', 'block', 'important');
                            el.style.setProperty('visibility', 'visible', 'important');
                            el.style.setProperty('opacity', '1', 'important');
                            el.style.setProperty('height', 'auto', 'important');
                            el.style.setProperty('max-height', 'none', 'important');
                            el.style.setProperty('overflow', 'visible', 'important');
                        });
                    });
                } catch(e) {}
            })();
        """.trimIndent()

        view?.evaluateJavascript(js, null)
    }

    private fun showPopup(popup: WebView) {
        hidePopup() // fecha popup anterior se existir

        popupContainer = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#CC000000"))
            setPadding(24, 80, 24, 80)
            setOnClickListener { hidePopup() } // toque fora fecha
        }

        val closeBtn = Button(this).apply {
            text = "Fechar anúncio / popup"
            setOnClickListener { hidePopup() }
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
            addView(closeBtn)
            addView(popup, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            ))
        }

        popupContainer?.addView(container, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        // Adiciona por cima de tudo
        (rootLayout.parent as? ViewGroup)?.addView(popupContainer)
            ?: run {
                // fallback: adiciona no root
                val overlay = FrameLayout(this)
                setContentView(overlay)
                overlay.addView(rootLayout)
                overlay.addView(popupContainer)
            }
    }

    private fun hidePopup() {
        popupContainer?.let { container ->
            (container.parent as? ViewGroup)?.removeView(container)
        }
        popupContainer = null
    }

    private fun loadAddress(input: String) {
        val value = input.trim()
        if (value.isEmpty()) return

        val url = when {
            value.startsWith("https://") || value.startsWith("http://") -> value
            value.contains(".") && !value.contains(" ") -> "https://$value"
            else -> "https://www.google.com/search?q=" + android.net.Uri.encode(value)
        }
        webView.loadUrl(url)
    }

    @Deprecated("Deprecated in Android")
    override fun onBackPressed() {
        when {
            popupContainer != null -> hidePopup()
            ::webView.isInitialized && webView.canGoBack() -> webView.goBack()
            else -> super.onBackPressed()
        }
    }

    override fun onDestroy() {
        hidePopup()
        if (::webView.isInitialized) {
            webView.destroy()
        }
        super.onDestroy()
    }
}
