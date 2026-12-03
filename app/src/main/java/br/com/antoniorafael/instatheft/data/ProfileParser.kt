package br.com.antoniorafael.instatheft.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull

/** Dados públicos de um perfil e a melhor foto encontrada. */
data class ProfileInfo(
    val id: String?,
    val username: String,
    val fullName: String? = null,
    val isPrivate: Boolean = false,
    val picUrl: String,
    /** Lado da foto em pixels (0 = desconhecido). */
    val picSize: Int = 0,
)

/** Lê perfis das respostas do Instagram (funções puras, testadas em ProfileParserTest). */
object ProfileParser {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /**
     * Página pública do perfil (`instagram.com/usuario/`): o JSON embutido `xig_user_by_username`
     * traz id, nome e uma foto de 150 px; sem ele, usa a meta tag og:image.
     */
    fun parsePage(html: String, username: String): ProfileInfo? {
        val block = html.substringAfter("\"xig_user_by_username\":", "").take(4000)
        val id = Regex(""""pk":"(\d+)"""").find(block)?.groupValues?.get(1)
        val pic = Regex(""""profile_pic_url":"([^"]+)"""").find(block)?.groupValues?.get(1)?.let(::unescapeJson)
            ?: Regex("""<meta property="og:image" content="([^"]+)"""").find(html)?.groupValues?.get(1)?.let(::unescapeHtml)
            ?: return null
        val fullName = Regex(""""full_name":"((?:[^"\\]|\\.)*)"""").find(block)?.groupValues?.get(1)?.let(::unescapeJson)
        val private = Regex(""""is_private":(true|false)""").find(block)?.groupValues?.get(1) == "true"
        return ProfileInfo(id, username, fullName?.takeIf { it.isNotBlank() }, private, pic, sizeFromUrl(pic))
    }

    /** `api/v1/users/web_profile_info/?username=` → `data.user` com `profile_pic_url_hd`. */
    fun parseWebProfileInfo(body: String, username: String): ProfileInfo? {
        val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return null
        val user = (root["data"] as? JsonObject)?.get("user") as? JsonObject ?: return null
        val pic = user.string("profile_pic_url_hd") ?: user.string("profile_pic_url") ?: return null
        return ProfileInfo(
            id = user.string("id") ?: user.string("pk"),
            username = user.string("username") ?: username,
            fullName = user.string("full_name")?.takeIf { it.isNotBlank() },
            isPrivate = (user["is_private"] as? JsonPrimitive)?.booleanOrNull ?: false,
            picUrl = pic,
            picSize = sizeFromUrl(pic),
        )
    }

    /** `api/v1/users/{id}/info/` (com sessão) → `hd_profile_pic_url_info`, a maior versão. */
    fun parseHdPic(body: String): Pair<String, Int>? {
        val user = runCatching { (json.parseToJsonElement(body) as? JsonObject)?.get("user") as? JsonObject }.getOrNull()
            ?: return null
        val candidates = buildList {
            (user["hd_profile_pic_url_info"] as? JsonObject)?.let { add(it) }
            (user["hd_profile_pic_versions"] as? JsonArray)?.forEach { (it as? JsonObject)?.let(::add) }
        }
        return candidates.mapNotNull { c ->
            val url = c.string("url") ?: return@mapNotNull null
            url to ((c["width"] as? JsonPrimitive)?.intOrNull ?: sizeFromUrl(url))
        }.maxByOrNull { it.second }
    }

    /** Tamanho indicado na URL do CDN (ex.: `stp=dst-jpg_s150x150`), 0 se não houver. */
    internal fun sizeFromUrl(url: String): Int =
        Regex("""[_=]s(\d{2,4})x\d{2,4}""").find(url)?.groupValues?.get(1)?.toIntOrNull() ?: 0

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun unescapeJson(s: String): String =
        runCatching { json.decodeFromString<String>("\"$s\"") }.getOrDefault(s.replace("\\/", "/"))

    private fun unescapeHtml(s: String): String =
        s.replace("&amp;", "&").replace("&#064;", "@").replace("&quot;", "\"")
}
