package br.com.antoniorafael.instatheft

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import br.com.antoniorafael.instatheft.data.InstagramBrowserImport
import br.com.antoniorafael.instatheft.data.InstagramEmailLink
import br.com.antoniorafael.instatheft.data.InstagramLoginDiagnostics
import br.com.antoniorafael.instatheft.data.InstagramUrl
import br.com.antoniorafael.instatheft.data.ThemeMode
import br.com.antoniorafael.instatheft.data.instagramAuthHttpEvent
import br.com.antoniorafael.instatheft.data.instagramImportTrace
import br.com.antoniorafael.instatheft.data.instagramLoginRoute
import br.com.antoniorafael.instatheft.ui.screens.InstagramLoginDiagnosticDialog
import br.com.antoniorafael.instatheft.ui.theme.InstatheftTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.WebExtension

class InstagramLoginActivity : ComponentActivity() {
    private val session = GeckoSession()
    private var extension: WebExtension? = null
    private var port by mutableStateOf<WebExtension.Port?>(null)
    private var page by mutableStateOf<String?>(null)
    private var loading by mutableStateOf(true)
    private var canGoBack by mutableStateOf(false)
    private var messageId by mutableStateOf<Int?>(null)
    private val diagnostics = InstagramLoginDiagnostics()
    private var desktop by mutableStateOf(false)
    private var pending by mutableStateOf<ImportRequest?>(null)
    private var sequence = 0
    private var importTimeout: Job? = null
    /** Tocou em Baixar sem a extensão conectada: recarrega a página e importa assim que ela conectar. */
    private var importWhenReady by mutableStateOf(false)
    private var readyPost: InstagramBrowserImport.Target? = null
    private var readyTimeout: Job? = null
    private var view: GeckoView? = null
    private val requestedTarget by lazy { InstagramBrowserImport.targetAt(intent.getStringExtra(EXTRA_POST)) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        desktop = getPreferences(MODE_PRIVATE).getBoolean(DESKTOP_MODE, false)
        applyBrowserMode()
        val app = application as InstatheftApp
        val runtime = app.instagramRuntime
        configureSession()
        setContent {
            val theme by app.preferences.themeMode.collectAsStateWithLifecycle(ThemeMode.SYSTEM)
            InstatheftTheme(mode = theme) { BrowserScreen() }
        }
        runtime.webExtensionController.ensureBuiltIn(EXTENSION_RESOURCE, EXTENSION_ID)
            .accept(::openInitialPage, { openInitialPage(null) })
    }

    private fun openInitialPage(builtIn: WebExtension?) {
        if (isDestroyed || isFinishing) return
        extension = builtIn
        if (builtIn != null) {
            session.webExtensionController.setMessageDelegate(builtIn, messageDelegate, NATIVE_APP)
            builtIn.setMessageDelegate(diagnosticDelegate, DIAGNOSTIC_APP)
        } else {
            messageId = R.string.instagram_browser_unavailable
        }
        session.open((application as InstatheftApp).instagramRuntime)
        session.loadUri(requestedTarget?.let(InstagramBrowserImport::targetUrl) ?: INSTAGRAM_HOME)
    }

    private fun signIn() {
        diagnostics.note("open sign-in")
        val current = requestedTarget ?: InstagramBrowserImport.targetAt(page)
        val target = current?.let(InstagramBrowserImport::targetUrl)?.toHttpUrlOrNull()?.encodedPath ?: "/"
        val loginUrl = requireNotNull("${INSTAGRAM_HOME}accounts/login/".toHttpUrlOrNull())
            .newBuilder().addQueryParameter("next", target).build()
        session.loadUri(loginUrl.toString())
    }

    /** Abre aqui o link "Entrar como…" que o Instagram manda por email. */
    private fun openEmailLink(link: String) {
        diagnostics.note("open email sign-in link")
        session.loadUri(link)
    }

    private fun clipboardText(): String? = runCatching {
        val clipboard = getSystemService(ClipboardManager::class.java)
        clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
    }.getOrNull()

    private fun changeBrowserMode() {
        desktop = !desktop
        getPreferences(MODE_PRIVATE).edit().putBoolean(DESKTOP_MODE, desktop).apply()
        applyBrowserMode()
        diagnostics.note("mode ${if (desktop) "desktop" else "mobile"}")
        signIn()
    }

    private fun applyBrowserMode() {
        session.settings.userAgentMode = if (desktop) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
        session.settings.viewportMode = if (desktop) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP else GeckoSessionSettings.VIEWPORT_MODE_MOBILE
    }

    private fun configureSession() {
        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: List<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean,
            ) {
                if (page != url) {
                    val sameTarget = InstagramBrowserImport.targetAt(url).let { it != null && it == InstagramBrowserImport.targetAt(page) }
                    page = url
                    diagnostics.note("page ${instagramLoginRoute(url)}")
                    // Nos stories o endereço muda sozinho a cada story; a importação do mesmo usuário continua.
                    if (!sameTarget) clearImport()
                    if (InstagramBrowserImport.targetAt(url) != readyPost) cancelImportWhenReady()
                    if (extension != null) messageId = null
                }
            }

            override fun onCanGoBack(session: GeckoSession, value: Boolean) {
                canGoBack = value
            }

            override fun onLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest,
            ): GeckoResult<AllowOrDeny> {
                val url = request.uri.toHttpUrlOrNull()
                val allowed = url?.isHttps == true && url.port == 443 && url.username.isEmpty() &&
                    url.password.isEmpty() &&
                    (authDomains.any { url.host == it || url.host.endsWith(".$it") } || url.host == "www.google.com")
                if (allowed || request.uri == "about:blank") return GeckoResult.allow()
                diagnostics.note("blocked ${instagramLoginRoute(request.uri)}")
                return GeckoResult.deny()
            }

            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession>? {
                diagnostics.note("new window ${instagramLoginRoute(uri)}")
                return null
            }
        }
        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                loading = true
                diagnostics.note("load ${instagramLoginRoute(url)}")
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                loading = false
                diagnostics.note(if (success) "page loaded" else "page failed")
                if (!success) messageId = R.string.instagram_browser_load_failed
            }
        }
    }

    private val diagnosticDelegate = object : WebExtension.MessageDelegate {
        override fun onMessage(nativeApp: String, message: Any, sender: WebExtension.MessageSender): GeckoResult<Any>? {
            if (!diagnostics.active || nativeApp != DIAGNOSTIC_APP || sender.session != null ||
                sender.environmentType != WebExtension.MessageSender.ENV_TYPE_EXTENSION
            ) return null
            val event = message as? JSONObject ?: return null
            instagramAuthHttpEvent(event.optString("stage"), event.optString("method"), event.optInt("status"), event.optBoolean("redirect"))
                ?.let(diagnostics::note)
            return null
        }
    }

    private val messageDelegate = object : WebExtension.MessageDelegate {
        override fun onConnect(connected: WebExtension.Port) {
            val sender = connected.sender
            if (sender.session !== session || !sender.isTopLevel || !InstagramBrowserImport.isInstagramOrigin(sender.url)) {
                connected.disconnect()
                return
            }
            port = connected
            if (importWhenReady) {
                cancelImportWhenReady()
                importPost()
            }
            connected.setDelegate(object : WebExtension.PortDelegate {
                override fun onPortMessage(message: Any, source: WebExtension.Port) {
                    val request = pending ?: return
                    val reply = message as? JSONObject ?: return
                    if (port !== source || reply.optInt("id", -1) != request.id) return
                    clearImport()
                    val raw = reply.optJSONObject("payload")?.toString()
                    reply.optJSONArray("trace")?.let { trace ->
                        for (i in 0 until minOf(trace.length(), 40)) instagramImportTrace(trace.optString(i))?.let(diagnostics::note)
                    }
                    diagnostics.note(if (raw == null) "import found no media" else "import returned media")
                    val post = InstagramBrowserImport.parse(raw)
                    if (post == null || InstagramBrowserImport.targetAt(page) != request.post ||
                        !InstagramBrowserImport.matches(post, request.post)
                    ) {
                        messageId = R.string.instagram_browser_no_media
                        return
                    }
                    setResult(RESULT_OK, Intent().putExtra(InstagramBrowserImport.EXTRA_MEDIA, raw))
                    finish()
                }

                override fun onDisconnect(disconnected: WebExtension.Port) {
                    if (port !== disconnected) return
                    port = null
                    if (pending != null) messageId = R.string.instagram_browser_no_media
                    clearImport()
                }
            })
        }
    }

    private fun importPost() {
        val connected = port ?: return
        val post = InstagramBrowserImport.targetAt(page) ?: return
        if (pending != null) return
        val request = ImportRequest(++sequence, post)
        pending = request
        messageId = null
        connected.postMessage(JSONObject().put("action", "import").put("id", request.id))
        importTimeout = lifecycleScope.launch {
            delay(25_000)
            if (pending == request) {
                pending = null
                messageId = R.string.instagram_browser_no_media
            }
        }
    }

    /**
     * Se a página foi aberta sem recarregar (navegação interna do Instagram, por exemplo logo após o login),
     * a extensão ainda não está nela. Recarrega e baixa assim que ela conectar.
     */
    private fun downloadPost() {
        if (port != null) return importPost()
        val post = InstagramBrowserImport.targetAt(page) ?: return
        if (importWhenReady) return
        diagnostics.note("reload before import")
        importWhenReady = true
        readyPost = post
        messageId = null
        readyTimeout = lifecycleScope.launch {
            delay(20_000)
            if (importWhenReady) {
                importWhenReady = false
                messageId = R.string.instagram_browser_no_media
            }
        }
        session.reload()
    }

    private fun cancelImportWhenReady() {
        readyTimeout?.cancel()
        readyTimeout = null
        importWhenReady = false
        readyPost = null
    }

    private fun clearImport() {
        importTimeout?.cancel()
        importTimeout = null
        pending = null
    }

    @Composable
    private fun BrowserScreen() {
        val currentPost = InstagramBrowserImport.targetAt(page)
        var options by remember { mutableStateOf(false) }
        var showDiagnostics by remember { mutableStateOf(false) }
        var showEmailLink by remember { mutableStateOf(false) }
        BackHandler(canGoBack) { session.goBack() }
        Scaffold { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = ::finish) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_close))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.instagram_browser_title), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium)
                        Text(page?.toHttpUrlOrNull()?.host ?: "www.instagram.com", maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = ::signIn, enabled = session.isOpen) {
                        Text(stringResource(R.string.instagram_browser_sign_in))
                    }
                    IconButton(onClick = { options = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.instagram_browser_options))
                    }
                    DropdownMenu(expanded = options, onDismissRequest = { options = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(if (desktop) R.string.instagram_browser_mobile else R.string.instagram_browser_desktop)) },
                            enabled = session.isOpen,
                            onClick = {
                                options = false
                                changeBrowserMode()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.instagram_browser_email_link)) },
                            enabled = session.isOpen,
                            onClick = {
                                options = false
                                showEmailLink = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.instagram_browser_check_session)) },
                            enabled = session.isOpen,
                            onClick = {
                                options = false
                                diagnostics.note("check session")
                                session.loadUri("${INSTAGRAM_HOME}accounts/edit/")
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.instagram_browser_diagnostic_title)) },
                            onClick = {
                                options = false
                                showDiagnostics = true
                            },
                        )
                    }
                }
                if (loading || pending != null || importWhenReady) LinearProgressIndicator(Modifier.fillMaxWidth())
                AndroidView(
                    factory = { context ->
                        GeckoView(context).also {
                            it.setSession(session)
                            view = it
                        }
                    },
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
                HorizontalDivider()
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    messageId?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall) }
                    when {
                        currentPost != null -> Button(
                            onClick = ::downloadPost,
                            enabled = extension != null && pending == null && !importWhenReady && (port != null || !loading),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(when (currentPost.kind) {
                                "story" -> R.string.instagram_browser_import_story
                                "highlight" -> R.string.instagram_browser_import_highlight
                                "profile" -> R.string.instagram_browser_import_profile
                                else -> R.string.instagram_browser_import
                            }))
                        }
                        requestedTarget != null -> Button(
                            onClick = { session.loadUri(InstagramBrowserImport.targetUrl(requireNotNull(requestedTarget))) },
                            enabled = session.isOpen && !loading,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(stringResource(R.string.instagram_browser_open_post)) }
                        else -> Text(stringResource(R.string.instagram_browser_hint), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        if (showEmailLink) EmailLinkDialog(
            onOpen = { link ->
                showEmailLink = false
                openEmailLink(link)
            },
            onDismiss = { showEmailLink = false },
        )
        if (showDiagnostics) InstagramLoginDiagnosticDialog(
            diagnostics,
            onStart = {
                diagnostics.start(page, desktop)
                showDiagnostics = false
            },
            onDismiss = { showDiagnostics = false },
        )
    }

    @Composable
    private fun EmailLinkDialog(onOpen: (String) -> Unit, onDismiss: () -> Unit) {
        var text by remember { mutableStateOf(clipboardText()?.takeIf { InstagramEmailLink.parse(it) != null }.orEmpty()) }
        var invalid by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.instagram_browser_email_link)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.instagram_browser_email_link_help), style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(
                        value = text,
                        onValueChange = {
                            text = it
                            invalid = false
                        },
                        label = { Text(stringResource(R.string.instagram_browser_email_link_field)) },
                        isError = invalid,
                        supportingText = if (invalid) {
                            { Text(stringResource(R.string.instagram_browser_email_link_invalid)) }
                        } else null,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(onClick = {
                        text = clipboardText().orEmpty()
                        invalid = false
                    }) { Text(stringResource(R.string.instagram_browser_email_link_paste)) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val link = InstagramEmailLink.parse(text)
                    if (link == null) invalid = true else onOpen(link)
                }) { Text(stringResource(R.string.instagram_browser_email_link_open)) }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    override fun onDestroy() {
        clearImport()
        cancelImportWhenReady()
        extension?.let { session.webExtensionController.setMessageDelegate(it, null, NATIVE_APP) }
        extension?.setMessageDelegate(null, DIAGNOSTIC_APP)
        port?.disconnect()
        view?.releaseSession()
        if (session.isOpen) session.close()
        super.onDestroy()
    }

    private data class ImportRequest(val id: Int, val post: InstagramBrowserImport.Target)

    companion object {
        private const val EXTRA_POST = "instagramPost"
        private const val DESKTOP_MODE = "desktopMode"
        private const val INSTAGRAM_HOME = "https://www.instagram.com/"
        private const val EXTENSION_RESOURCE = "resource://android/assets/instagram-extension/"
        private const val EXTENSION_ID = "instagram@instatheft.local"
        private const val NATIVE_APP = "instatheftInstagram"
        private const val DIAGNOSTIC_APP = "instatheftInstagramDiagnostics"
        private val authDomains = setOf("instagram.com", "facebook.com", "meta.com", "recaptcha.net")

        internal fun intent(context: Context, target: InstagramBrowserImport.Target?): Intent =
            Intent(context, InstagramLoginActivity::class.java)
                .putExtra(EXTRA_POST, target?.let(InstagramBrowserImport::targetUrl))
    }
}
