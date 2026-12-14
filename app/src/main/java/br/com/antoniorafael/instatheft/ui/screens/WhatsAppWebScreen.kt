package br.com.antoniorafael.instatheft.ui.screens

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.webkit.WebViewFeature
import br.com.antoniorafael.instatheft.BuildConfig
import br.com.antoniorafael.instatheft.InstatheftApp
import br.com.antoniorafael.instatheft.R
import br.com.antoniorafael.instatheft.WhatsAppLinkService
import br.com.antoniorafael.instatheft.data.WHATSAPP_WEB_ORIGIN
import br.com.antoniorafael.instatheft.data.WhatsAppApp
import br.com.antoniorafael.instatheft.data.WhatsAppAudioReceiver
import br.com.antoniorafael.instatheft.data.WhatsAppWebPhotos
import br.com.antoniorafael.instatheft.data.isWhatsAppBrowserPhoto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

private const val WHATSAPP_STARTUP_TIMEOUT_MILLIS = 30_000L

@Composable
internal fun WhatsAppWebScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val photoClipboard = remember(context) {
        val app = context.applicationContext as InstatheftApp
        WhatsAppWebPhotos(app, app.httpClient)
    }
    val canIsolateSession = remember { WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE) }
    val webViewVersion = remember { WebView.getCurrentWebViewPackage()?.versionName }
    val diagnostics = remember { WhatsAppWebDiagnostics() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val canOpenSplitScreen = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2
    val companionApps = remember(context) {
        WhatsAppApp.entries.mapNotNull { app ->
            context.packageManager.getLaunchIntentForPackage(app.packageName)?.let { app to it }
        }
    }
    var showHelp by remember { mutableStateOf(false) }
    var showDiagnostics by remember { mutableStateOf(false) }
    var photoUrl by remember { mutableStateOf<String?>(null) }
    var webView by remember { mutableStateOf<WhatsAppBrowserView?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var pageReady by remember { mutableStateOf(false) }
    var loadFailed by remember { mutableStateOf(false) }
    var copying by remember { mutableStateOf(false) }
    val audios = remember(context) { (context.applicationContext as InstatheftApp).whatsAppAudios }
    val audioMessages = remember { Channel<String>(Channel.UNLIMITED) }
    var pendingAudio by remember { mutableStateOf<WhatsAppAudioReceiver.Event.Finished?>(null) }

    fun saveAudio(audio: WhatsAppAudioReceiver.Event.Finished) {
        scope.launch {
            val message = try {
                audios.saveDownloaded(audio.file, audio.name)
                diagnostics.record("audio save done")
                R.string.msg_audio_saved
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                diagnostics.record("audio save failed ${e.javaClass.simpleName}")
                R.string.msg_audio_failed
            }
            snackbar.showSnackbar(context.getString(message))
        }
    }
    // Android 8/9: gravar em Música exige a permissão de armazenamento.
    val storagePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        pendingAudio?.let(::saveAudio)
        pendingAudio = null
    }

    fun openCompanion(intent: Intent) {
        showHelp = false
        diagnostics.record("opened companion app")
        val launch = Intent(intent)
        if (canOpenSplitScreen) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT)
        }
        try {
            context.startActivity(launch)
        } catch (_: ActivityNotFoundException) {
            scope.launch { snackbar.showSnackbar(context.getString(R.string.whatsapp_web_open_companion_error)) }
        }
    }

    fun retry() {
        webView = null
        photoUrl = null
        pageReady = false
        loadFailed = false
        attempt++
    }

    fun fail(view: WhatsAppBrowserView) {
        if (webView !== view) return
        diagnostics.record("page startup failed")
        if (attempt == 0) {
            retry()
        } else {
            webView = null
            photoUrl = null
            pageReady = false
            loadFailed = true
        }
    }

    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    diagnostics.record("activity ON_PAUSE")
                    // Ao sair para o WhatsApp para digitar o código, o Android congelaria o app em segundo
                    // plano e o WhatsApp Web deixaria de responder ao celular. Inicia ainda visível.
                    if ((context as? Activity)?.isFinishing != true) {
                        WhatsAppLinkService.start(context)
                            .onSuccess { diagnostics.record("keep-alive started") }
                            .onFailure { diagnostics.record("keep-alive refused ${it.javaClass.simpleName}") }
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    diagnostics.record("activity ON_RESUME")
                    WhatsAppLinkService.stop(context)
                }
                Lifecycle.Event.ON_STOP -> diagnostics.record("activity ON_STOP")
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            WhatsAppLinkService.stop(context)
        }
    }

    LaunchedEffect(Unit) {
        // Mede se o processo do app ficou congelado (o relógio anda, mas o código não roda).
        var last = SystemClock.elapsedRealtime()
        while (true) {
            delay(1_000)
            val now = SystemClock.elapsedRealtime()
            val gap = now - last
            if (gap > 3_000) diagnostics.record("app paused by system ${gapLabel(gap)}")
            last = now
        }
    }

    LaunchedEffect(attempt) {
        // Um receptor por carregamento: partes de uma página antiga não servem mais.
        val receiver = WhatsAppAudioReceiver(File(context.cacheDir, "whatsapp-audio"))
        withContext(Dispatchers.IO) { receiver.clear() }
        for (message in audioMessages) {
            when (val event = withContext(Dispatchers.IO) { receiver.accept(message) }) {
                WhatsAppAudioReceiver.Event.Started -> diagnostics.record("audio download started")
                WhatsAppAudioReceiver.Event.Failed -> {
                    diagnostics.record("audio download failed")
                    scope.launch { snackbar.showSnackbar(context.getString(R.string.msg_audio_failed)) }
                }
                is WhatsAppAudioReceiver.Event.Finished -> {
                    val needsPermission = Build.VERSION.SDK_INT < 29 && ContextCompat.checkSelfPermission(
                        context, Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    ) != PackageManager.PERMISSION_GRANTED
                    if (needsPermission) {
                        pendingAudio = event
                        storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    } else {
                        saveAudio(event)
                    }
                }
                null -> Unit
            }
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
        if (ready) view.reportLayoutLater()
    }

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
                                    WhatsAppBrowserView(
                                        viewContext,
                                        freshLoad = attempt > 0,
                                        diagnostics = diagnostics,
                                        onAudioMessage = { audioMessages.trySend(it) },
                                        onLoadFailure = ::fail,
                                    )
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
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(stringResource(R.string.whatsapp_web_pair_steps))
                    Text(stringResource(R.string.whatsapp_web_link_kept))
                    if (canOpenSplitScreen && companionApps.isNotEmpty()) {
                        Text(stringResource(R.string.whatsapp_web_pair_split_hint))
                    }
                    companionApps.forEach { (app, launch) ->
                        val appName = stringResource(
                            if (app == WhatsAppApp.WHATSAPP) R.string.status_whatsapp else R.string.status_business,
                        )
                        TextButton(onClick = { openCompanion(launch) }) {
                            Text(stringResource(R.string.whatsapp_web_open_companion, appName))
                        }
                    }
                    TextButton(onClick = {
                        showHelp = false
                        showDiagnostics = true
                    }) { Text(stringResource(R.string.whatsapp_web_diagnostics)) }
                }
            },
            confirmButton = { TextButton(onClick = { showHelp = false }) { Text(stringResource(R.string.action_close)) } },
        )
    }

    if (showDiagnostics) {
        WhatsAppDiagnosticsDialog(
            diagnostics = diagnostics,
            webViewVersion = webViewVersion,
            onRestart = {
                diagnostics.reset()
                showDiagnostics = false
                retry()
            },
            onClose = { showDiagnostics = false },
        )
    }
    fun photoAction(url: String, save: Boolean) {
        photoUrl = null
        val view = webView ?: return
        val userAgent = view.settings.userAgentString
        val action = if (save) "save" else "copy"
        copying = true
        diagnostics.record("photo $action started (${if (isWhatsAppBrowserPhoto(url)) "page image" else "CDN image"})")
        scope.launch {
            val message = try {
                val source = if (isWhatsAppBrowserPhoto(url)) view.readBrowserPhoto(url) else url
                if (save) photoClipboard.saveToGallery(source, userAgent) else photoClipboard.copyToClipboard(source, userAgent)
                diagnostics.record("photo $action done")
                if (save) R.string.whatsapp_web_photo_saved else R.string.whatsapp_web_photo_copied
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                diagnostics.record("photo $action failed ${e.javaClass.simpleName}")
                R.string.whatsapp_web_photo_error
            } finally {
                copying = false
            }
            snackbar.showSnackbar(context.getString(message))
        }
    }

    photoUrl?.let { url ->
        AlertDialog(
            onDismissRequest = { photoUrl = null },
            title = { Text(stringResource(R.string.whatsapp_web_photo)) },
            text = { Text(stringResource(R.string.whatsapp_web_photo_choice)) },
            dismissButton = { TextButton(onClick = { photoUrl = null }) { Text(stringResource(R.string.action_close)) } },
            confirmButton = {
                Row {
                    TextButton(onClick = { photoAction(url, save = false) }) {
                        Text(stringResource(R.string.whatsapp_web_copy_photo))
                    }
                    TextButton(onClick = { photoAction(url, save = true) }) {
                        Text(stringResource(R.string.whatsapp_web_save_photo))
                    }
                }
            },
        )
    }
}

@Composable
private fun WhatsAppDiagnosticsDialog(
    diagnostics: WhatsAppWebDiagnostics,
    webViewVersion: String?,
    onRestart: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val header = "Instatheft ${BuildConfig.VERSION_NAME} | Android ${Build.VERSION.RELEASE} | WebView ${webViewVersion ?: "?"}"
    fun report(): String = "$header\n${diagnostics.text()}"

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.whatsapp_web_diagnostics)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(report(), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = onRestart) { Text(stringResource(R.string.whatsapp_web_diagnostics_start)) }
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.action_close)) } },
        confirmButton = {
            Row {
                TextButton(onClick = {
                    scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Instatheft", report()))) }
                }) { Text(stringResource(R.string.diagnostics_copy)) }
                TextButton(onClick = {
                    val share = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report())
                    context.startActivity(Intent.createChooser(share, null))
                }) { Text(stringResource(R.string.diagnostics_share)) }
            }
        },
    )
}
