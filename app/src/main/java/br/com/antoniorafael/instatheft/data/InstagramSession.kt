package br.com.antoniorafael.instatheft.data

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebStorage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import kotlin.coroutines.resume

sealed interface SessionState {
    data object LoggedOut : SessionState
    data class LoggedIn(val userId: String, val username: String?) : SessionState
}

/** Credenciais de uma sessão já aberta (cookies), nunca a senha. */
data class SessionCredentials(val cookieHeader: String, val csrfToken: String?, val userId: String, val userAgent: String)

/**
 * Sessão opcional do Instagram, usada só para posts de perfis privados que a conta segue.
 *
 * Duas formas de abrir a sessão, ambas sem o app ver a senha:
 *  - login no site oficial do Instagram dentro de uma WebView;
 *  - importação do cookie `sessionid` de um navegador onde o usuário já entrou.
 * Ficam apenas os cookies da sessão, no armazenamento privado da WebView deste app.
 */
class InstagramSession(private val context: Context) {

    private val _state = MutableStateFlow<SessionState>(SessionState.LoggedOut)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    private val cookies: CookieManager? by lazy { runCatching { CookieManager.getInstance() }.getOrNull() }

    /**
     * User-Agent real da WebView do aparelho. Na 1.1.2 o login fingia ser Chrome desktop, mas a WebView
     * continua se identificando como Android (client hints): o Instagram via um "tablet" inconsistente,
     * mostrava "Tenha a experiência completa com o app para tablet" e não abria a sessão.
     * O login e as chamadas autenticadas usam o mesmo UA, para a sessão vir de um único "navegador".
     * A tela "Abrir Instagram" do UA de celular não atrapalha: o login começa direto em /accounts/login/
     * e os links intent:// são tratados por LoginNavigation.
     */
    val userAgent: String by lazy {
        runCatching { WebSettings.getDefaultUserAgent(context) }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: InstagramExtractor.DESKTOP_UA
    }

    /** Relê os cookies (no início do app e ao fim do login). */
    fun refresh(knownUsername: String? = null) {
        val parsed = parseCookies(cookies?.getCookie(BASE_URL))
        val userId = parsed["ds_user_id"]
        _state.value = if (parsed["sessionid"].isNullOrBlank() || userId.isNullOrBlank()) {
            SessionState.LoggedOut
        } else {
            SessionState.LoggedIn(userId, knownUsername ?: (_state.value as? SessionState.LoggedIn)?.username)
        }
    }

    fun setUsername(username: String?) {
        val current = _state.value as? SessionState.LoggedIn ?: return
        _state.value = current.copy(username = username)
    }

    fun credentials(): SessionCredentials? {
        val raw = cookies?.getCookie(BASE_URL) ?: return null
        val parsed = parseCookies(raw)
        val userId = parsed["ds_user_id"] ?: return null
        if (parsed["sessionid"].isNullOrBlank()) return null
        return SessionCredentials(raw, parsed["csrftoken"], userId, userAgent)
    }

    fun flush() {
        cookies?.flush()
    }

    /** Nomes dos cookies relevantes presentes agora (para o diagnóstico; nunca os valores). */
    fun cookieFlags(): Map<String, Boolean> {
        val parsed = parseCookies(cookies?.getCookie(BASE_URL))
        return listOf("sessionid", "ds_user_id", "csrftoken").associateWith { !parsed[it].isNullOrBlank() }
    }

    sealed interface ImportResult {
        data class Success(val username: String?) : ImportResult
        data object InvalidFormat : ImportResult
        data object Rejected : ImportResult
        data class Failed(val detail: String) : ImportResult
    }

    /**
     * Importa uma sessão aberta pelo próprio usuário num navegador (valor do cookie `sessionid`).
     * Valida no Instagram antes de salvar; só grava os cookies se a sessão for aceita.
     */
    suspend fun importSession(input: String, client: OkHttpClient): ImportResult {
        val parsed = parseSessionInput(input) ?: return ImportResult.InvalidFormat
        val cookieHeader = "sessionid=${parsed.sessionId}; ds_user_id=${parsed.userId}"

        val (code, body, setCookies) = try {
            withContext(Dispatchers.IO) {
                val request = Request.Builder()
                    .url("https://www.instagram.com/api/v1/users/${parsed.userId}/info/")
                    .header("User-Agent", userAgent)
                    .header("Cookie", cookieHeader)
                    .header("X-IG-App-ID", "936619743392459")
                    .header("X-Requested-With", "XMLHttpRequest")
                    .header("Referer", "https://www.instagram.com/")
                    .build()
                client.newCall(request).execute().use { res ->
                    Triple(res.code, res.body?.string().orEmpty(), res.headers("Set-Cookie"))
                }
            }
        } catch (e: java.io.IOException) {
            return ImportResult.Failed(e.javaClass.simpleName)
        }

        if (code == 401 || code == 403 || body.contains("\"login_required\"") || body.contains("\"require_login\":true")) {
            return ImportResult.Rejected
        }
        if (code !in 200..299) return ImportResult.Failed("HTTP $code")
        val username = Regex(""""username"\s*:\s*"([^"]+)"""").find(body)?.groupValues?.get(1)
            ?: return ImportResult.Failed("sem username")

        val csrf = setCookies.firstNotNullOfOrNull { Regex("""^csrftoken=([^;]+)""").find(it)?.groupValues?.get(1) }
        withContext(Dispatchers.Main) {
            val manager = cookies ?: return@withContext
            val attrs = "Domain=.instagram.com; Path=/; Secure; Max-Age=31536000"
            manager.setCookie(BASE_URL, "sessionid=${parsed.sessionId}; $attrs; HttpOnly")
            manager.setCookie(BASE_URL, "ds_user_id=${parsed.userId}; $attrs")
            if (csrf != null) manager.setCookie(BASE_URL, "csrftoken=$csrf; $attrs")
            manager.flush()
        }
        refresh(username)
        return if (_state.value is SessionState.LoggedIn) ImportResult.Success(username) else ImportResult.Failed("cookie")
    }

    suspend fun logout() {
        val manager = cookies
        if (manager != null) {
            suspendCancellableCoroutine { cont -> manager.removeAllCookies { cont.resume(Unit) } }
            manager.flush()
        }
        runCatching { WebStorage.getInstance().deleteAllData() }
        _state.value = SessionState.LoggedOut
    }

    companion object {
        const val BASE_URL = "https://www.instagram.com"
        const val LOGIN_URL = "https://www.instagram.com/accounts/login/"

        data class ParsedSession(val sessionId: String, val userId: String)

        /**
         * Aceita o valor puro do `sessionid` ou uma linha de cookies ("sessionid=…; ds_user_id=…").
         * O sessionid começa com o ID numérico da conta seguido de ":" (codificado como %3A).
         */
        internal fun parseSessionInput(input: String): ParsedSession? {
            val text = input.trim().trim('"', '\'')
            if (text.isEmpty()) return null
            val raw = if (text.contains("sessionid=")) parseCookies(text)["sessionid"] ?: return null else text
            val encoded = raw.trim().trim('"').replace(":", "%3A")
            val userId = encoded.substringBefore("%3A", "")
            if (userId.isEmpty() || !userId.all(Char::isDigit) || !encoded.contains("%3A")) return null
            if (encoded.any { it.isWhitespace() || it == ';' } || encoded.length < 20) return null
            return ParsedSession(encoded, userId)
        }

        internal fun parseCookies(raw: String?): Map<String, String> =
            raw.orEmpty().split(';').mapNotNull { part ->
                val i = part.indexOf('=')
                if (i <= 0) null else part.substring(0, i).trim() to part.substring(i + 1).trim()
            }.toMap()
    }
}
