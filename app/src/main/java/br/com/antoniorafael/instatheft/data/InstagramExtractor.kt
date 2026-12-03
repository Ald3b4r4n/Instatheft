package br.com.antoniorafael.instatheft.data

import br.com.antoniorafael.instatheft.data.ExtractionException.Reason
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException

/**
 * Extrai as mídias de um post público direto do aparelho — sem servidor intermediário.
 *
 * Estratégia (em ordem):
 *  1. Página pública de incorporação (`/embed/captioned/`), a mesma usada por sites que incorporam posts.
 *  2. Consulta GraphQL pública da web (usada pelo próprio site para visitantes sem login),
 *     necessária quando a incorporação não traz a URL do vídeo.
 */
class InstagramExtractor(private val client: OkHttpClient) {

    suspend fun fetch(shortcode: String): InstagramPost = withContext(Dispatchers.IO) {
        var partial: InstagramPost? = null
        var lastError: ExtractionException? = null

        for (source in listOf(::fromEmbed, ::fromGraphQl)) {
            try {
                val post = source(shortcode) ?: continue
                if (post.isComplete) return@withContext post
                if (partial == null) partial = post
            } catch (e: ExtractionException) {
                lastError = e
                if (e.reason == Reason.NOT_FOUND) break
            } catch (e: IOException) {
                lastError = ExtractionException(Reason.NETWORK, e.message, e)
            }
        }

        partial?.onlyDownloadable()?.takeIf { it.items.isNotEmpty() }?.let { return@withContext it }
        throw lastError ?: ExtractionException(Reason.PRIVATE)
    }

    private fun fromEmbed(shortcode: String): InstagramPost? {
        // A incorporação só devolve a mídia quando a requisição se parece com o carregamento de um
        // <iframe> num site de terceiros; sem os cabeçalhos Sec-Fetch-* o Instagram responde 200
        // com uma página de erro ("httpErrorPage").
        val request = Request.Builder()
            .url("https://www.instagram.com/p/$shortcode/embed/captioned/")
            .header("User-Agent", DESKTOP_UA)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "pt-BR,pt;q=0.9,en;q=0.8")
            .header("Sec-Fetch-Dest", "iframe")
            .header("Sec-Fetch-Mode", "navigate")
            .header("Sec-Fetch-Site", "cross-site")
            .header("Upgrade-Insecure-Requests", "1")
            .header("Referer", "https://www.google.com/")
            .build()
        return client.newCall(request).execute().use { res ->
            checkStatus(res)
            MediaParser.parseEmbedHtml(res.body?.string().orEmpty(), shortcode)
        }
    }

    private fun fromGraphQl(shortcode: String): InstagramPost? {
        val variables = """{"shortcode":"$shortcode","fetch_tagged_user_count":null,""" +
            """"hoisted_comment_id":null,"hoisted_reply_id":null}"""
        val form = FormBody.Builder()
            .add("av", "0")
            .add("__d", "www")
            .add("__user", "0")
            .add("__a", "1")
            .add("lsd", LSD)
            .add("fb_api_caller_class", "RelayModern")
            .add("fb_api_req_friendly_name", "PolarisPostActionLoadPostQueryQuery")
            .add("variables", variables)
            .add("server_timestamps", "true")
            .add("doc_id", POST_QUERY_DOC_ID)
            .build()
        val request = Request.Builder()
            .url("https://www.instagram.com/graphql/query")
            .post(form)
            .header("User-Agent", DESKTOP_UA)
            .header("X-IG-App-ID", WEB_APP_ID)
            .header("X-FB-LSD", LSD)
            .header("X-ASBD-ID", "129477")
            .header("Origin", "https://www.instagram.com")
            .header("Referer", "https://www.instagram.com/p/$shortcode/")
            .header("Sec-Fetch-Site", "same-origin")
            .build()
        return client.newCall(request).execute().use { res ->
            checkStatus(res)
            val body = res.body?.string().orEmpty()
            if (body.contains("\"xdt_shortcode_media\":null") || body.contains("\"shortcode_media\":null")) {
                throw ExtractionException(Reason.PRIVATE)
            }
            MediaParser.parseJson(body, shortcode)
        }
    }

    private fun checkStatus(res: Response) {
        when {
            res.isSuccessful -> Unit
            res.code == 404 -> throw ExtractionException(Reason.NOT_FOUND)
            res.code == 429 -> throw ExtractionException(Reason.RATE_LIMITED)
            res.code == 401 || res.code == 403 -> throw ExtractionException(Reason.PRIVATE)
            else -> throw ExtractionException(Reason.NETWORK, "HTTP ${res.code}")
        }
    }

    companion object {
        const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        private const val WEB_APP_ID = "936619743392459"
        private const val LSD = "AVqbxe3J_YA"
        private const val POST_QUERY_DOC_ID = "8845758582119845"
    }
}
