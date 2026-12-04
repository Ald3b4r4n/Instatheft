package br.com.antoniorafael.instatheft.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Converte as respostas públicas do Instagram em [InstagramPost].
 *
 * Suporta os dois formatos que o Instagram usa hoje:
 *  - "GraphQL" (`shortcode_media` / `xdt_shortcode_media`): display_url, video_url, edge_sidecar_to_children…
 *  - "API v1" (`items[]`): image_versions2, video_versions, carousel_media…
 *
 * Tudo aqui é puro (sem rede) e coberto por testes unitários.
 */
object MediaParser {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    // ---------------------------------------------------------------- entradas

    /** Resposta JSON de qualquer endpoint: procura o nó de mídia recursivamente. */
    fun parseJson(body: String, shortcode: String): InstagramPost? {
        val root = runCatching { json.parseToJsonElement(body) }.getOrNull() ?: return null
        return fromAnyElement(root, shortcode)
    }

    /** HTML da página pública de incorporação (`/p/{code}/embed/captioned/`). */
    fun parseEmbedHtml(html: String, shortcode: String): InstagramPost? {
        // 1) JSON serializado como string em "contextJSON"
        extractJsonStringValue(html, "\"contextJSON\":")?.let { ctx ->
            parseJson(ctx, shortcode)?.let { return it }
        }
        // 2) Formato antigo: window.__additionalDataLoaded('extra', {...})
        val marker = html.indexOf("__additionalDataLoaded(")
        if (marker >= 0) {
            val start = html.indexOf('{', marker)
            extractBalancedObject(html, start)?.let { obj -> parseJson(obj, shortcode)?.let { return it } }
        }
        // 3) Último recurso: tags HTML da incorporação (somente imagem)
        return parseEmbedTags(html, shortcode)
    }

    /**
     * HTML da página pública do post (`/p/{code}/`), como um visitante sem login a recebe.
     * O post vem num dos blocos `<script type="application/json">` (`xig_polaris_media`), no
     * formato da API v1, inclusive com `video_versions` quando a incorporação não traz o vídeo.
     */
    fun parsePostPage(html: String, shortcode: String): InstagramPost? {
        var from = 0
        while (true) {
            val tag = html.indexOf("<script type=\"application/json\"", from).takeIf { it >= 0 } ?: return null
            val open = html.indexOf('>', tag).takeIf { it >= 0 } ?: return null
            val close = html.indexOf("</script>", open).takeIf { it >= 0 } ?: return null
            from = close
            val block = html.substring(open + 1, close)
            if (!block.contains("\"$shortcode\"")) continue
            if (!block.contains("video_versions") && !block.contains("image_versions2") && !block.contains("display_url")) continue
            val root = runCatching { json.parseToJsonElement(block) }.getOrNull() ?: continue
            val node = findMediaNode(root) { it.str("code") == shortcode || it.str("shortcode") == shortcode } ?: continue
            val post = if (looksLikeV1Item(node)) fromV1Item(node, shortcode) else fromGraphMedia(node, shortcode)
            if (post != null) return post
        }
    }

    // ---------------------------------------------------------------- busca genérica

    private fun fromAnyElement(root: JsonElement, shortcode: String): InstagramPost? {
        val node = findMediaNode(root) ?: return null
        return if (node.containsKey("image_versions2") || node.containsKey("carousel_media") || node.containsKey("video_versions")) {
            fromV1Item(node, shortcode)
        } else {
            fromGraphMedia(node, shortcode)
        }
    }

    /** Busca em largura pelo primeiro objeto que se parece com uma mídia do Instagram. */
    internal fun findMediaNode(root: JsonElement, accept: (JsonObject) -> Boolean = { true }): JsonObject? {
        val queue = ArrayDeque<JsonElement>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 50_000) {
            visited++
            when (val el = queue.removeFirst()) {
                is JsonObject -> {
                    if ((looksLikeGraphMedia(el) || looksLikeV1Item(el)) && accept(el)) return el
                    el.values.forEach { queue.add(it) }
                }
                is JsonArray -> el.forEach { queue.add(it) }
                else -> Unit
            }
        }
        return null
    }

    private fun looksLikeGraphMedia(o: JsonObject) =
        o.containsKey("shortcode") && (o.containsKey("display_url") || o.containsKey("edge_sidecar_to_children"))

    private fun looksLikeV1Item(o: JsonObject) =
        (o.containsKey("code") || o.containsKey("pk")) &&
            (o.containsKey("image_versions2") || o.containsKey("carousel_media") || o.containsKey("video_versions"))

    // ---------------------------------------------------------------- formato GraphQL

    private fun fromGraphMedia(node: JsonObject, fallbackCode: String): InstagramPost? {
        val children = node.obj("edge_sidecar_to_children")?.arr("edges")
            ?.mapNotNull { it.asObj()?.obj("node") }
            .orEmpty()
        val items = (if (children.isNotEmpty()) children else listOf(node)).mapNotNull(::graphItem)
        if (items.isEmpty()) return null
        val owner = node.obj("owner")
        val caption = node.obj("edge_media_to_caption")?.arr("edges")
            ?.firstOrNull()?.asObj()?.obj("node")?.str("text")
        return InstagramPost(
            shortcode = node.str("shortcode") ?: fallbackCode,
            ownerUsername = owner?.str("username"),
            ownerAvatarUrl = owner?.str("profile_pic_url"),
            caption = caption,
            takenAt = node.long("taken_at_timestamp"),
            items = items,
        )
    }

    private fun graphItem(n: JsonObject): MediaItem? {
        val best = n.arr("display_resources")
            ?.mapNotNull { it.asObj() }
            ?.maxByOrNull { it.int("config_width") ?: 0 }
        val display = best?.str("src") ?: n.str("display_url") ?: return null
        val w = n.obj("dimensions")?.int("width") ?: best?.int("config_width") ?: 0
        val h = n.obj("dimensions")?.int("height") ?: best?.int("config_height") ?: 0
        val isVideo = n.bool("is_video") == true || n.str("__typename")?.contains("Video") == true
        val videoUrl = n.str("video_url")
        return when {
            isVideo && videoUrl != null -> MediaItem(MediaType.VIDEO, videoUrl, display, w, h)
            // Vídeo sem URL (comum na incorporação): marcado como incompleto para o extrator tentar outra fonte.
            isVideo -> MediaItem(MediaType.VIDEO, "", display, w, h)
            else -> MediaItem(MediaType.IMAGE, display, display, w, h)
        }
    }

    // ---------------------------------------------------------------- formato API v1

    private fun fromV1Item(node: JsonObject, fallbackCode: String): InstagramPost? {
        val carousel = node.arr("carousel_media")?.mapNotNull { it.asObj() }.orEmpty()
        val items = (if (carousel.isNotEmpty()) carousel else listOf(node)).mapNotNull(::v1Item)
        if (items.isEmpty()) return null
        val user = node.obj("user") ?: node.obj("owner")
        return InstagramPost(
            shortcode = node.str("code") ?: fallbackCode,
            ownerUsername = user?.str("username"),
            ownerAvatarUrl = user?.str("profile_pic_url"),
            caption = node.obj("caption")?.str("text"),
            takenAt = node.long("taken_at"),
            items = items,
        )
    }

    private fun v1Item(n: JsonObject): MediaItem? {
        val image = n.obj("image_versions2")?.arr("candidates")
            ?.mapNotNull { it.asObj() }
            ?.maxByOrNull { it.int("width") ?: 0 }
        val thumb = image?.str("url")
        val video = n.arr("video_versions")
            ?.mapNotNull { it.asObj() }
            ?.maxByOrNull { (it.int("width") ?: 0) * 10 + (it.int("type") ?: 0) }
        val w = n.int("original_width") ?: image?.int("width") ?: 0
        val h = n.int("original_height") ?: image?.int("height") ?: 0
        return when {
            video?.str("url") != null -> MediaItem(MediaType.VIDEO, video.str("url")!!, thumb ?: video.str("url")!!, w, h)
            thumb != null -> MediaItem(MediaType.IMAGE, thumb, thumb, w, h)
            else -> null
        }
    }

    // ---------------------------------------------------------------- HTML da incorporação

    private val IMG_TAG = Regex("""<img[^>]+class="[^"]*EmbeddedMediaImage[^"]*"[^>]*>""", RegexOption.IGNORE_CASE)
    private val SRC = Regex("""\ssrc="([^"]+)"""")
    private val USERNAME = Regex("""class="[^"]*UsernameText[^"]*"[^>]*>([^<]+)<""")

    private fun parseEmbedTags(html: String, shortcode: String): InstagramPost? {
        val tag = IMG_TAG.find(html)?.value ?: return null
        val src = SRC.find(tag)?.groupValues?.get(1)?.let(::htmlUnescape) ?: return null
        return InstagramPost(
            shortcode = shortcode,
            ownerUsername = USERNAME.find(html)?.groupValues?.get(1)?.trim(),
            items = listOf(MediaItem(MediaType.IMAGE, src, src)),
        )
    }

    // ---------------------------------------------------------------- utilitários de texto

    /** Lê o literal de string JSON que segue [key] e devolve o conteúdo já sem escapes. */
    internal fun extractJsonStringValue(text: String, key: String): String? {
        var i = text.indexOf(key)
        if (i < 0) return null
        i += key.length
        while (i < text.length && text[i].isWhitespace()) i++
        if (i >= text.length || text[i] != '"') return null
        val start = i
        i++
        while (i < text.length) {
            when (text[i]) {
                '\\' -> i += 2
                '"' -> {
                    val literal = text.substring(start, i + 1)
                    return runCatching { json.decodeFromString<String>(literal) }.getOrNull()
                }
                else -> i++
            }
        }
        return null
    }

    /** Extrai um objeto `{...}` balanceado a partir de [start], respeitando strings. */
    internal fun extractBalancedObject(text: String, start: Int): String? {
        if (start < 0 || start >= text.length || text[start] != '{') return null
        var depth = 0
        var inString = false
        var i = start
        while (i < text.length) {
            val c = text[i]
            if (inString) {
                if (c == '\\') i++ else if (c == '"') inString = false
            } else when (c) {
                '"' -> inString = true
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return text.substring(start, i + 1)
                }
            }
            i++
        }
        return null
    }

    private fun htmlUnescape(s: String) = s
        .replace("&amp;", "&").replace("&quot;", "\"").replace("&#039;", "'")
        .replace("&lt;", "<").replace("&gt;", ">")

    // ---------------------------------------------------------------- acesso seguro ao JSON

    private fun JsonElement.asObj(): JsonObject? = this as? JsonObject
    private fun JsonObject.obj(k: String): JsonObject? = this[k] as? JsonObject
    private fun JsonObject.arr(k: String): JsonArray? = this[k] as? JsonArray
    private fun JsonObject.prim(k: String): JsonPrimitive? = (this[k] as? JsonPrimitive)?.takeUnless { it is JsonNull }
    private fun JsonObject.str(k: String): String? = prim(k)?.contentOrNull?.takeIf { it.isNotBlank() }
    private fun JsonObject.int(k: String): Int? = prim(k)?.intOrNull
    private fun JsonObject.long(k: String): Long? = prim(k)?.longOrNull
    private fun JsonObject.bool(k: String): Boolean? = prim(k)?.booleanOrNull
}
