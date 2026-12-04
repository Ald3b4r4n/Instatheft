package br.com.antoniorafael.instatheft.data

/** Reconhece links do TikTok colados ou compartilhados (inclusive no meio de um texto). */
object TikTokUrl {

    sealed interface Parsed {
        /** Link completo: www.tiktok.com/@usuario/video/123 ou /photo/123. */
        data class Post(val id: String, val username: String?, val kind: String) : Parsed

        /** Link curto (vm.tiktok.com/…, vt.tiktok.com/…, tiktok.com/t/…): precisa seguir o redirecionamento. */
        data class Short(val url: String) : Parsed

        data object Invalid : Parsed
    }

    private val POST = Regex(
        """(?:https?://)?(?:www\.|m\.)?tiktok\.com/@([A-Za-z0-9._-]{1,64})/(video|photo)/(\d{6,25})""",
        RegexOption.IGNORE_CASE,
    )
    private val EMBED = Regex(
        """(?:https?://)?(?:www\.|m\.)?tiktok\.com/(?:embed(?:/v2)?|v)/(\d{6,25})""",
        RegexOption.IGNORE_CASE,
    )
    private val SHORT = Regex(
        """(?:https?://)?(?:(?:vm|vt)\.tiktok\.com/[A-Za-z0-9]{4,20}|(?:www\.|m\.)?tiktok\.com/t/[A-Za-z0-9]{4,20})/?""",
        RegexOption.IGNORE_CASE,
    )

    fun isTikTok(text: String?): Boolean = !text.isNullOrBlank() && parse(text) != Parsed.Invalid

    fun parse(text: String?): Parsed {
        if (text.isNullOrBlank()) return Parsed.Invalid
        POST.find(text)?.let { m ->
            return Parsed.Post(id = m.groupValues[3], username = m.groupValues[1], kind = m.groupValues[2].lowercase())
        }
        EMBED.find(text)?.let { m -> return Parsed.Post(id = m.groupValues[1], username = null, kind = "video") }
        SHORT.find(text)?.let { m -> return Parsed.Short(normalize(m.value)) }
        return Parsed.Invalid
    }

    /** Primeiro link do TikTok no texto (útil para "Compartilhar"). */
    fun extractLink(text: String?): String? {
        if (text.isNullOrBlank()) return null
        return (POST.find(text) ?: EMBED.find(text) ?: SHORT.find(text))?.value?.let(::normalize)
    }

    /** Endereço da página do post. Sem o usuário, o TikTok aceita "@" e redireciona. */
    fun postUrl(id: String, username: String?, kind: String = "video"): String =
        "https://www.tiktok.com/@${username.orEmpty()}/${if (kind == "photo") "photo" else "video"}/$id"

    private fun normalize(raw: String): String =
        if (raw.startsWith("http", ignoreCase = true)) raw else "https://$raw"
}
