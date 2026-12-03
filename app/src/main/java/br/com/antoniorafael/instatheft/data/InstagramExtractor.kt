package br.com.antoniorafael.instatheft.data

import br.com.antoniorafael.instatheft.data.ExtractionException.Reason
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException

/**
 * Extrai as mídias de um post direto do aparelho, sem servidor intermediário.
 *
 * Sem login (posts públicos), em ordem:
 *  1. Página pública de incorporação (`/embed/captioned/`), a mesma usada por sites que incorporam posts.
 *  2. Consulta GraphQL pública da web, usada pelo próprio site para visitantes sem login.
 *
 * Com a sessão do usuário (perfis privados que a conta segue), só se as anteriores falharem:
 *  3. A mesma consulta GraphQL, autenticada com os cookies da sessão.
 *  4. API web `media/{id}/info`, autenticada.
 */
class InstagramExtractor(private val client: OkHttpClient) {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun fetch(shortcode: String, session: SessionCredentials? = null): InstagramPost = withContext(Dispatchers.IO) {
        var partial: InstagramPost? = null
        var anonymousError: ExtractionException? = null

        // ---- sem login
        for (source in listOf<(String) -> InstagramPost?>({ fromEmbed(it) }, { fromGraphQl(it, null) })) {
            try {
                val post = source(shortcode) ?: continue
                if (post.isComplete) return@withContext post
                if (partial == null) partial = post
            } catch (e: ExtractionException) {
                anonymousError = e
                if (e.reason == Reason.NOT_FOUND) break
            } catch (e: IOException) {
                anonymousError = ExtractionException(Reason.NETWORK, e.message, e)
            }
        }

        // Para visitantes, posts privados podem aparecer como 404: com sessão, ainda vale tentar.
        if (anonymousError?.reason == Reason.NOT_FOUND && session == null) throw anonymousError
        if (anonymousError?.reason == Reason.NETWORK && partial == null) throw anonymousError

        // ---- com a sessão do usuário
        if (session != null) {
            var authError: ExtractionException? = null
            for (source in listOf<(String) -> InstagramPost?>({ fromGraphQl(it, session) }, { fromMediaInfo(it, session) })) {
                try {
                    val post = source(shortcode) ?: continue
                    if (post.isComplete) return@withContext post
                    if (partial == null) partial = post
                } catch (e: ExtractionException) {
                    authError = e
                    if (e.reason == Reason.SESSION_EXPIRED) break
                } catch (e: IOException) {
                    authError = ExtractionException(Reason.NETWORK, e.message, e)
                }
            }
            partial?.onlyDownloadable()?.takeIf { it.items.isNotEmpty() }?.let { return@withContext it }
            throw authError ?: ExtractionException(Reason.NO_ACCESS)
        }

        partial?.onlyDownloadable()?.takeIf { it.items.isNotEmpty() }?.let { return@withContext it }
        throw ExtractionException(Reason.PRIVATE, anonymousError?.message)
    }

    /** Nome de usuário da conta conectada (exibido em "Sobre"). */
    suspend fun fetchUsername(session: SessionCredentials): String? = withContext(Dispatchers.IO) {
        runCatching {
            val request = authenticated(Request.Builder(), session, "https://www.instagram.com/")
                .url("https://www.instagram.com/api/v1/users/${session.userId}/info/")
                .build()
            client.newCall(request).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val root = json.parseToJsonElement(res.body?.string().orEmpty()) as? JsonObject
                ((root?.get("user") as? JsonObject)?.get("username") as? JsonPrimitive)?.content
            }
        }.getOrNull()
    }

    // ------------------------------------------------------------------ foto de perfil

    /**
     * Foto de perfil na maior resolução disponível. Funciona também para perfis privados:
     * a foto de perfil é pública no Instagram.
     *  1. Página pública do perfil: id, nome e foto de 150 px (sempre como reserva).
     *  2. `web_profile_info` público: `profile_pic_url_hd` (normalmente 320 px).
     *  3. Com sessão: `users/{id}/info`, com a versão HD (até 1080 px).
     */
    suspend fun fetchProfile(username: String, session: SessionCredentials? = null): InstagramPost = withContext(Dispatchers.IO) {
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
            consider(webProfileInfo(username, session))
        } catch (e: ExtractionException) {
            if (best == null) lastError = e
        } catch (e: IOException) {
            if (best == null) lastError = ExtractionException(Reason.NETWORK, e.message, e)
        }
        val id = best?.id
        if (session != null && id != null) {
            runCatching { hdProfilePic(id, session) }.getOrNull()?.let { (url, size) ->
                consider(best?.copy(picUrl = url, picSize = size))
            }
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
            checkStatus(res, authenticated = false)
            ProfileParser.parsePage(res.body?.string().orEmpty(), username)
        }
    }

    private fun webProfileInfo(username: String, session: SessionCredentials?): ProfileInfo? {
        val referer = InstagramUrl.profileUrl(username)
        val builder = Request.Builder()
            .url("https://www.instagram.com/api/v1/users/web_profile_info/?username=$username")
        val request = if (session != null) {
            authenticated(builder, session, referer).build()
        } else {
            builder.header("User-Agent", DESKTOP_UA)
                .header("X-IG-App-ID", WEB_APP_ID)
                .header("X-Requested-With", "XMLHttpRequest")
                .header("Referer", referer)
                .build()
        }
        return client.newCall(request).execute().use { res ->
            checkStatus(res, authenticated = session != null)
            ProfileParser.parseWebProfileInfo(res.body?.string().orEmpty(), username)
        }
    }

    private fun hdProfilePic(userId: String, session: SessionCredentials): Pair<String, Int>? {
        val request = authenticated(Request.Builder(), session, "https://www.instagram.com/")
            .url("https://www.instagram.com/api/v1/users/$userId/info/")
            .build()
        return client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) return@use null
            ProfileParser.parseHdPic(res.body?.string().orEmpty())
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
            checkStatus(res, authenticated = false)
            MediaParser.parseEmbedHtml(res.body?.string().orEmpty(), shortcode)
        }
    }

    private fun fromGraphQl(shortcode: String, session: SessionCredentials?): InstagramPost? {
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
        val builder = Request.Builder()
            .url("https://www.instagram.com/graphql/query")
            .post(form)
            .header("X-FB-LSD", LSD)
            .header("X-ASBD-ID", "129477")
            .header("Origin", "https://www.instagram.com")
            .header("Sec-Fetch-Site", "same-origin")
        val request = if (session != null) {
            authenticated(builder, session, referer).build()
        } else {
            builder.header("User-Agent", DESKTOP_UA)
                .header("X-IG-App-ID", WEB_APP_ID)
                .header("Referer", referer)
                .build()
        }
        return client.newCall(request).execute().use { res ->
            checkStatus(res, authenticated = session != null)
            val body = res.body?.string().orEmpty()
            checkLoginRequired(body, session != null)
            if (body.contains("\"xdt_shortcode_media\":null") || body.contains("\"shortcode_media\":null")) {
                throw ExtractionException(if (session != null) Reason.NO_ACCESS else Reason.PRIVATE, "graphql: media null")
            }
            MediaParser.parseJson(body, shortcode)
        }
    }

    private fun fromMediaInfo(shortcode: String, session: SessionCredentials): InstagramPost? {
        val mediaId = InstagramUrl.shortcodeToMediaId(shortcode) ?: return null
        val request = authenticated(Request.Builder(), session, "https://www.instagram.com/p/$shortcode/")
            .url("https://www.instagram.com/api/v1/media/$mediaId/info/")
            .build()
        return client.newCall(request).execute().use { res ->
            if (res.code == 400 || res.code == 404) throw ExtractionException(Reason.NO_ACCESS, "media/info HTTP ${res.code}")
            checkStatus(res, authenticated = true)
            val body = res.body?.string().orEmpty()
            checkLoginRequired(body, true)
            MediaParser.parseJson(body, shortcode)
        }
    }

    // ------------------------------------------------------------------ utilitários

    private fun authenticated(builder: Request.Builder, session: SessionCredentials, referer: String): Request.Builder =
        builder
            .header("User-Agent", session.userAgent)
            .header("Cookie", session.cookieHeader)
            .header("X-IG-App-ID", WEB_APP_ID)
            .header("X-Requested-With", "XMLHttpRequest")
            .header("Referer", referer)
            .apply { session.csrfToken?.let { header("X-CSRFToken", it) } }

    private fun checkLoginRequired(body: String, authenticated: Boolean) {
        if (body.contains("\"login_required\"") || body.contains("\"require_login\":true")) {
            throw ExtractionException(if (authenticated) Reason.SESSION_EXPIRED else Reason.PRIVATE, "login_required")
        }
    }

    private fun checkStatus(res: Response, authenticated: Boolean) {
        when {
            res.isSuccessful -> Unit
            res.code == 404 -> throw ExtractionException(Reason.NOT_FOUND, "HTTP 404")
            res.code == 429 -> throw ExtractionException(Reason.RATE_LIMITED, "HTTP 429")
            res.code == 401 || res.code == 403 ->
                throw ExtractionException(if (authenticated) Reason.SESSION_EXPIRED else Reason.PRIVATE, "HTTP ${res.code}")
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
