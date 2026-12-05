package br.com.antoniorafael.instatheft.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Validação das mídias recebidas de uma página aberta no navegador (post, story, destaque ou perfil). */
internal object InstagramBrowserImport {
    const val ADDRESS = "instatheft://instagram-media"
    const val EXTRA_MEDIA = "instagramBrowserMedia"

    /** Página do Instagram de onde dá para importar mídias. */
    data class Target(val kind: String, val code: String) {
        val isPost get() = kind in POST_KINDS
    }

    private const val MAX_PAYLOAD_LENGTH = 200_000
    private const val MAX_ITEMS = 60
    private val POST_KINDS = setOf("p", "reel", "reels", "tv")
    private val postCode = Regex("[A-Za-z0-9_-]{5,64}")
    private val username = Regex("[A-Za-z0-9._]{1,30}")
    private val numericId = Regex("[0-9]{1,25}")
    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "avif", "heic")
    private val rangeParameters = setOf("bytestart", "byteend", "range")
    private val postPath = Regex("""^/(?:[A-Za-z0-9._]+/)?(p|reel|reels|tv)/([A-Za-z0-9_-]{5,64})/?$""")
    private val highlightPath = Regex("""^/stories/highlights/([0-9]{1,25})/?$""")
    private val storyPath = Regex("""^/stories/([A-Za-z0-9._]{1,30})(?:/[0-9]{1,25})?/?$""")
    private val profilePath = Regex("""^/([A-Za-z0-9._]{1,30})/?$""")
    private val instagramHosts = setOf("instagram.com", "www.instagram.com", "m.instagram.com")

    /** Caminhos do site que não são perfis. */
    private val reserved = setOf(
        "p", "reel", "reels", "tv", "stories", "s", "explore", "accounts", "direct", "about", "developer",
        "legal", "web", "api", "graphql", "emails", "challenge", "privacy", "terms", "ajax", "static",
        "oauth", "session", "nametag", "directory", "topics", "locations", "popular", "lite", "meta",
        "auth_platform", "help", "press", "jobs", "blog", "download", "contact", "your_activity", "highlights",
    )

    @Serializable
    private data class Payload(val version: Int, val kind: String, val code: String, val items: List<Reference>)

    @Serializable
    private data class Reference(val type: String, val url: String, val thumbnail: String? = null)

    fun parse(text: String?, now: Long = System.currentTimeMillis() / 1000): InstagramPost? {
        if (text.isNullOrEmpty() || text.length > MAX_PAYLOAD_LENGTH) return null
        val payload = runCatching { Json.decodeFromString<Payload>(text) }.getOrNull() ?: return null
        if (payload.version != 1) return null
        val target = Target(payload.kind, payload.code).takeIf(::isValid) ?: return null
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

        return when (target.kind) {
            "story" -> InstagramPost(
                // Stories mudam todo dia: o horário da importação evita nomes de arquivo repetidos.
                shortcode = "story_$now",
                ownerUsername = target.code,
                items = items,
                sourceUrl = targetUrl(target),
            )
            "highlight" -> InstagramPost(shortcode = "destaque_${target.code}", items = items, sourceUrl = targetUrl(target))
            "profile" -> InstagramPost(
                shortcode = "profile:${target.code}",
                ownerUsername = target.code,
                items = items.take(1),
                isProfile = true,
                sourceUrl = targetUrl(target),
            )
            else -> InstagramPost(shortcode = target.code, items = items, sourceUrl = targetUrl(target))
        }
    }

    private fun isValid(target: Target): Boolean = when (target.kind) {
        in POST_KINDS -> postCode.matches(target.code)
        "story", "profile" -> username.matches(target.code) && target.code.lowercase() !in reserved
        "highlight" -> numericId.matches(target.code)
        else -> false
    }

    fun targetUrl(target: Target): String = when (target.kind) {
        "story" -> "https://www.instagram.com/stories/${target.code}/"
        "highlight" -> "https://www.instagram.com/stories/highlights/${target.code}/"
        "profile" -> "https://www.instagram.com/${target.code}/"
        else -> "https://www.instagram.com/${target.kind}/${target.code}/"
    }

    /** Página do navegador a abrir para um link colado no app. */
    fun targetFor(parsed: InstagramUrl.Parsed): Target? = when (parsed) {
        is InstagramUrl.Parsed.Post -> Target(parsed.kind, parsed.shortcode)
        is InstagramUrl.Parsed.Story -> when {
            parsed.highlightId != null -> Target("highlight", parsed.highlightId)
            parsed.username != null -> Target("story", parsed.username.lowercase())
            else -> null
        }
        is InstagramUrl.Parsed.Profile -> Target("profile", parsed.username.lowercase())
        InstagramUrl.Parsed.Invalid -> null
    }?.takeIf(::isValid)

    fun isInstagramOrigin(raw: String?): Boolean {
        val url = raw?.toHttpUrlOrNull() ?: return false
        return url.isHttps && url.port == 443 && url.host in instagramHosts &&
            url.username.isEmpty() && url.password.isEmpty()
    }

    /**
     * O que está aberto no navegador. Nos stories, o endereço muda a cada story que passa; o alvo é
     * o usuário, para que a troca automática não cancele a importação.
     */
    fun targetAt(raw: String?): Target? {
        if (!isInstagramOrigin(raw)) return null
        val path = raw?.toHttpUrlOrNull()?.encodedPath ?: return null
        postPath.matchEntire(path)?.let { return Target(it.groupValues[1], it.groupValues[2]) }
        highlightPath.matchEntire(path)?.let { return Target("highlight", it.groupValues[1]) }
        storyPath.matchEntire(path)?.let { m ->
            return Target("story", m.groupValues[1].lowercase()).takeIf(::isValid)
        }
        profilePath.matchEntire(path)?.let { m ->
            return Target("profile", m.groupValues[1].lowercase()).takeIf(::isValid)
        }
        return null
    }

    fun matches(post: InstagramPost, expected: Target): Boolean = targetAt(post.sourceUrl) == expected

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
