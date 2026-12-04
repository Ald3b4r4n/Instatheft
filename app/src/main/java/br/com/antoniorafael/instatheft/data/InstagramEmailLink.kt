package br.com.antoniorafael.instatheft.data

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Link de login enviado pelo próprio Instagram por email ("Entrar como…").
 * Só aceita endereços HTTPS do instagram.com; o link nunca é registrado no diagnóstico.
 */
internal object InstagramEmailLink {

    private val URL = Regex("""https://\S+""", RegexOption.IGNORE_CASE)

    fun parse(text: String?): String? {
        if (text.isNullOrBlank()) return null
        return URL.findAll(text).firstNotNullOfOrNull { match ->
            val url = match.value.trimEnd('.', ',', ')', ']', '>', '"', '\'').toHttpUrlOrNull() ?: return@firstNotNullOfOrNull null
            (unwrapGoogle(url) ?: url).takeIf(::isInstagram)?.toString()
        }
    }

    /** O Gmail às vezes entrega o link embrulhado em google.com/url?q=… */
    private fun unwrapGoogle(url: HttpUrl): HttpUrl? {
        if (url.host != "www.google.com" || url.encodedPath != "/url") return null
        return (url.queryParameter("q") ?: url.queryParameter("url"))?.toHttpUrlOrNull()
    }

    private fun isInstagram(url: HttpUrl): Boolean =
        url.isHttps && url.port == 443 && url.username.isEmpty() && url.password.isEmpty() &&
            (url.host == "instagram.com" || url.host.endsWith(".instagram.com"))
}
