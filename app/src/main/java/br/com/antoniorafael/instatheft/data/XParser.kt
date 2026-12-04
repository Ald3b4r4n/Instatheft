package br.com.antoniorafael.instatheft.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import java.time.Instant

/**
 * Lê a resposta pública de incorporação do X (`cdn.syndication.twimg.com/tweet-result`),
 * a mesma que os sites usam para mostrar um post incorporado.
 */
object XParser {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    sealed interface Result {
        data class Found(val post: InstagramPost) : Result

        /** O X não mostra o post sem login (conta protegida, conteúdo sensível ou removido). */
        data object Unavailable : Result

        /** O post existe, mas não tem vídeo, GIF nem foto. */
        data object NoMedia : Result

        data object Unknown : Result
    }

    fun parse(body: String): Result {
        val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return Result.Unknown
        if (root.isEmpty()) return Result.Unavailable
        if (root.str("__typename") == "TweetTombstone" || root["tombstone"] != null) return Result.Unavailable

        // Sem mídia própria, mas citando um post com vídeo/foto: baixa o citado (com o autor certo).
        val tweet = when {
            mediaOf(root).isNotEmpty() -> root
            (root["quoted_tweet"] as? JsonObject)?.let { mediaOf(it).isNotEmpty() } == true -> root["quoted_tweet"] as JsonObject
            else -> return if (root.str("id_str") != null) Result.NoMedia else Result.Unknown
        }
        return parseTweet(tweet)?.let { Result.Found(it) } ?: Result.NoMedia
    }

    private fun mediaOf(tweet: JsonObject): List<JsonObject> =
        tweet.arr("mediaDetails")?.mapNotNull { it as? JsonObject }.orEmpty()

    internal fun parseTweet(tweet: JsonObject): InstagramPost? {
        val id = tweet.str("id_str") ?: return null
        val user = tweet.obj("user")
        val username = user?.str("screen_name")
        val avatar = user?.str("profile_image_url_https")?.replace("_normal.", "_200x200.")

        val items = mediaOf(tweet).mapNotNull { media ->
            val preview = media.str("media_url_https") ?: return@mapNotNull null
            val info = media.obj("original_info")
            val width = info?.int("width") ?: 0
            val height = info?.int("height") ?: 0
            when (media.str("type")) {
                "photo" -> MediaItem(MediaType.IMAGE, imageSize(preview, "orig"), imageSize(preview, "medium"), width, height)
                "video", "animated_gif" -> {
                    val best = media.obj("video_info")?.arr("variants")
                        ?.mapNotNull { it as? JsonObject }
                        ?.filter { it.str("content_type") == "video/mp4" && it.str("url") != null }
                        ?.maxByOrNull { it.long("bitrate") ?: 0L }
                        ?: return@mapNotNull null
                    MediaItem(MediaType.VIDEO, best.str("url")!!, imageSize(preview, "medium"), width, height)
                }
                else -> null
            }
        }
        if (items.isEmpty()) return null

        return InstagramPost(
            shortcode = InstagramPost.X_PREFIX + id,
            ownerUsername = username,
            ownerAvatarUrl = avatar,
            caption = cleanText(tweet.str("text")),
            takenAt = tweet.str("created_at")?.let { runCatching { Instant.parse(it).epochSecond }.getOrNull() },
            items = items,
            platform = Platform.X,
            sourceUrl = XUrl.postUrl(id, username),
        )
    }

    /** Endereço da imagem no tamanho pedido (orig = original, medium = prévia). */
    internal fun imageSize(url: String, name: String): String {
        val base = url.substringBefore('?')
        val hasExtension = base.substringAfterLast('/').contains('.')
        if (hasExtension || '?' !in url) return "$base?name=$name"
        val params = url.substringAfter('?').split('&').filterNot { it.startsWith("name=") }
        return "$base?" + (params + "name=$name").joinToString("&")
    }

    /** Tira os links t.co da mídia no fim do texto e desfaz os escapes de HTML. */
    internal fun cleanText(text: String?): String? = text
        ?.replace(Regex("""(\s*https://t\.co/\w+)+\s*$"""), "")
        ?.replace("&lt;", "<")?.replace("&gt;", ">")?.replace("&amp;", "&")
        ?.trim()
        ?.takeIf { it.isNotEmpty() }

    /** Token pedido pelo endpoint de incorporação (mesma conta usada pelos widgets oficiais). */
    fun token(id: String): String {
        val value = (id.toDoubleOrNull() ?: 0.0) / 1e15 * Math.PI
        return toBase36(value).replace(Regex("(0+|\\.)"), "").ifEmpty { "a" }
    }

    private fun toBase36(value: Double): String {
        val digits = "0123456789abcdefghijklmnopqrstuvwxyz"
        val whole = value.toLong()
        var frac = value - whole
        val sb = StringBuilder(java.lang.Long.toString(whole, 36))
        sb.append('.')
        repeat(11) {
            frac *= 36
            val d = frac.toInt()
            sb.append(digits[d])
            frac -= d
        }
        return sb.toString()
    }

    private fun JsonObject.obj(key: String) = this[key] as? JsonObject
    private fun JsonObject.arr(key: String) = this[key] as? JsonArray
    private fun JsonObject.str(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotEmpty() }
    private fun JsonObject.int(key: String) = (this[key] as? JsonPrimitive)?.let { it.intOrNull ?: it.contentOrNull?.toIntOrNull() }
    private fun JsonObject.long(key: String) = (this[key] as? JsonPrimitive)?.let { it.longOrNull ?: it.contentOrNull?.toLongOrNull() }
}
