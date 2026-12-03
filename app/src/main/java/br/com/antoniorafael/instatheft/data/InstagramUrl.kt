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
