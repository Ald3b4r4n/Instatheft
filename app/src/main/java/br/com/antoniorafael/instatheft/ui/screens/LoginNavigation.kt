package br.com.antoniorafael.instatheft.ui.screens

import br.com.antoniorafael.instatheft.data.InstagramSession
import java.net.URLDecoder

/** Regras de navegação da WebView de login (puro, testado em LoginNavigationTest). */
sealed interface LoginNavigation {
    data object Allow : LoginNavigation
    data object Block : LoginNavigation
    data class Redirect(val url: String) : LoginNavigation

    companion object {
        private val ALLOWED_HOSTS = listOf("instagram.com", "facebook.com")

        fun resolve(url: String): LoginNavigation {
            val scheme = url.substringBefore(':', "").lowercase()
            if (scheme == "https" || scheme == "http") {
                return if (isAllowedHost(hostOf(url))) Allow else Block
            }
            // intent://…#Intent;…;S.browser_fallback_url=https%3A%2F%2F…;end
            if (scheme == "intent") {
                fallbackUrl(url)?.takeIf { isAllowedHost(hostOf(it)) }?.let { return Redirect(it) }
            }
            // instagram://, fb://, intent sem reserva válida: não sai do login, volta ao formulário.
            return Redirect(InstagramSession.LOGIN_URL)
        }

        /** Host + caminho, sem query nem fragmento (que podem levar tokens). Para o diagnóstico. */
        fun describe(url: String): String {
            val host = hostOf(url) ?: return url.substringBefore(':', "?") + ":"
            val path = url.substringAfter("://").substringAfter(host, "").substringBefore('?').substringBefore('#')
                .let { p -> if (p.startsWith(":")) p.substringAfter('/', "").let { "/$it" } else p }
            return host + path.ifEmpty { "/" }
        }

        internal fun hostOf(url: String): String? =
            Regex("""^[a-zA-Z][a-zA-Z0-9+.-]*://([^/?#:@]+)""").find(url)?.groupValues?.get(1)?.lowercase()

        internal fun fallbackUrl(intentUrl: String): String? {
            val raw = Regex("""S\.browser_fallback_url=([^;]+)""").find(intentUrl)?.groupValues?.get(1)
                ?: Regex("""[?&]fall_back_url=([^&#]+)""").find(intentUrl)?.groupValues?.get(1)
                ?: return null
            return runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrNull()
                ?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
        }

        private fun isAllowedHost(host: String?): Boolean {
            val h = host ?: return false
            return ALLOWED_HOSTS.any { h == it || h.endsWith(".$it") }
        }
    }
}
