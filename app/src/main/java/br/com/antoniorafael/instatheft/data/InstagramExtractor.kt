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
 * Extrai as mídias de um post público direto do aparelho, sem servidor intermediário e sem login.
 * Fontes, em ordem:
 *  1. Página pública de incorporação (`/embed/captioned/`), a mesma usada por sites que incorporam posts.
 *  2. Página pública do post (`/p/{code}/`), como um visitante sem login a recebe. Traz o vídeo
 *     quando a incorporação não traz (ex.: Reels com música protegida, `copyright_blocked`).
 *  3. Consulta GraphQL pública da web, usada pelo próprio site para visitantes sem login.
 */
class InstagramExtractor(private val client: OkHttpClient) {

    suspend fun fetch(shortcode: String): InstagramPost = withContext(Dispatchers.IO) {
        var partial: InstagramPost? = null
        var lastError: ExtractionException? = null

        for (source in listOf<(String) -> InstagramPost?>({ fromEmbed(it) }, { fromPostPage(it) }, { fromGraphQl(it) })) {
            try {
                val post = source(shortcode) ?: continue
                if (post.isComplete) return@withContext post
                if (partial == null) partial = post
            } catch (e: ExtractionException) {
                lastError = e
                if (e.reason == Reason.NOT_FOUND && partial == null) throw e
            } catch (e: IOException) {
                lastError = ExtractionException(Reason.NETWORK, e.message, e)
            }
        }

        partial?.onlyDownloadable()?.takeIf { it.items.isNotEmpty() }?.let { return@withContext it }
        // A incorporação achou o post (então ele é público), mas nenhuma fonte trouxe o vídeo.
        if (partial != null) throw ExtractionException(Reason.PARSE, "video sem URL; ${lastError?.message.orEmpty()}")
        if (lastError?.reason == Reason.NETWORK || lastError?.reason == Reason.RATE_LIMITED) throw lastError
        throw ExtractionException(Reason.PRIVATE, lastError?.message)
    }

    // ------------------------------------------------------------------ foto de perfil

    /**
     * Foto de perfil na maior resolução disponível sem login. Funciona também para perfis
     * privados: a foto de perfil é pública no Instagram.
     *  1. Página pública do perfil: id, nome e foto de 150 px (sempre como reserva).
     *  2. `web_profile_info` público: `profile_pic_url_hd` (normalmente 320 px).
     */
    suspend fun fetchProfile(username: String): InstagramPost = withContext(Dispatchers.IO) {
        var best: ProfileInfo? = null
        var lastError: ExtractionException? = null
        fun consider(info: ProfileInfo?) {
            if (info == null) return
            val current = best
            best = if (current == null) info else current.copy(
                id = current.id ?: info.id,
                fullName = current.fullName ?: info.fullName,
                picUrl = if (info.picSize >= current.picSize) info.picUrl else current.picUrl,
                picSize = maxOf(info.picSize, current.picSize),
            )
        }

        try {
            consider(profilePage(username))
        } catch (e: ExtractionException) {
            lastError = e
            if (e.reason == Reason.NOT_FOUND) throw e
        } catch (e: IOException) {
            lastError = ExtractionException(Reason.NETWORK, e.message, e)
        }
        try {
            consider(webProfileInfo(username))
        } catch (e: ExtractionException) {
            if (best == null) lastError = e
        } catch (e: IOException) {
            if (best == null) lastError = ExtractionException(Reason.NETWORK, e.message, e)
        }

        val info = best ?: throw (lastError ?: ExtractionException(Reason.PARSE, "perfil sem foto"))
        InstagramPost(
            shortcode = InstagramPost.PROFILE_PREFIX + info.username,
            ownerUsername = info.username,
            ownerAvatarUrl = info.picUrl,
            caption = info.fullName,
            items = listOf(MediaItem(MediaType.IMAGE, info.picUrl, info.picUrl, info.picSize, info.picSize)),
            isProfile = true,
        )
    }

    private fun profilePage(username: String): ProfileInfo? {
        // Carregamento normal de página (como ao digitar o endereço no navegador).
        val request = Request.Builder()
            .url(InstagramUrl.profileUrl(username))
            .header("User-Agent", DESKTOP_UA)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "pt-BR,pt;q=0.9,en;q=0.8")
            .header("Sec-Fetch-Dest", "document")
            .header("Sec-Fetch-Mode", "navigate")
            .header("Sec-Fetch-Site", "none")
            .header("Sec-Fetch-User", "?1")
            .header("Upgrade-Insecure-Requests", "1")
            .build()
        return client.newCall(request).execute().use { res ->
            checkStatus(res)
            ProfileParser.parsePage(res.body?.string().orEmpty(), username)
        }
    }

    private fun webProfileInfo(username: String): ProfileInfo? {
        val request = Request.Builder()
            .url("https://www.instagram.com/api/v1/users/web_profile_info/?username=$username")
            .header("User-Agent", DESKTOP_UA)
            .header("X-IG-App-ID", WEB_APP_ID)
            .header("X-Requested-With", "XMLHttpRequest")
            .header("Referer", InstagramUrl.profileUrl(username))
            .build()
        return client.newCall(request).execute().use { res ->
            checkStatus(res)
            ProfileParser.parseWebProfileInfo(res.body?.string().orEmpty(), username)
        }
    }

    // ------------------------------------------------------------------ fontes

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

    private fun fromPostPage(shortcode: String): InstagramPost? {
        // Carregamento normal de página, como ao abrir o link no navegador sem estar logado.
        val request = Request.Builder()
            .url("https://www.instagram.com/p/$shortcode/")
            .header("User-Agent", DESKTOP_UA)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "pt-BR,pt;q=0.9,en;q=0.8")
            .header("Sec-Fetch-Dest", "document")
            .header("Sec-Fetch-Mode", "navigate")
            .header("Sec-Fetch-Site", "none")
            .header("Sec-Fetch-User", "?1")
            .header("Upgrade-Insecure-Requests", "1")
            .build()
        return client.newCall(request).execute().use { res ->
            // Fonte extra: falha aqui não decide o resultado (as outras fontes dizem se é 404 ou privado).
            if (res.code == 429) throw ExtractionException(Reason.RATE_LIMITED, "HTTP 429")
            if (!res.isSuccessful) return@use null
            MediaParser.parsePostPage(res.body?.string().orEmpty(), shortcode)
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
        val referer = "https://www.instagram.com/p/$shortcode/"
        val request = Request.Builder()
            .url("https://www.instagram.com/graphql/query")
            .post(form)
            .header("X-FB-LSD", LSD)
            .header("X-ASBD-ID", "129477")
            .header("Origin", "https://www.instagram.com")
            .header("Sec-Fetch-Site", "same-origin")
            .header("User-Agent", DESKTOP_UA)
            .header("X-IG-App-ID", WEB_APP_ID)
            .header("Referer", referer)
            .build()
        return client.newCall(request).execute().use { res ->
            checkStatus(res)
            val body = res.body?.string().orEmpty()
            if (body.contains("\"login_required\"") || body.contains("\"require_login\":true")) {
                throw ExtractionException(Reason.PRIVATE, "login_required")
            }
            if (body.contains("\"xdt_shortcode_media\":null") || body.contains("\"shortcode_media\":null")) {
                throw ExtractionException(Reason.PRIVATE, "graphql: media null")
            }
            MediaParser.parseJson(body, shortcode)
        }
    }

    // ------------------------------------------------------------------ utilitários

    private fun checkStatus(res: Response) {
        when {
            res.isSuccessful -> Unit
            res.code == 404 -> throw ExtractionException(Reason.NOT_FOUND, "HTTP 404")
            res.code == 429 -> throw ExtractionException(Reason.RATE_LIMITED, "HTTP 429")
            res.code == 401 || res.code == 403 ->
                throw ExtractionException(Reason.PRIVATE, "HTTP ${res.code}")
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
