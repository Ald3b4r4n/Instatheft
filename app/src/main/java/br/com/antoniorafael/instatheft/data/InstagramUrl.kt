package br.com.antoniorafael.instatheft.data

/** Reconhece links do Instagram colados ou compartilhados (inclusive no meio de um texto). */
object InstagramUrl {

    sealed interface Parsed {
        data class Post(val shortcode: String, val kind: String) : Parsed
        /** Story de um usuário ou destaque; os campos ficam nulos quando o link não diz de quem é. */
        data class Story(val username: String? = null, val highlightId: String? = null) : Parsed
        data class Profile(val username: String) : Parsed
        data object Invalid : Parsed
    }

    private val POST = Regex(
        """(?:https?://)?(?:www\.|m\.)?instagram\.com/(?:[A-Za-z0-9._]+/)?(p|reel|reels|tv)/([A-Za-z0-9_-]{5,64})""",
        RegexOption.IGNORE_CASE,
    )
    private val STORY = Regex("""instagram\.com/(?:stories|s)/""", RegexOption.IGNORE_CASE)
    private val HIGHLIGHT = Regex("""instagram\.com/stories/highlights/([0-9]{1,25})""", RegexOption.IGNORE_CASE)
    private val USER_STORY = Regex("""instagram\.com/stories/([A-Za-z0-9._]{1,30})(?=[/?#\s]|$)""", RegexOption.IGNORE_CASE)
    // Link curto de destaque: instagram.com/s/<base64 de "highlight:ID">
    private val SHORT_STORY = Regex("""instagram\.com/s/([A-Za-z0-9_=-]{8,80})""", RegexOption.IGNORE_CASE)
    private val ANY_URL = Regex("""https?://\S+""")
    private val PROFILE_URL = Regex(
        """(?:https?://)?(?:www\.|m\.)?instagram\.com/([A-Za-z0-9._]{1,30})/?(?=[?#\s]|$)""",
        RegexOption.IGNORE_CASE,
    )
    private val BARE_USERNAME = Regex("""^@?([A-Za-z0-9._]{1,30})$""")

    /** Caminhos do site que não são perfis. */
    private val RESERVED = setOf(
        "p", "reel", "reels", "tv", "stories", "s", "explore", "accounts", "direct", "about", "developer",
        "legal", "web", "api", "graphql", "emails", "challenge", "privacy", "terms", "ajax", "static",
        "oauth", "session", "nametag", "directory", "topics", "locations", "popular", "lite", "meta",
        "auth_platform", "help", "press", "jobs", "blog", "download", "contact", "your_activity",
    )

    fun parse(text: String?): Parsed {
        if (text.isNullOrBlank()) return Parsed.Invalid
        POST.find(text)?.let { m ->
            return Parsed.Post(shortcode = m.groupValues[2], kind = m.groupValues[1].lowercase())
        }
        if (STORY.containsMatchIn(text)) return parseStory(text)
        PROFILE_URL.find(text)?.let { m ->
            val user = m.groupValues[1]
            if (user.lowercase() !in RESERVED) return Parsed.Profile(user.lowercase())
        }
        // "@usuario" ou só o nome de usuário
        BARE_USERNAME.find(text.trim())?.let { m ->
            val user = m.groupValues[1]
            if (user.lowercase() !in RESERVED && !user.startsWith('.') && !user.endsWith('.')) {
                return Parsed.Profile(user.lowercase())
            }
        }
        return Parsed.Invalid
    }

    private fun parseStory(text: String): Parsed.Story {
        HIGHLIGHT.find(text)?.let { return Parsed.Story(highlightId = it.groupValues[1]) }
        USER_STORY.find(text)?.let { m ->
            val user = m.groupValues[1]
            if (user.lowercase() != "highlights") return Parsed.Story(username = user.lowercase())
        }
        SHORT_STORY.find(text)?.let { m ->
            val decoded = runCatching {
                String(java.util.Base64.getUrlDecoder().decode(m.groupValues[1].trimEnd('=')), Charsets.UTF_8)
            }.getOrNull()
            Regex("""^highlight:([0-9]{1,25})$""").matchEntire(decoded.orEmpty())?.let {
                return Parsed.Story(highlightId = it.groupValues[1])
            }
        }
        return Parsed.Story()
    }

    fun profileUrl(username: String) = "https://www.instagram.com/$username/"

    /** Devolve o primeiro link do Instagram presente no texto (útil para "Compartilhar"). */
    fun extractLink(text: String?): String? {
        if (text.isNullOrBlank()) return null
        POST.find(text)?.let { return normalize(it.value) }
        return ANY_URL.findAll(text).map { it.value }.firstOrNull { it.contains("instagram.com", true) }
    }

    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    /**
     * Converte o shortcode (base64 do Instagram) no ID numérico da mídia.
     * Links de posts privados trazem um sufixo extra; o ID fica nos primeiros 11 caracteres.
     */
    fun shortcodeToMediaId(shortcode: String): String? {
        val code = if (shortcode.length > 11) shortcode.take(11) else shortcode
        var id = java.math.BigInteger.ZERO
        val base = java.math.BigInteger.valueOf(64)
        for (c in code) {
            val v = ALPHABET.indexOf(c)
            if (v < 0) return null
            id = id.multiply(base).add(java.math.BigInteger.valueOf(v.toLong()))
        }
        return id.toString()
    }

    private fun normalize(raw: String): String =
        if (raw.startsWith("http", ignoreCase = true)) raw else "https://$raw"
}
