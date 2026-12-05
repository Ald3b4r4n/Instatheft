package br.com.antoniorafael.instatheft.data

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal class InstagramLoginDiagnostics {
    private val events = mutableStateListOf<String>()
    private var startTime = 0L
    var active by mutableStateOf(false)
        private set

    fun start(currentPage: String?, desktop: Boolean) {
        events.clear()
        startTime = SystemClock.elapsedRealtime()
        active = true
        note("mode ${if (desktop) "desktop" else "mobile"}")
        note("current page ${instagramLoginRoute(currentPage)}")
    }

    fun note(event: String) {
        if (!active || events.lastOrNull()?.substringAfter(" ms ") == event) return
        if (events.size >= 96) events.removeAt(0)
        events.add("+${SystemClock.elapsedRealtime() - startTime} ms $event")
    }

    fun text(): String = events.joinToString("\n")
}

/** Identifica a etapa do login sem guardar URL, parâmetros, nome de usuário ou cookies. */
internal fun instagramLoginRoute(raw: String?): String {
    if (raw == "about:blank") return "blank"
    if (raw?.startsWith("intent:") == true || raw?.startsWith("instagram:") == true) return "open native app"
    val url = raw?.toHttpUrlOrNull() ?: return "unknown destination"
    if (!url.isHttps || url.port != 443) return "unsupported destination"
    if (url.host == "www.google.com" || url.host.inDomain("recaptcha.net")) return "verification provider"
    if (url.host.inDomain("facebook.com") || url.host.inDomain("meta.com")) return "Meta authentication"
    if (!url.host.inDomain("instagram.com")) return "external destination"
    val path = url.encodedPath.lowercase()
    return when {
        path == "/" -> "Instagram home"
        path.startsWith("/challenge") || path.startsWith("/checkpoint") || path.startsWith("/auth_platform") ||
            path.contains("two_step_verification") -> "Instagram verification"
        path.startsWith("/accounts/login") -> "Instagram sign-in"
        path.startsWith("/accounts/edit") -> "Instagram account settings"
        else -> when (InstagramBrowserImport.targetAt(raw)?.kind) {
            null -> "Instagram page"
            "story" -> "Instagram story"
            "highlight" -> "Instagram highlight"
            "profile" -> "Instagram profile"
            else -> "Instagram post"
        }
    }
}

private fun String.inDomain(domain: String) = this == domain || endsWith(".$domain")

internal fun instagramAuthHttpEvent(stage: String, method: String, status: Int, redirect: Boolean): String? {
    if (stage !in setOf("sign-in", "verification", "Meta authentication", "GraphQL", "media API")) return null
    if (method !in setOf("GET", "POST") || status !in 100..599) return null
    return "$method $stage HTTP $status" + if (redirect) " redirect" else ""
}

private val importTrace = Regex("""(page|api|html|rendered|import|image|video|story|highlight|profile)( ([a-z_-]{1,16}|[0-9]{1,4})){1,10}""")

/** Etapas da importação vindas da extensão: só palavras e números fixos, nunca endereços ou ids longos. */
internal fun instagramImportTrace(entry: String?): String? =
    entry?.takeIf { it.length <= 120 && importTrace.matches(it) }?.let { "import: $it" }
