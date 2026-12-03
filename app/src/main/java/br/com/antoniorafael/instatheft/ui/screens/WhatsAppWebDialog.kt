package br.com.antoniorafael.instatheft.ui.screens

import android.os.Build
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.webkit.WebViewFeature
import br.com.antoniorafael.instatheft.InstatheftApp
import br.com.antoniorafael.instatheft.R
import br.com.antoniorafael.instatheft.data.WHATSAPP_WEB_ORIGIN
import br.com.antoniorafael.instatheft.data.WhatsAppWebPhotos
import br.com.antoniorafael.instatheft.data.isWhatsAppBrowserPhoto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val WHATSAPP_STARTUP_TIMEOUT_MILLIS = 30_000L

@Composable
internal fun WhatsAppWebDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val photoClipboard = remember(context) {
        val app = context.applicationContext as InstatheftApp
        WhatsAppWebPhotos(app, app.httpClient)
    }
    val canIsolateSession = remember { WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE) }
    val webViewVersion = remember { WebView.getCurrentWebViewPackage()?.versionName }
    var showHelp by remember { mutableStateOf(false) }
    var photoUrl by remember { mutableStateOf<String?>(null) }
    var webView by remember { mutableStateOf<WhatsAppBrowserView?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var pageReady by remember { mutableStateOf(false) }
    var loadFailed by remember { mutableStateOf(false) }
    var copying by remember { mutableStateOf(false) }

    fun retry() {
        webView = null
        photoUrl = null
        pageReady = false
        loadFailed = false
        attempt++
    }

    fun fail(view: WhatsAppBrowserView) {
        if (webView !== view) return
        if (attempt == 0) {
            retry()
        } else {
            webView = null
            photoUrl = null
            pageReady = false
            loadFailed = true
        }
    }

    LaunchedEffect(webView) {
        val view = webView ?: return@LaunchedEffect
        val ready = withTimeoutOrNull(WHATSAPP_STARTUP_TIMEOUT_MILLIS) {
            view.awaitInteractivePage()
            true
        } ?: false
        if (webView === view) {
            if (ready) pageReady = true else fail(view)
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        BackHandler {
            val view = webView
            if (view != null && !loadFailed && view.canGoBack()) view.goBack() else onClose()
        }
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_close))
                    }
                    Text(stringResource(R.string.whatsapp_web_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    if (canIsolateSession) {
                        TextButton(onClick = { showHelp = true }) {
                            Text(stringResource(R.string.whatsapp_web_pair_help))
                        }
                        IconButton(onClick = ::retry, enabled = !copying) {
                            Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.whatsapp_web_retry))
                        }
                    }
                }
                when {
                    !canIsolateSession -> Text(
                        stringResource(R.string.whatsapp_web_needs_update),
                        Modifier.padding(16.dp),
                    )
                    loadFailed -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(stringResource(R.string.whatsapp_web_load_error), textAlign = TextAlign.Center)
                            Button(onClick = ::retry) { Text(stringResource(R.string.whatsapp_web_retry)) }
                            if (webViewVersion != null) {
                                Text(
                                    stringResource(R.string.whatsapp_web_browser_info, Build.VERSION.RELEASE, webViewVersion),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                    else -> {
                        if (pageReady) {
                            Text(
                                stringResource(R.string.whatsapp_web_photo_hint),
                                Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        if (copying) LinearProgressIndicator(Modifier.fillMaxWidth())
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            key(attempt) {
                                AndroidView(
                                    modifier = Modifier.fillMaxSize(),
                                    factory = { viewContext ->
                                        WhatsAppBrowserView(viewContext, freshLoad = attempt > 0, onLoadFailure = ::fail)
                                            .apply {
                                                webView = this
                                                setOnLongClickListener {
                                                    if (!pageReady || copying) return@setOnLongClickListener true
                                                    val url = selectedPhotoUrl() ?: return@setOnLongClickListener false
                                                    photoUrl = url
                                                    true
                                                }
                                                loadUrl(WHATSAPP_WEB_ORIGIN)
                                            }
                                    },
                                    onRelease = {
                                        if (webView === it) webView = null
                                        it.destroy()
                                    },
                                )
                            }
                            if (!pageReady) {
                                Surface(Modifier.matchParentSize()) {
                                    Column(
                                        modifier = Modifier.fillMaxSize().padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                                    ) {
                                        Text(stringResource(R.string.whatsapp_web_loading))
                                        LinearProgressIndicator()
                                    }
                                }
                            }
                            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
                        }
                    }
                }
            }
        }
        if (showHelp) {
            AlertDialog(
                onDismissRequest = { showHelp = false },
                title = { Text(stringResource(R.string.whatsapp_web_pair_help)) },
                text = { Text(stringResource(R.string.whatsapp_web_pair_steps), Modifier.verticalScroll(rememberScrollState())) },
                confirmButton = { TextButton(onClick = { showHelp = false }) { Text(stringResource(R.string.action_close)) } },
            )
        }
        photoUrl?.let { url ->
            AlertDialog(
                onDismissRequest = { photoUrl = null },
                title = { Text(stringResource(R.string.whatsapp_web_photo)) },
                dismissButton = { TextButton(onClick = { photoUrl = null }) { Text(stringResource(R.string.action_close)) } },
                confirmButton = {
                    TextButton(onClick = {
                        photoUrl = null
                        val view = webView ?: return@TextButton
                        val userAgent = view.settings.userAgentString
                        copying = true
                        scope.launch {
                            val message = try {
                                val source = if (isWhatsAppBrowserPhoto(url)) view.readBrowserPhoto(url) else url
                                photoClipboard.copyToClipboard(source, userAgent)
                                R.string.whatsapp_web_photo_copied.takeIf { Build.VERSION.SDK_INT < 33 }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                R.string.whatsapp_web_photo_error
                            } finally {
                                copying = false
                            }
                            message?.let { snackbar.showSnackbar(context.getString(it)) }
                        }
                    }) { Text(stringResource(R.string.whatsapp_web_copy_photo)) }
                },
            )
        }
    }
}
