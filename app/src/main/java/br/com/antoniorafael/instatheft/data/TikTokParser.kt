package br.com.antoniorafael.instatheft.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Lê os dados do post que a página pública do TikTok embute no HTML.
 *
 * - Página para celular: `<script id="api-data">` → `videoDetail.itemInfo.itemStruct`.
 * - Página para computador: `__UNIVERSAL_DATA_FOR_REHYDRATION__` → `webapp.video-detail`.
 */
object TikTokParser {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    sealed interface Result {
        data class Found(val post: InstagramPost) : Result

        /** `statusCode` diferente de 0 (10204 = não existe, 10222 = privado…). */
        data class Status(val code: Int) : Result

        /** Página de verificação anti-robô (WAF) em vez do post. */
        data object Blocked : Result

        data object Unknown : Result
    }

    const val STATUS_PRIVATE = 10222

    fun parsePage(html: String, fallbackId: String?): Result {
        val detail = scriptJson(html, "api-data")?.obj("videoDetail")
            ?: scriptJson(html, "__UNIVERSAL_DATA_FOR_REHYDRATION__")?.obj("__DEFAULT_SCOPE__")?.obj("webapp.video-detail")
        if (detail == null) {
            return if (html.contains("SlardarWAF") || html.contains("_wafchallengeid")) Result.Blocked else Result.Unknown
        }
        val status = detail.int("statusCode") ?: 0
        val item = detail.obj("itemInfo")?.obj("itemStruct")
        if (status != 0 || item == null) return if (status != 0) Result.Status(status) else Result.Unknown
        return parseItem(item, fallbackId)?.let { Result.Found(it) } ?: Result.Unknown
    }

    internal fun parseItem(item: JsonObject, fallbackId: String?): InstagramPost? {
        val id = item.str("id") ?: fallbackId ?: return null
        val author = item["author"]
        val username = (author as? JsonObject)?.str("uniqueId") ?: (author as? JsonPrimitive)?.contentOrNull
        val avatar = (author as? JsonObject)?.let { it.str("avatarMedium") ?: it.str("avatarThumb") }
        val items = mutableListOf<MediaItem>()

        // Postagem de fotos (carrossel com música).
        item.obj("imagePost")?.arr("images")?.forEach { image ->
            val img = image as? JsonObject ?: return@forEach
            val url = img.obj("imageURL")?.arr("urlList")?.firstString() ?: return@forEach
            items += MediaItem(MediaType.IMAGE, url, url, img.int("imageWidth") ?: 0, img.int("imageHeight") ?: 0)
        }

        val video = item.obj("video")
        val cover = video?.let { it.str("cover") ?: it.str("originCover") ?: it.str("dynamicCover") }
        if (items.isEmpty() && video != null) {
            val play = video.str("playAddr")
                ?: video.arr("bitrateInfo")?.firstOrNull()?.let { (it as? JsonObject)?.obj("PlayAddr")?.arr("UrlList")?.firstString() }
                ?: video.str("downloadAddr")
            if (play != null) {
                items += MediaItem(MediaType.VIDEO, play, cover ?: avatar.orEmpty(), video.int("width") ?: 0, video.int("height") ?: 0)
            }
        }

        val music = item.obj("music")
        val audio = music?.str("playUrl")
        if (audio != null) {
            val musicCover = music.str("coverLarge") ?: music.str("coverMedium") ?: cover ?: items.firstOrNull()?.thumbnailUrl
            items += MediaItem(MediaType.AUDIO, audio, musicCover.orEmpty(), 1, 1)
        }

        if (items.none { !it.isAudio }) return null
        val kind = if (item.obj("imagePost") != null) "photo" else "video"
        return InstagramPost(
            shortcode = InstagramPost.TIKTOK_PREFIX + id,
            ownerUsername = username,
            ownerAvatarUrl = avatar,
            caption = item.str("desc")?.takeIf { it.isNotBlank() },
            takenAt = item.long("createTime"),
            items = items,
            platform = Platform.TIKTOK,
            sourceUrl = TikTokUrl.postUrl(id, username, kind),
        )
    }

    private fun scriptJson(html: String, id: String): JsonObject? {
        val start = html.indexOf("id=\"$id\"").takeIf { it >= 0 } ?: return null
        val open = html.indexOf('>', start).takeIf { it >= 0 } ?: return null
        val close = html.indexOf("</script>", open).takeIf { it >= 0 } ?: return null
        return runCatching { json.parseToJsonElement(html.substring(open + 1, close).trim()) as? JsonObject }.getOrNull()
    }

    private fun JsonObject.obj(key: String) = this[key] as? JsonObject
    private fun JsonObject.arr(key: String) = this[key] as? JsonArray
    private fun JsonObject.str(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotEmpty() }
    private fun JsonObject.int(key: String) = (this[key] as? JsonPrimitive)?.let { it.intOrNull ?: it.contentOrNull?.toIntOrNull() }
    private fun JsonObject.long(key: String) = (this[key] as? JsonPrimitive)?.let { it.longOrNull ?: it.contentOrNull?.toLongOrNull() }
    private fun JsonArray.firstString(): String? =
        firstNotNullOfOrNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotEmpty) }
}
