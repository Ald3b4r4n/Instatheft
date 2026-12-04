package br.com.antoniorafael.instatheft.data

/** Reconhece links de posts do X (antigo Twitter), inclusive no meio de um texto. */
object XUrl {

    data class Post(val id: String, val username: String?)

    // x.com/usuario/status/123, twitter.com/i/status/123, mobile.twitter.com/…, fxtwitter/vxtwitter/fixupx.
    private val POST = Regex(
        """(?<![A-Za-z0-9.-])(?:https?://)?(?:www\.|mobile\.|m\.)?""" +
            """(?:x|twitter|fxtwitter|vxtwitter|fixupx|fixvx)\.com/""" +
            """(?:i/web|i|([A-Za-z0-9_]{1,15}))/status(?:es)?/(\d{5,25})""",
        RegexOption.IGNORE_CASE,
    )

    fun parse(text: String?): Post? {
        if (text.isNullOrBlank()) return null
        val m = POST.find(text) ?: return null
        return Post(id = m.groupValues[2], username = m.groupValues[1].takeIf { it.isNotEmpty() })
    }

    fun isX(text: String?): Boolean = parse(text) != null

    /** Link do primeiro post do X no texto (útil para "Compartilhar"). */
    fun extractLink(text: String?): String? = parse(text)?.let { postUrl(it.id, it.username) }

    fun postUrl(id: String, username: String?): String =
        "https://x.com/${username?.takeIf { it.isNotEmpty() } ?: "i"}/status/$id"
}
