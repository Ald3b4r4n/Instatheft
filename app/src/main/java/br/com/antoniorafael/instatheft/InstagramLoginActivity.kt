package br.com.antoniorafael.instatheft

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
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import br.com.antoniorafael.instatheft.data.InstagramUrl
import br.com.antoniorafael.instatheft.data.ThemeMode
import br.com.antoniorafael.instatheft.ui.theme.InstatheftTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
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
    private var pending by mutableStateOf<ImportRequest?>(null)
    private var sequence = 0
    private var importTimeout: Job? = null
    private var view: GeckoView? = null
    private val requestedPost by lazy { InstagramBrowserImport.postAt(intent.getStringExtra(EXTRA_POST)) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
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
        } else {
            messageId = R.string.instagram_browser_unavailable
        }
        session.open((application as InstatheftApp).instagramRuntime)
        session.loadUri(requestedPost?.let(InstagramBrowserImport::postUrl) ?: LOGIN_URL)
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
                    page = url
                    clearImport()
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
                return if (allowed || request.uri == "about:blank") GeckoResult.allow() else GeckoResult.deny()
            }
        }
        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                loading = true
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                loading = false
                if (!success) messageId = R.string.instagram_browser_load_failed
            }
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
            connected.setDelegate(object : WebExtension.PortDelegate {
                override fun onPortMessage(message: Any, source: WebExtension.Port) {
                    val request = pending ?: return
                    val reply = message as? JSONObject ?: return
                    if (port !== source || reply.optInt("id", -1) != request.id) return
                    clearImport()
                    val raw = reply.optJSONObject("payload")?.toString()
                    val post = InstagramBrowserImport.parse(raw)
                    if (post == null || InstagramBrowserImport.postAt(page) != request.post ||
                        !InstagramBrowserImport.matchesPost(post, request.post)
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
        val post = InstagramBrowserImport.postAt(page) ?: return
        if (pending != null) return
        val request = ImportRequest(++sequence, post)
        pending = request
        messageId = null
        connected.postMessage(JSONObject().put("action", "import").put("id", request.id))
        importTimeout = lifecycleScope.launch {
            delay(10_000)
            if (pending == request) {
                pending = null
                messageId = R.string.instagram_browser_no_media
            }
        }
    }

    private fun clearImport() {
        importTimeout?.cancel()
        importTimeout = null
        pending = null
    }

    @Composable
    private fun BrowserScreen() {
        val currentPost = InstagramBrowserImport.postAt(page)
        BackHandler(canGoBack) { session.goBack() }
        Scaffold { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = ::finish) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_close))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.instagram_browser_title), style = MaterialTheme.typography.titleMedium)
                        Text(page?.toHttpUrlOrNull()?.host ?: "www.instagram.com", maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { session.loadUri(LOGIN_URL) }, enabled = session.isOpen) {
                        Text(stringResource(R.string.instagram_browser_sign_in))
                    }
                }
                if (loading || pending != null) LinearProgressIndicator(Modifier.fillMaxWidth())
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
                            onClick = { if (port == null) session.reload() else importPost() },
                            enabled = extension != null && !loading && pending == null,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(stringResource(if (port == null && !loading) R.string.instagram_browser_reload else R.string.instagram_browser_import)) }
                        requestedPost != null -> Button(
                            onClick = { session.loadUri(InstagramBrowserImport.postUrl(requireNotNull(requestedPost))) },
                            enabled = session.isOpen && !loading,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(stringResource(R.string.instagram_browser_open_post)) }
                        else -> Text(stringResource(R.string.instagram_browser_hint), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        clearImport()
        extension?.let { session.webExtensionController.setMessageDelegate(it, null, NATIVE_APP) }
        port?.disconnect()
        view?.releaseSession()
        if (session.isOpen) session.close()
        super.onDestroy()
    }

    private data class ImportRequest(val id: Int, val post: InstagramUrl.Parsed.Post)

    companion object {
        private const val EXTRA_POST = "instagramPost"
        private const val LOGIN_URL = "https://www.instagram.com/accounts/login/"
        private const val EXTENSION_RESOURCE = "resource://android/assets/instagram-extension/"
        private const val EXTENSION_ID = "instagram@instatheft.local"
        private const val NATIVE_APP = "instatheftInstagram"
        private val authDomains = setOf("instagram.com", "facebook.com", "meta.com", "recaptcha.net")

        internal fun intent(context: Context, post: InstagramUrl.Parsed.Post?): Intent =
            Intent(context, InstagramLoginActivity::class.java)
                .putExtra(EXTRA_POST, post?.let(InstagramBrowserImport::postUrl))
    }
}
