package br.com.antoniorafael.instatheft.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/**
 * Baixa posts públicos do TikTok direto no aparelho, sem servidor intermediário.
 *
 * A página pública do post (versão para celular) traz o endereço do vídeo, da música e das
 * fotos. O servidor de vídeo só entrega o arquivo para quem tem os cookies que essa mesma página
 * criou (`tt_chain_token`), então eles seguem junto com o download. Se o TikTok responder com a
 * verificação anti-robô, o app para e avisa; não tenta contorná-la.
 */
class TikTokExtractor(client: OkHttpClient) {

    private val baseClient = client

    suspend fun fetch(parsed: TikTokUrl.Parsed): InstagramPost = withContext(Dispatchers.IO) {
        val jar = MemoryCookieJar()
        val client = baseClient.newBuilder().cookieJar(jar).followRedirects(true).build()

        val (pageUrl, id) = when (parsed) {
            is TikTokUrl.Parsed.Post -> TikTokUrl.postUrl(parsed.id, parsed.username, parsed.kind) to parsed.id
            is TikTokUrl.Parsed.Short -> resolveShort(client, parsed.url)
            TikTokUrl.Parsed.Invalid -> throw ExtractionException(ExtractionException.Reason.INVALID_LINK)
        }

        val request = Request.Builder().url(pageUrl)
            .header("User-Agent", MOBILE_UA)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "pt-BR,pt;q=0.9,en;q=0.8")
            .header("Sec-Fetch-Dest", "document")
            .header("Sec-Fetch-Mode", "navigate")
            .header("Sec-Fetch-Site", "none")
            .build()
        val html = try {
            client.newCall(request).execute().use { res ->
                if (res.code == 404) throw ExtractionException(ExtractionException.Reason.NOT_FOUND, "TikTok HTTP 404")
                if (res.code == 429) throw ExtractionException(ExtractionException.Reason.RATE_LIMITED, "TikTok HTTP 429")
                if (!res.isSuccessful) throw ExtractionException(ExtractionException.Reason.NETWORK, "TikTok HTTP ${res.code}")
                res.body?.string().orEmpty()
            }
        } catch (e: IOException) {
            throw ExtractionException(ExtractionException.Reason.NETWORK, e.javaClass.simpleName, e)
        }

        when (val result = TikTokParser.parsePage(html, id)) {
            is TikTokParser.Result.Found -> result.post.copy(downloadHeaders = downloadHeaders(jar))
            is TikTokParser.Result.Status -> throw ExtractionException(
                if (result.code == TikTokParser.STATUS_PRIVATE) ExtractionException.Reason.TIKTOK_PRIVATE
                else ExtractionException.Reason.NOT_FOUND,
                "TikTok status ${result.code}",
            )
            TikTokParser.Result.Blocked -> throw ExtractionException(ExtractionException.Reason.RATE_LIMITED, "TikTok WAF")
            TikTokParser.Result.Unknown -> throw ExtractionException(ExtractionException.Reason.PARSE, "TikTok")
        }
    }

    /** Segue o link curto até a página do post e devolve o endereço e o ID. */
    private fun resolveShort(client: OkHttpClient, url: String): Pair<String, String?> {
        val noRedirect = client.newBuilder().followRedirects(false).followSslRedirects(false).build()
        var current = url
        repeat(5) {
            val request = Request.Builder().url(current).header("User-Agent", MOBILE_UA).build()
            val location = try {
                noRedirect.newCall(request).execute().use { res -> if (res.isRedirect) res.header("Location") else null }
            } catch (e: IOException) {
                throw ExtractionException(ExtractionException.Reason.NETWORK, e.javaClass.simpleName, e)
            } ?: return@repeat
            val next = Request.Builder().url(current).build().url.resolve(location)?.toString() ?: return@repeat
            val parsed = TikTokUrl.parse(next)
            if (parsed is TikTokUrl.Parsed.Post) return TikTokUrl.postUrl(parsed.id, parsed.username, parsed.kind) to parsed.id
            current = next
        }
        // Link curto inválido ou expirado: o TikTok manda para a página inicial.
        throw ExtractionException(ExtractionException.Reason.NOT_FOUND, "TikTok short link")
    }

    private fun downloadHeaders(jar: MemoryCookieJar): Map<String, String> = buildMap {
        put("User-Agent", MOBILE_UA)
        put("Referer", "https://www.tiktok.com/")
        jar.header()?.let { put("Cookie", it) }
    }

    /** Guarda os cookies só durante uma busca. */
    private class MemoryCookieJar : CookieJar {
        private val cookies = LinkedHashMap<String, Cookie>()

        @Synchronized
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            cookies.filter { it.domain.endsWith("tiktok.com") }.forEach { this.cookies[it.name] = it }
        }

        @Synchronized
        override fun loadForRequest(url: HttpUrl): List<Cookie> = cookies.values.filter { it.matches(url) }

        @Synchronized
        fun header(): String? = cookies.values.joinToString("; ") { "${it.name}=${it.value}" }.takeIf { it.isNotEmpty() }
    }

    companion object {
        const val MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Mobile Safari/537.36"
    }
}
