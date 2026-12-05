package br.com.antoniorafael.instatheft.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Validação das mídias recebidas de uma publicação aberta no navegador. */
internal object InstagramBrowserImport {
    const val ADDRESS = "instatheft://instagram-media"
    const val EXTRA_MEDIA = "instagramBrowserMedia"

    private const val MAX_PAYLOAD_LENGTH = 48_000
    private const val MAX_ITEMS = 20
    private val codePattern = Regex("[A-Za-z0-9_-]{5,64}")
    private val kinds = setOf("p", "reel", "reels", "tv")
    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "avif", "heic")
    private val rangeParameters = setOf("bytestart", "byteend", "range")
    private val postPath = Regex("""^/(?:[A-Za-z0-9._]+/)?(p|reel|reels|tv)/([A-Za-z0-9_-]{5,64})/?$""")
    private val instagramHosts = setOf("instagram.com", "www.instagram.com", "m.instagram.com")

    @Serializable
    private data class Payload(val version: Int, val kind: String, val code: String, val items: List<Reference>)

    @Serializable
    private data class Reference(val type: String, val url: String, val thumbnail: String? = null)

    fun parse(text: String?): InstagramPost? {
        if (text.isNullOrEmpty() || text.length > MAX_PAYLOAD_LENGTH) return null
        val payload = runCatching { Json.decodeFromString<Payload>(text) }.getOrNull() ?: return null
        if (payload.version != 1 || payload.kind !in kinds || !codePattern.matches(payload.code)) return null
        if (payload.items.size !in 1..MAX_ITEMS) return null

        val items = payload.items.map { reference ->
            val type = when (reference.type) {
                "image" -> MediaType.IMAGE
                "video" -> MediaType.VIDEO
                else -> return null
            }
            val url = mediaUrl(reference.url, type) ?: return null
            val thumbnail = reference.thumbnail?.let { mediaUrl(it, MediaType.IMAGE) ?: return null }
            MediaItem(type, url, thumbnail ?: url)
        }.distinctBy { it.url }

        return InstagramPost(
            shortcode = payload.code,
            items = items,
            sourceUrl = postUrl(payload.kind, payload.code),
        )
    }

    fun postUrl(post: InstagramUrl.Parsed.Post): String = postUrl(post.kind, post.shortcode)

    fun isInstagramOrigin(raw: String?): Boolean {
        val url = raw?.toHttpUrlOrNull() ?: return false
        return url.isHttps && url.port == 443 && url.host in instagramHosts &&
            url.username.isEmpty() && url.password.isEmpty()
    }

    fun postAt(raw: String?): InstagramUrl.Parsed.Post? {
        if (!isInstagramOrigin(raw)) return null
        val url = raw?.toHttpUrlOrNull() ?: return null
        val match = postPath.matchEntire(url.encodedPath) ?: return null
        val (kind, code) = match.destructured
        return InstagramUrl.Parsed.Post(code, kind)
    }

    fun matchesPost(post: InstagramPost, expected: InstagramUrl.Parsed.Post): Boolean =
        post.shortcode == expected.shortcode && postAt(post.sourceUrl) == expected

    private fun postUrl(kind: String, code: String) = "https://www.instagram.com/$kind/$code/"

    private fun mediaUrl(raw: String, type: MediaType): String? {
        if (raw.length > 4096 || raw.any { it.isWhitespace() || it == '\\' }) return null
        val url = raw.toHttpUrlOrNull() ?: return null
        if (!url.isHttps || url.port != 443 || url.username.isNotEmpty() || url.password.isNotEmpty()) return null
        if (url.fragment != null || url.queryParameterNames.any { it.lowercase() in rangeParameters }) return null
        val allowedHost = listOf("cdninstagram.com", "fbcdn.net").any { url.host == it || url.host.endsWith(".$it") }
        if (!allowedHost) return null
        val segment = url.pathSegments.last()
        val extension = segment.substringAfterLast('.', "").lowercase()
        // Vídeo: MP4 ou endereço assinado sem extensão (a API web às vezes entrega assim); nunca .m4s/.mpd.
        val allowed = if (type == MediaType.VIDEO) extension == "mp4" || (segment.isNotEmpty() && '.' !in segment)
        else extension in imageExtensions
        return url.toString().takeIf { allowed }
    }

}
