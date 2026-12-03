package br.com.antoniorafael.instatheft.data

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebStorage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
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
 * O login acontece no site oficial do Instagram dentro de uma WebView: o app nunca vê nem guarda a senha.
 * Ficam apenas os cookies da sessão, no armazenamento privado da WebView deste app.
 */
class InstagramSession(private val context: Context) {

    private val _state = MutableStateFlow<SessionState>(SessionState.LoggedOut)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    private val cookies: CookieManager? by lazy { runCatching { CookieManager.getInstance() }.getOrNull() }

    /**
     * User-Agent do Chrome do aparelho (o da WebView sem o marcador "; wv"). O login e as chamadas
     * autenticadas usam o mesmo, para a sessão não parecer vir de dois navegadores diferentes.
     */
    val userAgent: String by lazy {
        runCatching { WebSettings.getDefaultUserAgent(context) }
            .map { it.replace("; wv", "").replace(Regex("""\s*Version/\d+(\.\d+)*"""), "") }
            .getOrDefault(InstagramExtractor.DESKTOP_UA)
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

        internal fun parseCookies(raw: String?): Map<String, String> =
            raw.orEmpty().split(';').mapNotNull { part ->
                val i = part.indexOf('=')
                if (i <= 0) null else part.substring(0, i).trim() to part.substring(i + 1).trim()
            }.toMap()
    }
}
