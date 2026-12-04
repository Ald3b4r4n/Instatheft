package br.com.antoniorafael.instatheft.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/**
 * Baixa vídeos, GIFs e fotos de posts públicos do X direto no aparelho.
 *
 * Usa o endpoint público de incorporação (o mesmo dos posts incorporados em sites), que não pede
 * login. Posts de contas protegidas ou marcados como sensíveis não aparecem por ali; nesses casos
 * o app avisa e não tenta contornar.
 */
class XExtractor(private val client: OkHttpClient) {

    suspend fun fetch(post: XUrl.Post): InstagramPost = withContext(Dispatchers.IO) {
        val url = "https://cdn.syndication.twimg.com/tweet-result?id=${post.id}&lang=pt&token=${XParser.token(post.id)}"
        val request = Request.Builder().url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .build()
        val body = try {
            client.newCall(request).execute().use { res ->
                if (res.code == 404) throw ExtractionException(ExtractionException.Reason.NOT_FOUND, "X HTTP 404")
                if (res.code == 429) throw ExtractionException(ExtractionException.Reason.RATE_LIMITED, "X HTTP 429")
                if (!res.isSuccessful) throw ExtractionException(ExtractionException.Reason.NETWORK, "X HTTP ${res.code}")
                res.body?.string().orEmpty()
            }
        } catch (e: IOException) {
            throw ExtractionException(ExtractionException.Reason.NETWORK, e.javaClass.simpleName, e)
        }

        when (val result = XParser.parse(body)) {
            is XParser.Result.Found -> result.post.copy(downloadHeaders = mapOf("User-Agent" to USER_AGENT))
            XParser.Result.Unavailable -> throw ExtractionException(ExtractionException.Reason.X_UNAVAILABLE, "X")
            XParser.Result.NoMedia -> throw ExtractionException(ExtractionException.Reason.NO_MEDIA, "X")
            XParser.Result.Unknown -> throw ExtractionException(ExtractionException.Reason.PARSE, "X")
        }
    }

    companion object {
        const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Mobile Safari/537.36"
    }
}
