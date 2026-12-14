package br.com.antoniorafael.instatheft.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebMessageCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import br.com.antoniorafael.instatheft.data.WHATSAPP_AUDIO_BRIDGE
import br.com.antoniorafael.instatheft.data.WHATSAPP_AUDIO_SCRIPT
import br.com.antoniorafael.instatheft.data.WHATSAPP_PHOTO_MAX_BYTES
import br.com.antoniorafael.instatheft.data.WHATSAPP_WEB_ORIGIN
import br.com.antoniorafael.instatheft.data.isWhatsAppBrowserPhoto
import br.com.antoniorafael.instatheft.data.isWhatsAppCdnPhoto
import br.com.antoniorafael.instatheft.data.isWhatsAppWebPage
import br.com.antoniorafael.instatheft.data.whatsAppDesktopUserAgent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.IOException
import java.util.UUID
import kotlin.coroutines.resume

private const val PHOTO_MESSAGE_OBJECT = "InstatheftPhoto"

internal class WhatsAppBrowserView(
    context: Context,
    freshLoad: Boolean,
    private val diagnostics: WhatsAppWebDiagnostics?,
    private val onAudioMessage: (String) -> Unit,
    private val onLoadFailure: (WhatsAppBrowserView) -> Unit,
) : WebView(context) {
    private val canReadBrowserPhoto = WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)
    private var photoResponse: ((String) -> Unit)? = null
    private var injectDiagnosticsOnFinish = false
    private var injectAudioOnFinish = false

    init {
        // Sem isto o Compose cria a view com altura WRAP_CONTENT, e o WebView então força a altura do
        // layout da página a zero: 100vh e height: 100% viram 0 e o WhatsApp Web fica branco (cortado).
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        // Instagram sign-out clears the default WebView profile. Keep this session independent.
        WebViewCompat.setProfile(this, "WhatsAppWeb")
        // Mantém o renderizador com a prioridade do app mesmo fora da tela (vinculação por código).
        setRendererPriorityPolicy(RENDERER_PRIORITY_IMPORTANT, false)
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            userAgentString = whatsAppDesktopUserAgent(userAgentString)
            if (freshLoad) cacheMode = WebSettings.LOAD_NO_CACHE
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = true
            displayZoomControls = false
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) {
            // Match Chromium's client hints to the desktop view requested above.
            val desktopMetadata = UserAgentMetadata.Builder(WebSettingsCompat.getUserAgentMetadata(settings))
                .setPlatform("Linux")
                .setPlatformVersion("")
                .setModel("")
                .setMobile(false)
                .build()
            WebSettingsCompat.setUserAgentMetadata(settings, desktopMetadata)
        }

        if (canReadBrowserPhoto) {
            WebViewCompat.addWebMessageListener(this, PHOTO_MESSAGE_OBJECT, setOf(WHATSAPP_WEB_ORIGIN)) {
                _, message, _, isMainFrame, _ ->
                if (isMainFrame) message.data?.let { photoResponse?.invoke(it) }
            }
        }
        if (canReadBrowserPhoto) {
            val origins = setOf(WHATSAPP_WEB_ORIGIN)
            WebViewCompat.addWebMessageListener(this, WHATSAPP_AUDIO_BRIDGE, origins) { _, message, _, isMainFrame, _ ->
                if (isMainFrame && message.type == WebMessageCompat.TYPE_STRING) message.data?.let(onAudioMessage)
            }
            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                WebViewCompat.addDocumentStartJavaScript(this, WHATSAPP_AUDIO_SCRIPT, origins)
            } else {
                injectAudioOnFinish = true
            }
        }
        if (diagnostics != null) enableDiagnostics(diagnostics, freshLoad)

        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val blocked = request.isForMainFrame && !isWhatsAppWebPage(request.url.toString())
                if (blocked) diagnostics?.record("navigation blocked outside WhatsApp Web")
                return blocked
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                diagnostics?.record("main-page load started")
                if (url != null && !isWhatsAppWebPage(url)) {
                    diagnostics?.record("main-page load stopped outside WhatsApp Web")
                    view.stopLoading()
                    onLoadFailure(this@WhatsAppBrowserView)
                }
            }

            override fun onPageFinished(view: WebView, url: String?) {
                if (!isWhatsAppWebPage(url.orEmpty())) return
                diagnostics?.record("main-page document loaded")
                if (injectAudioOnFinish) view.evaluateJavascript(WHATSAPP_AUDIO_SCRIPT, null)
                if (injectDiagnosticsOnFinish) view.evaluateJavascript(WHATSAPP_DIAGNOSTIC_SCRIPT, null)
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                diagnostics?.record("${diagnosticTarget(request)} network error ${error.errorCode}")
                if (request.isForMainFrame) onLoadFailure(this@WhatsAppBrowserView)
            }

            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                diagnostics?.record("${diagnosticTarget(request)} HTTP ${response.statusCode}")
                if (request.isForMainFrame) onLoadFailure(this@WhatsAppBrowserView)
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                diagnostics?.record("renderer stopped crashed=${detail.didCrash()}")
                onLoadFailure(this@WhatsAppBrowserView)
                return true
            }
        }
    }

    private fun enableDiagnostics(log: WhatsAppWebDiagnostics, freshLoad: Boolean) {
        log.record("WebView opened no-cache=$freshLoad")
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_AUTHENTICATION)) {
            log.record("WebView authentication support level ${WebSettingsCompat.getWebAuthenticationSupport(settings)}")
        } else {
            log.record("WebView authentication setting unavailable")
        }
        if (canReadBrowserPhoto) {
            val origins = setOf(WHATSAPP_WEB_ORIGIN)
            WebViewCompat.addWebMessageListener(this, WHATSAPP_DIAGNOSTIC_BRIDGE, origins) { _, message, _, main, _ ->
                if (main && message.type == WebMessageCompat.TYPE_STRING) {
                    message.data?.let(log::recordBrowserEvent)
                }
            }
            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                WebViewCompat.addDocumentStartJavaScript(this, WHATSAPP_DIAGNOSTIC_SCRIPT, origins)
            } else {
                injectDiagnosticsOnFinish = true
            }
        }
        webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                whatsappConsoleCategory(message.message())?.let { log.record("browser console $it") }
                return true
            }
        }
    }

    private fun diagnosticTarget(request: WebResourceRequest): String = when {
        request.isForMainFrame -> "main-page"
        isWhatsAppWebPage(request.url.toString()) -> "WhatsApp Web resource"
        isWhatsAppCdnPhoto(request.url.toString()) -> "WhatsApp CDN resource"
        else -> "external resource"
    }

    suspend fun awaitInteractivePage() {
        while (!hasInteractivePage()) delay(500)
        suspendCancellableCoroutine { continuation ->
            postVisualStateCallback(0, object : VisualStateCallback() {
                override fun onComplete(requestId: Long) {
                    if (continuation.isActive) continuation.resume(Unit)
                }
            })
        }
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        diagnostics?.record("page interactive and rendered")
        diagnostics?.let { log -> describeLayout()?.let { log.record("page layout $it") } }
    }

    /** Registra o layout de novo alguns segundos depois (ex.: quando o QR dá lugar às conversas). */
    suspend fun reportLayoutLater() {
        val log = diagnostics ?: return
        for (wait in listOf(4_000L, 10_000L)) {
            delay(wait)
            describeLayout()?.let { log.record("page layout later $it") }
        }
    }

    /** Resumo do layout para o diagnóstico: só rótulos fixos e números, nunca conteúdo da página. */
    private suspend fun describeLayout(): String? = suspendCancellableCoroutine { continuation ->
        evaluateJavascript(
            """
            (() => {
                const app = document.getElementById('app');
                const old = app?.querySelector('.app-wrapper-web');
                const wrapper = old || (app?.firstElementChild?.tagName === 'DIV' ? app.firstElementChild : null);
                const ratio = value => {
                    const r = value / Math.max(window.innerHeight, 1);
                    return r < 0.1 ? 'zero' : r < 1.5 ? 'screen' : r < 4 ? 'tall' : 'very tall';
                };
                const page = Math.max(document.documentElement.scrollHeight, document.body?.scrollHeight || 0);
                const vv = window.visualViewport;
                // Quantos elementos com texto ou imagem estão de fato na área visível (só a contagem).
                let text = 0, media = 0;
                const left = vv ? vv.offsetLeft : 0, top = vv ? vv.offsetTop : 0;
                const right = left + (vv ? vv.width : window.innerWidth), bottom = top + (vv ? vv.height : window.innerHeight);
                for (const node of document.querySelectorAll('#app span, #app div, #app img, #app canvas, #app svg')) {
                    if (text > 99 && media > 99) break;
                    const rect = node.getBoundingClientRect();
                    if (rect.width < 2 || rect.height < 2 || rect.right <= left || rect.bottom <= top ||
                        rect.left >= right || rect.top >= bottom) continue;
                    const style = window.getComputedStyle(node);
                    if (style.visibility !== 'visible' || style.opacity === '0') continue;
                    if (/^(IMG|CANVAS|svg)$/.test(node.tagName)) media++;
                    else if (node.childElementCount === 0 && node.textContent.trim()) text++;
                }
                const center = document.elementFromPoint(window.innerWidth / 2, window.innerHeight / 2);
                const centerRect = center?.getBoundingClientRect();
                return [
                    'wrapper ' + (old ? 'old' : wrapper ? 'new' : 'none'),
                    'height ' + (wrapper ? ratio(wrapper.getBoundingClientRect().height) : 'none'),
                    'document ' + ratio(page),
                    'scrolled ' + (window.scrollY > 0 ? 'yes' : 'no'),
                    'repaired ' + (document.documentElement.hasAttribute('data-instatheft-viewport-repair') ? 'yes' : 'no'),
                    'vh ' + (window.__instatheftVhFixed === true ? 'fixed' : 'native'),
                    'size ' + Math.round(window.innerWidth) + 'x' + Math.round(window.innerHeight),
                    'root ' + ratio(document.documentElement.clientHeight),
                    'zoom ' + (vv ? vv.scale.toFixed(2) : 'none'),
                    'offset ' + Math.round(left) + 'x' + Math.round(top),
                    'texts ' + Math.min(text, 99),
                    'media ' + Math.min(media, 99),
                    'center ' + (center ? center.tagName.toLowerCase() + ' ' + Math.round(centerRect.width) + 'x' + Math.round(centerRect.height) : 'none'),
                ].join(', ');
            })();
            """.trimIndent(),
        ) { result ->
            val text = result?.removeSurrounding("\"")?.takeIf { Regex("[a-z0-9 ,.]{1,300}").matches(it) }
            if (continuation.isActive) continuation.resume(text)
        }
    }

    private suspend fun hasInteractivePage(): Boolean {
        if (!isWhatsAppWebPage(url.orEmpty())) return false
        return suspendCancellableCoroutine { continuation ->
            // The main document can finish before the site's scripts render the login or chat UI.
            evaluateJavascript(
                """
                (() => {
                    if (document.readyState === 'loading') return false;
                    const root = document.documentElement;
                    const app = document.getElementById('app');
                    // Até 2026 o conteúdo ficava em .app-wrapper-web; o layout novo (classes geradas) usa
                    // o primeiro <div> dentro de #app.
                    const findWrapper = () => app?.querySelector('.app-wrapper-web') ||
                        (app?.firstElementChild?.tagName === 'DIV' ? app.firstElementChild : null);
                    let wrapper = findWrapper();
                    if (!root.hasAttribute('data-instatheft-vh')) {
                        // O layout novo do WhatsApp usa height: 100vh. Em alguns WebViews o vh vale 0 e a página
                        // fica branca. Se uma sonda de 100vh medir quase zero, troca vh pela altura real em px
                        // nas regras de CSS da página (guardando o valor original para recalcular).
                        root.setAttribute('data-instatheft-vh', '');
                        const unit = /(-?\d*\.?\d+)(?:d|s|l)?vh\b/g;
                        const originals = new WeakMap();
                        const vhBroken = () => {
                            const probe = document.createElement('div');
                            probe.style.cssText = 'position:absolute;top:0;left:0;width:1px;height:100vh;visibility:hidden;pointer-events:none';
                            root.appendChild(probe);
                            const height = probe.getBoundingClientRect().height;
                            probe.remove();
                            return height < window.innerHeight * 0.5;
                        };
                        const rewrite = rules => {
                            const px = window.innerHeight / 100;
                            for (const rule of rules) {
                                if (rule.cssRules) rewrite(rule.cssRules);
                                const style = rule.style;
                                if (!style) continue;
                                let saved = originals.get(rule);
                                for (let index = 0; index < style.length; index++) {
                                    const name = style[index];
                                    const value = saved?.[name] ?? style.getPropertyValue(name);
                                    unit.lastIndex = 0;
                                    if (!unit.test(value)) continue;
                                    if (!saved) { saved = {}; originals.set(rule, saved); }
                                    saved[name] = value;
                                    unit.lastIndex = 0;
                                    const fixed = value.replace(unit, (_, amount) => (parseFloat(amount) * px) + 'px');
                                    style.setProperty(name, fixed, style.getPropertyPriority(name));
                                }
                            }
                        };
                        let signature = '';
                        const sync = () => {
                            if (window.innerHeight < 1) return;
                            let count = 0;
                            for (const sheet of document.styleSheets) {
                                try { count += sheet.cssRules.length; } catch (_) {}
                            }
                            const next = count + ':' + window.innerHeight;
                            if (next === signature) return;
                            const fixedBefore = window.__instatheftVhFixed === true;
                            if (!fixedBefore && !vhBroken()) { signature = next; return; }
                            signature = next;
                            window.__instatheftVhFixed = true;
                            for (const sheet of document.styleSheets) {
                                try { rewrite(sheet.cssRules); } catch (_) {}
                            }
                        };
                        sync();
                        // O WhatsApp acrescenta regras de CSS conforme abre telas (ex.: conversas).
                        setInterval(sync, 1000);
                        window.addEventListener('resize', sync, {passive: true});
                    }
                    const viewport = document.querySelector('meta[name="viewport"]');
                    if (wrapper && viewport && window.innerWidth < 800 && !viewport.content.startsWith('width=800')) {
                        // Escala inicial explícita: sem ela, o WebView pode manter o zoom 1 e mostrar só um
                        // pedaço ampliado (e vazio) da página de 800 px.
                        const scale = Math.max(0.25, Math.min(1, Math.floor(window.innerWidth / 8) / 100));
                        viewport.content = 'width=800, initial-scale=' + scale + ', user-scalable=yes';
                        return false;
                    }
                    // Layout recolhido (altura 0) ou esticado muito além da tela: os dois deixam a página branca.
                    const isBroken = () => {
                        const current = findWrapper();
                        if (!current || window.innerHeight < 1) return false;
                        const height = current.getBoundingClientRect().height;
                        return height < 1 || height > window.innerHeight * 1.5;
                    };
                    if (app && !root.hasAttribute('data-instatheft-layout-watch')) {
                        // O layout também pode quebrar depois (ex.: ao trocar o QR pelas conversas).
                        root.setAttribute('data-instatheft-layout-watch', '');
                        let pending = false;
                        const check = () => {
                            if (pending || root.hasAttribute('data-instatheft-viewport-repair')) return;
                            pending = true;
                            requestAnimationFrame(() => {
                                pending = false;
                                if (isBroken()) window.__instatheftRepairLayout?.();
                            });
                        };
                        new MutationObserver(check).observe(app, {childList: true, subtree: true});
                        window.addEventListener('resize', check, {passive: true});
                    }
                    window.__instatheftRepairLayout = () => {
                        if (root.hasAttribute('data-instatheft-viewport-repair')) return;
                        wrapper = findWrapper();
                        repair();
                    };
                    const repair = () => {
                        // On affected WebViews, WhatsApp's layout collapses despite a nonzero window viewport.
                        root.setAttribute('data-instatheft-viewport-repair', '');
                        const fitViewport = () => {
                            if (window.innerHeight < 1) return;
                            const height = window.innerHeight + 'px';
                            wrapper = findWrapper();
                            for (const node of [root, document.body, app, wrapper]) {
                                node?.style.setProperty('height', height, 'important');
                            }
                            const scroll = wrapper && Array.from(wrapper.children).find(
                                node => window.getComputedStyle(node).overflowY === 'auto'
                            );
                            if (scroll) {
                                scroll.style.setProperty('height', height, 'important');
                                scroll.style.setProperty('min-height', height, 'important');
                            }
                        };
                        fitViewport();
                        window.scrollTo(0, 0);
                        window.addEventListener('resize', fitViewport, {passive: true});
                        new MutationObserver(changes => {
                            if (!wrapper?.isConnected || changes.some(change => change.target === wrapper)) {
                                fitViewport();
                            }
                        }).observe(app, {childList: true, subtree: true});
                    };
                    if (isBroken()) window.__instatheftRepairLayout();
                    if (wrapper && wrapper.getBoundingClientRect().height < 1) return false;
                    const controls = document.querySelectorAll(
                        'button, a[href], input, [role="button"], [contenteditable="true"], canvas'
                    );
                    return Array.from(controls).some(control => {
                        if (control.closest('[aria-hidden="true"], [inert]')) return false;
                        const rect = control.getBoundingClientRect();
                        if (rect.width < 12 || rect.height < 12 || rect.bottom <= 0 || rect.right <= 0 ||
                            rect.top >= window.innerHeight || rect.left >= window.innerWidth) return false;
                        const style = window.getComputedStyle(control);
                        return style.visibility === 'visible' && style.opacity !== '0';
                    });
                })();
                """.trimIndent(),
            ) { result ->
                if (continuation.isActive) continuation.resume(result == "true")
            }
        }
    }

    fun selectedPhotoUrl(): String? = hitTestResult.takeIf {
        it.type == HitTestResult.IMAGE_TYPE || it.type == HitTestResult.SRC_IMAGE_ANCHOR_TYPE
    }?.extra?.takeIf { isWhatsAppBrowserPhoto(it) || isWhatsAppCdnPhoto(it) }

    suspend fun readBrowserPhoto(url: String): String {
        if (!canReadBrowserPhoto || !isWhatsAppBrowserPhoto(url) || !isWhatsAppWebPage(this.url.orEmpty())) {
            throw IOException("Image unavailable in this WebView")
        }
        val prefix = "${UUID.randomUUID()}:"
        val response = CompletableDeferred<String>()
        photoResponse = { message ->
            if (message.startsWith(prefix)) response.complete(message.removePrefix(prefix))
        }
        try {
            // Read only the image the user selected. Blob URLs are scoped to their browser document.
            evaluateJavascript(
                """
                (async () => {
                    const send = data => $PHOTO_MESSAGE_OBJECT.postMessage(${JSONObject.quote(prefix)} + data);
                    try {
                        const response = await fetch(${JSONObject.quote(url)});
                        if (!response.ok) throw new Error();
                        const image = await response.blob();
                        if (!image.size || image.size > $WHATSAPP_PHOTO_MAX_BYTES) throw new Error();
                        const reader = new FileReader();
                        reader.onload = () => send(reader.result);
                        reader.onerror = () => send('');
                        reader.readAsDataURL(image);
                    } catch (_) {
                        send('');
                    }
                })();
                """.trimIndent(),
                null,
            )
            return withTimeoutOrNull(10_000) { response.await() }
                ?.takeIf { it.startsWith("data:") } ?: throw IOException("Could not read image")
        } finally {
            photoResponse = null
        }
    }
}
