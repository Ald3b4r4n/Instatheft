package br.com.antoniorafael.instatheft.data

/** Reconhece links do Instagram colados ou compartilhados (inclusive no meio de um texto). */
object InstagramUrl {

    sealed interface Parsed {
        data class Post(val shortcode: String, val kind: String) : Parsed
        data object Story : Parsed
        data object Invalid : Parsed
    }

    private val POST = Regex(
        """(?:https?://)?(?:www\.|m\.)?instagram\.com/(?:[A-Za-z0-9._]+/)?(p|reel|reels|tv)/([A-Za-z0-9_-]{5,64})""",
        RegexOption.IGNORE_CASE,
    )
    private val STORY = Regex("""instagram\.com/(?:stories|s)/""", RegexOption.IGNORE_CASE)
    private val ANY_URL = Regex("""https?://\S+""")

    fun parse(text: String?): Parsed {
        if (text.isNullOrBlank()) return Parsed.Invalid
        POST.find(text)?.let { m ->
            return Parsed.Post(shortcode = m.groupValues[2], kind = m.groupValues[1].lowercase())
        }
        if (STORY.containsMatchIn(text)) return Parsed.Story
        return Parsed.Invalid
    }

    /** Devolve o primeiro link do Instagram presente no texto (útil para "Compartilhar"). */
    fun extractLink(text: String?): String? {
        if (text.isNullOrBlank()) return null
        POST.find(text)?.let { return normalize(it.value) }
        return ANY_URL.findAll(text).map { it.value }.firstOrNull { it.contains("instagram.com", true) }
    }

    private fun normalize(raw: String): String =
        if (raw.startsWith("http", ignoreCase = true)) raw else "https://$raw"
}
