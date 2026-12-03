package br.com.antoniorafael.instatheft.ui.screens

import java.net.URLDecoder

/** Regras de navegação da WebView de login (puro, testado em LoginNavigationTest). */
sealed interface LoginNavigation {
    data object Allow : LoginNavigation
    data object Block : LoginNavigation
    data class Redirect(val url: String) : LoginNavigation

    companion object {
        /**
         * Sites que fazem parte do login oficial: Instagram, Facebook, a plataforma de autenticação
         * da Meta e o reCAPTCHA do Google (verificação "Não sou um robô").
         */
        private val ALLOWED_HOSTS = listOf(
            "instagram.com", "facebook.com", "meta.com",
            "google.com", "gstatic.com", "recaptcha.net",
        )

        /** Destinos aceitos como reserva de links intent:// (nunca a loja de apps). */
        private val FALLBACK_HOSTS = listOf("instagram.com", "facebook.com", "meta.com")

        /** Esquemas internos do navegador, usados pelas próprias páginas (iframes, arquivos gerados). */
        private val BROWSER_SCHEMES = setOf("about", "blob", "data", "javascript")

        /**
         * @param isMainFrame só a navegação da página principal é filtrada; quadros internos
         * (reCAPTCHA, verificação da Meta) seguem livres, como em qualquer navegador.
         *
         * Nunca recarrega o formulário por conta própria: na 1.1.2 links de app (intent://,
         * instagram://) voltavam para /accounts/login/, o que podia interromper o fluxo depois
         * da verificação e prender o usuário num ciclo login → "Não sou um robô" → login.
         */
        fun resolve(url: String, isMainFrame: Boolean = true): LoginNavigation {
            val scheme = url.substringBefore(':', "").lowercase()
            if (scheme in BROWSER_SCHEMES) return Allow
            if (scheme == "https" || scheme == "http") {
                return if (!isMainFrame || isAllowedHost(hostOf(url))) Allow else Block
            }
            // intent://…#Intent;…;S.browser_fallback_url=https%3A%2F%2F…;end
            if (scheme == "intent" && isMainFrame) {
                fallbackUrl(url)?.takeIf { matches(hostOf(it), FALLBACK_HOSTS) }?.let { return Redirect(it) }
            }
            // instagram://, fb://, intent sem reserva válida: o app oficial não é aberto; a página fica onde está.
            return Block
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

        private fun isAllowedHost(host: String?): Boolean =
            host != "play.google.com" && matches(host, ALLOWED_HOSTS)

        private fun matches(host: String?, domains: List<String>): Boolean {
            val h = host ?: return false
            return domains.any { h == it || h.endsWith(".$it") }
        }
    }
}
