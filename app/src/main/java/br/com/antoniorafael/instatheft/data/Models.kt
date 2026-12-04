package br.com.antoniorafael.instatheft.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

@Serializable
enum class MediaType { IMAGE, VIDEO, AUDIO }

/** Rede social de origem do post. */
@Serializable
enum class Platform { INSTAGRAM, TIKTOK, X }

@Serializable
data class MediaItem(
    val type: MediaType,
    val url: String,
    val thumbnailUrl: String,
    val width: Int = 0,
    val height: Int = 0,
) {
    val isVideo: Boolean get() = type == MediaType.VIDEO
    val isAudio: Boolean get() = type == MediaType.AUDIO

    /** Proporção largura/altura, limitada para manter a grade agradável. */
    val aspectRatio: Float
        get() = if (width > 0 && height > 0) (width.toFloat() / height).coerceIn(0.56f, 1.91f) else 0.8f
}

@Serializable
data class InstagramPost(
    val shortcode: String,
    val ownerUsername: String? = null,
    val ownerAvatarUrl: String? = null,
    val caption: String? = null,
    val takenAt: Long? = null,
    val items: List<MediaItem>,
    /** Foto de perfil (shortcode = "profile:usuario"), não um post. */
    val isProfile: Boolean = false,
    val platform: Platform = Platform.INSTAGRAM,
    /** Endereço canônico do post quando não é do Instagram. */
    val sourceUrl: String? = null,
    /**
     * Cabeçalhos exigidos pelo servidor da mídia (o TikTok só entrega o vídeo com os cookies
     * da página). Ficam só na memória, nunca no histórico.
     */
    @Transient val downloadHeaders: Map<String, String> = emptyMap(),
) {
    val permalink: String
        get() = when {
            sourceUrl != null -> sourceUrl
            isProfile && ownerUsername != null -> InstagramUrl.profileUrl(ownerUsername)
            else -> "https://www.instagram.com/p/$shortcode/"
        }

    companion object {
        const val PROFILE_PREFIX = "profile:"
        const val TIKTOK_PREFIX = "tiktok:"
        const val X_PREFIX = "x:"
    }

    /** Falso quando algum vídeo veio sem URL (ex.: página de incorporação). */
    val isComplete: Boolean get() = items.isNotEmpty() && items.all { it.url.isNotEmpty() }

    fun onlyDownloadable(): InstagramPost = copy(items = items.filter { it.url.isNotEmpty() })
}

/** Falhas de extração tipadas para a UI mostrar mensagens úteis. */
class ExtractionException(val reason: Reason, message: String? = null, cause: Throwable? = null) :
    Exception(message ?: reason.name, cause) {
    enum class Reason {
        INVALID_LINK, STORY_UNSUPPORTED, NOT_FOUND, RATE_LIMITED, NETWORK, PARSE,

        /** Sem login: o post é privado (ou o Instagram não liberou sem sessão). */
        PRIVATE,

        /** Com login: a conta conectada não tem acesso (não segue o perfil). */
        NO_ACCESS,

        /** Com login: os cookies da sessão não valem mais. */
        SESSION_EXPIRED,

        /** TikTok: vídeo privado ou só para amigos. */
        TIKTOK_PRIVATE,

        /** X: o post só aparece com login (conta protegida, conteúdo sensível) ou foi removido. */
        X_UNAVAILABLE,

        /** O post existe, mas não tem vídeo, GIF nem foto para baixar. */
        NO_MEDIA,
    }
}
