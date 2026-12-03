package br.com.antoniorafael.instatheft.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup
import android.view.autofill.AutofillManager
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.rounded.Key
import androidx.compose.ui.platform.LocalContext
import android.content.ClipData
import android.content.Intent
import android.os.Build
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceResponse
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import br.com.antoniorafael.instatheft.BuildConfig
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import br.com.antoniorafael.instatheft.ui.theme.MonoStyle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import br.com.antoniorafael.instatheft.R
import br.com.antoniorafael.instatheft.data.InstagramSession

/**
 * Login no site oficial do Instagram, dentro de uma WebView.
 * A senha é digitada na página do próprio Instagram: o app só observa os cookies para saber
 * quando a sessão foi criada e então fecha esta tela.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LoginDialog(
    userAgent: String,
    onPageLoaded: () -> Unit,
    cookieFlags: () -> Map<String, Boolean>,
    onImport: () -> Unit,
    onClose: () -> Unit,
) {
    var progress by remember { mutableStateOf(0f) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var currentPage by remember { mutableStateOf("") }
    var lastBlocked by remember { mutableStateOf("") }
    var flags by remember { mutableStateOf(cookieFlags()) }
    var cookieNames by remember { mutableStateOf(emptySet<String>()) }
    val debug = LoginDebugLog
    fun pageEvent(url: String?) {
        if (url != null) currentPage = LoginNavigation.describe(url)
        flags = cookieFlags()
        // Debug: registra só os NOMES dos cookies quando mudam, nunca os valores.
        val names = runCatching {
            InstagramSession.parseCookies(CookieManager.getInstance().getCookie(InstagramSession.BASE_URL)).keys.toSortedSet()
        }.getOrDefault(sortedSetOf())
        if (names != cookieNames) {
            cookieNames = names
            debug.add("cookies: ${names.joinToString(", ").ifEmpty { "(nenhum)" }}")
        }
        onPageLoaded()
    }
    LaunchedEffect(Unit) {
        val webViewVersion = runCatching { WebView.getCurrentWebViewPackage()?.versionName }.getOrNull()
        debug.add("abrir login: app ${BuildConfig.VERSION_NAME}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ${Build.MANUFACTURER} ${Build.MODEL}, WebView $webViewVersion")
        debug.add("UA: $userAgent")
        debug.add("captura de respostas: ${if (debug.captureResponses) "ligada" else "desligada"}")
    }
    // O login do Instagram é feito por XHR: a sessão pode surgir sem nenhuma navegação.
    LaunchedEffect(Unit) {
        while (true) {
            delay(1500)
            pageEvent(null)
        }
    }
    val context = LocalContext.current
    val autofillEnabled = remember {
        // isEnabled = existe um serviço de autofill ativo para o usuário.
        // (hasEnabledAutofillServices() só diz se ESTE app é o serviço, por isso não serve aqui.)
        runCatching { context.getSystemService(AutofillManager::class.java)?.isEnabled == true }
            .getOrDefault(false)
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        BackHandler {
            val wv = webView
            if (wv != null && wv.canGoBack()) wv.goBack() else onClose()
        }
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_close))
                    }
                    Text(stringResource(R.string.login_title), style = MaterialTheme.typography.titleLarge)
                }
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(stringResource(R.string.login_banner), style = MaterialTheme.typography.bodySmall)
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Key, contentDescription = null, Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(
                                stringResource(if (autofillEnabled) R.string.login_autofill_hint else R.string.login_autofill_off),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = onImport,
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(stringResource(R.string.login_import_link), style = MaterialTheme.typography.labelLarge)
                            }
                            TextButton(onClick = {
                                debug.captureResponses = !debug.captureResponses
                                debug.add("captura de respostas: ${if (debug.captureResponses) "ligada (recarregando)" else "desligada"}")
                                // Recarrega para a captura valer desde o início da página de login.
                                if (debug.captureResponses) webView?.loadUrl(InstagramSession.LOGIN_URL)
                            }) {
                                Text(
                                    stringResource(if (debug.captureResponses) R.string.login_debug_off else R.string.login_debug_on),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                        // Diagnóstico: página atual (sem parâmetros) e quais cookies existem, nunca os valores.
                        Text(
                            stringResource(R.string.login_diag, currentPage.ifEmpty { "…" }, flags.entries.joinToString("  ") { (name, ok) -> "$name ${if (ok) "✓" else "✗"}" }),
                            style = MonoStyle,
                        )
                        if (lastBlocked.isNotEmpty()) {
                            Text(stringResource(R.string.login_diag_blocked, lastBlocked), style = MonoStyle)
                        }
                    }
                }
                if (debug.captureResponses) {
                    LoginDebugPanel(Modifier.fillMaxWidth().height(200.dp))
                }
                if (progress in 0f..0.99f) {
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { context ->
                            WebView(context).apply {
                                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                // UA real do aparelho (o mesmo das chamadas autenticadas), sem disfarce.
                                settings.userAgentString = userAgent
                                settings.setSupportMultipleWindows(false)
                                // Preenchimento automático (Google, Samsung Pass, Bitwarden, 1Password…):
                                // a WebView informa o domínio instagram.com e os campos de usuário/senha
                                // ao serviço de autofill do sistema, que sugere a conta salva e oferece salvar.
                                importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_YES
                                isFocusable = true
                                isFocusableInTouchMode = true
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                webChromeClient = object : android.webkit.WebChromeClient() {
                                    override fun onProgressChanged(view: WebView, newProgress: Int) {
                                        progress = newProgress / 100f
                                    }

                                    override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                                        val text = message.message().orEmpty()
                                        when {
                                            text.startsWith("[instatheft] ") -> debug.add("js: " + text.removePrefix("[instatheft] "))
                                            debug.captureResponses && message.messageLevel() == ConsoleMessage.MessageLevel.ERROR ->
                                                debug.add("console erro: $text")
                                        }
                                        return true
                                    }
                                }
                                webViewClient = object : WebViewClient() {
                                    // Só deixa navegar por http(s) dentro do Instagram/Facebook (login, 2FA, desafio).
                                    // Links "Abrir Instagram" (intent://, instagram://) tentariam abrir o app oficial:
                                    // aproveitamos o endereço web de reserva, quando há, ou voltamos ao formulário.
                                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                        val url = request.url.toString()
                                        val target = LoginNavigation.resolve(url, request.isForMainFrame)
                                        debug.add(
                                            "nav ${if (request.isForMainFrame) "página" else "quadro"} " +
                                                "${request.method} ${LoginNavigation.describe(url)} → " +
                                                when (target) {
                                                    LoginNavigation.Allow -> "ok"
                                                    LoginNavigation.Block -> "bloqueado"
                                                    is LoginNavigation.Redirect -> "redireciona ${LoginNavigation.describe(target.url)}"
                                                } + if (request.isRedirect) " (redirect)" else "",
                                        )
                                        return when (target) {
                                            LoginNavigation.Allow -> false
                                            LoginNavigation.Block -> {
                                                lastBlocked = LoginNavigation.describe(url)
                                                true
                                            }
                                            is LoginNavigation.Redirect -> {
                                                view.loadUrl(target.url)
                                                true
                                            }
                                        }
                                    }

                                    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                                        url?.let { debug.add("início ${LoginNavigation.describe(it)}") }
                                        if (debug.captureResponses) view.evaluateJavascript(DEBUG_HOOK_JS, null)
                                        pageEvent(url)
                                    }

                                    override fun onPageFinished(view: WebView, url: String?) {
                                        url?.let { debug.add("fim ${LoginNavigation.describe(it)}") }
                                        if (debug.captureResponses) view.evaluateJavascript(DEBUG_HOOK_JS, null)
                                        pageEvent(url)
                                        // Na tela de login, foca o campo de usuário: o gerenciador de senhas
                                        // do sistema já mostra a conta do Instagram salva.
                                        if (url?.contains("/accounts/login") == true) {
                                            view.requestFocus(View.FOCUS_DOWN)
                                            view.evaluateJavascript(FOCUS_USERNAME_JS, null)
                                        }
                                    }
                                    override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                                        url?.let { debug.add("histórico ${LoginNavigation.describe(it)}") }
                                        pageEvent(url)
                                    }

                                    override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                                        val url = request.url.toString()
                                        if (request.isForMainFrame || isAuthUrl(url)) {
                                            debug.add("HTTP ${response.statusCode} ${request.method} ${LoginNavigation.describe(url)}")
                                        }
                                    }

                                    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                        val url = request.url.toString()
                                        if (request.isForMainFrame || isAuthUrl(url)) {
                                            debug.add("erro ${error.errorCode} ${error.description} ${LoginNavigation.describe(url)}")
                                        }
                                    }
                                }
                                loadUrl(InstagramSession.LOGIN_URL)
                                webView = this
                            }
                        },
                        onRelease = { it.stopLoading(); it.destroy() },
                    )
                }
            }
        }
    }
}

/**
 * O formulário do Instagram é montado por JavaScript depois do carregamento: espera até ~8 s
 * pelo campo de usuário e o foca uma única vez (sem preencher nada; quem preenche é o autofill).
 */
private const val FOCUS_USERNAME_JS = """
(function () {
  if (window.__instatheftFocused) return;
  var tries = 0;
  var timer = setInterval(function () {
    var el = document.querySelector('input[name="username"]') ||
             document.querySelector('input[name="email"]') ||
             document.querySelector('input[autocomplete="username"]');
    if (el || ++tries > 40) {
      clearInterval(timer);
      if (el && !el.value) { window.__instatheftFocused = true; el.focus(); el.click(); }
    }
  }, 200);
})();
"""

private fun isAuthUrl(url: String): Boolean =
    Regex("login|auth|challenge|checkpoint|captcha|bloks|two_factor|onetap", RegexOption.IGNORE_CASE).containsMatchIn(url.substringBefore('?'))

/** Painel com o registro de depuração e ações para copiar/compartilhar. */
@Composable
private fun LoginDebugPanel(modifier: Modifier) {
    val log = LoginDebugLog
    val listState = rememberLazyListState()
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(log.lines.size) {
        if (log.lines.isNotEmpty()) listState.scrollToItem(log.lines.size - 1)
    }
    Surface(modifier, color = MaterialTheme.colorScheme.surfaceVariant) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.login_debug_title), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Instatheft debug", log.text()))) }
                }) { Text(stringResource(R.string.login_debug_copy)) }
                TextButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, log.text())
                    runCatching { context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }) { Text(stringResource(R.string.login_debug_share)) }
            }
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                items(log.lines) { line -> Text(line, style = MonoStyle) }
            }
        }
    }
}
