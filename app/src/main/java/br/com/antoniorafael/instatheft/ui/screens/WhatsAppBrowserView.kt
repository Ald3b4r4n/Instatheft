package br.com.antoniorafael.instatheft.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import br.com.antoniorafael.instatheft.data.WHATSAPP_PHOTO_MAX_BYTES
import br.com.antoniorafael.instatheft.data.WHATSAPP_WEB_ORIGIN
import br.com.antoniorafael.instatheft.data.isWhatsAppBrowserPhoto
import br.com.antoniorafael.instatheft.data.isWhatsAppCdnPhoto
import br.com.antoniorafael.instatheft.data.isWhatsAppWebPage
import br.com.antoniorafael.instatheft.data.whatsAppDesktopUserAgent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.IOException
import java.util.UUID

private const val PHOTO_MESSAGE_OBJECT = "InstatheftPhoto"

internal class WhatsAppBrowserView(
    context: Context,
    onProgress: (Int) -> Unit,
    onLoadFailure: () -> Unit,
) : WebView(context) {
    private val canReadBrowserPhoto = WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)
    private var photoResponse: ((String) -> Unit)? = null

    init {
        // Instagram sign-out clears the default WebView profile. Keep this session independent.
        WebViewCompat.setProfile(this, "WhatsAppWeb")
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            userAgentString = whatsAppDesktopUserAgent(userAgentString)
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = true
            displayZoomControls = false
        }

        if (canReadBrowserPhoto) {
            WebViewCompat.addWebMessageListener(this, PHOTO_MESSAGE_OBJECT, setOf(WHATSAPP_WEB_ORIGIN)) {
                _, message, _, isMainFrame, _ ->
                if (isMainFrame) message.data?.let { photoResponse?.invoke(it) }
            }
        }

        webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) = onProgress(newProgress)
        }
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                request.isForMainFrame && !isWhatsAppWebPage(request.url.toString())

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                if (url != null && !isWhatsAppWebPage(url)) {
                    view.stopLoading()
                    onLoadFailure()
                }
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) onLoadFailure()
            }

            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                if (request.isForMainFrame) onLoadFailure()
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                onLoadFailure()
                return true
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
