package br.com.antoniorafael.instatheft.ui.screens

import android.os.Build
import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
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
    var showHelp by remember { mutableStateOf(false) }
    var photoUrl by remember { mutableStateOf<String?>(null) }
    var webView by remember { mutableStateOf<WhatsAppBrowserView?>(null) }
    var progress by remember { mutableStateOf(0) }
    var loadFailed by remember { mutableStateOf(false) }
    var copying by remember { mutableStateOf(false) }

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
                        IconButton(onClick = {
                            if (loadFailed) {
                                progress = 0
                                loadFailed = false
                            } else {
                                webView?.reload()
                            }
                        }, enabled = !copying) {
                            Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.whatsapp_web_retry))
                        }
                    }
                }
                when {
                    !canIsolateSession -> Text(
                        stringResource(R.string.whatsapp_web_needs_update),
                        Modifier.padding(16.dp),
                    )
                    loadFailed -> Text(stringResource(R.string.whatsapp_web_load_error), Modifier.padding(16.dp))
                    else -> {
                        Text(
                            stringResource(R.string.whatsapp_web_photo_hint),
                            Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        if (copying || progress < 100) LinearProgressIndicator(Modifier.fillMaxWidth())
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            AndroidView(
                                modifier = Modifier.fillMaxSize(),
                                factory = { viewContext ->
                                    WhatsAppBrowserView(viewContext, { progress = it }, { loadFailed = true })
                                        .apply {
                                            webView = this
                                            setOnLongClickListener {
                                                val url = selectedPhotoUrl() ?: return@setOnLongClickListener false
                                                if (!copying) photoUrl = url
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
