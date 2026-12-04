package br.com.antoniorafael.instatheft.data

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.core.content.getSystemService

/** Estado de um download acompanhado pela UI. */
sealed interface DownloadState {
    data object Idle : DownloadState
    data object Queued : DownloadState
    data class Running(val progress: Float) : DownloadState
    data object Done : DownloadState
    data object Failed : DownloadState
}

/**
 * Baixa arquivos com o DownloadManager do sistema: continua em segundo plano, mostra notificação
 * e salva em pastas públicas (Imagens/Instatheft e Filmes/Instatheft), visíveis na galeria.
 */
class MediaDownloader(context: Context) {

    private val manager: DownloadManager = requireNotNull(context.getSystemService())

    fun enqueue(post: InstagramPost, item: MediaItem, index: Int): Long {
        val fileName = fileName(post, item, index)
        val dir = when (item.type) {
            MediaType.VIDEO -> Environment.DIRECTORY_MOVIES
            MediaType.AUDIO -> Environment.DIRECTORY_MUSIC
            MediaType.IMAGE -> Environment.DIRECTORY_PICTURES
        }
        val mime = when (item.type) {
            MediaType.VIDEO -> "video/mp4"
            MediaType.AUDIO -> "audio/mpeg"
            MediaType.IMAGE -> mimeFor(item.url)
        }
        val request = DownloadManager.Request(Uri.parse(item.url))
            .setTitle(fileName)
            .setDescription(post.ownerUsername?.let { "@$it" } ?: "Instatheft")
            .setMimeType(mime)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(dir, "$FOLDER/$fileName")
        val headers = post.downloadHeaders.ifEmpty { mapOf("User-Agent" to InstagramExtractor.DESKTOP_UA) }
        headers.forEach { (name, value) -> request.addRequestHeader(name, value) }
        return manager.enqueue(request)
    }

    /** Consulta o estado atual de vários downloads de uma vez. */
    fun query(ids: Collection<Long>): Map<Long, DownloadState> {
        if (ids.isEmpty()) return emptyMap()
        val result = HashMap<Long, DownloadState>()
        manager.query(DownloadManager.Query().setFilterById(*ids.toLongArray()))?.use { c ->
            val idCol = c.getColumnIndexOrThrow(DownloadManager.COLUMN_ID)
            val statusCol = c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)
            val doneCol = c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
            val totalCol = c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
            while (c.moveToNext()) {
                val total = c.getLong(totalCol)
                result[c.getLong(idCol)] = when (c.getInt(statusCol)) {
                    DownloadManager.STATUS_SUCCESSFUL -> DownloadState.Done
                    DownloadManager.STATUS_FAILED -> DownloadState.Failed
                    DownloadManager.STATUS_RUNNING ->
                        DownloadState.Running(if (total > 0) c.getLong(doneCol).toFloat() / total else 0f)
                    else -> DownloadState.Queued
                }
            }
        }
        // IDs que sumiram (download cancelado pelo usuário na notificação)
        ids.filterNot(result::containsKey).forEach { result[it] = DownloadState.Failed }
        return result
    }

    companion object {
        const val FOLDER = "Instatheft"

        internal fun fileName(post: InstagramPost, item: MediaItem, index: Int): String {
            val fallback = when (post.platform) {
                Platform.TIKTOK -> "tiktok"
                Platform.X -> "x"
                Platform.INSTAGRAM -> "instagram"
            }
            val owner = post.ownerUsername?.replace(Regex("[^A-Za-z0-9._]"), "")?.takeIf { it.isNotEmpty() } ?: fallback
            val ext = when (item.type) {
                MediaType.VIDEO -> "mp4"
                MediaType.AUDIO -> "mp3"
                MediaType.IMAGE -> extensionFor(item.url)
            }
            if (post.isProfile) return "${owner}_foto_perfil.$ext"
            if (post.platform == Platform.TIKTOK) {
                val id = post.shortcode.removePrefix(InstagramPost.TIKTOK_PREFIX)
                if (item.isAudio) return "${owner}_tiktok_${id}_audio.$ext"
                val visual = post.items.filterNot { it.isAudio }
                val suffix = if (visual.size > 1) "_${visual.indexOf(item) + 1}" else ""
                return "${owner}_tiktok_$id$suffix.$ext"
            }
            val suffix = if (post.items.size > 1) "_${index + 1}" else ""
            if (post.platform == Platform.X) {
                return "${owner}_x_${post.shortcode.removePrefix(InstagramPost.X_PREFIX)}$suffix.$ext"
            }
            return "${owner}_${post.shortcode}$suffix.$ext"
        }

        private fun extensionFor(url: String): String {
            val path = url.substringBefore('?').lowercase()
            return when {
                path.endsWith(".webp") -> "webp"
                path.endsWith(".png") -> "png"
                path.endsWith(".heic") -> "heic"
                path.endsWith(".avif") -> "avif"
                else -> "jpg"
            }
        }

        private fun mimeFor(url: String) = when (extensionFor(url)) {
            "webp" -> "image/webp"
            "png" -> "image/png"
            "heic" -> "image/heic"
            "avif" -> "image/avif"
            else -> "image/jpeg"
        }
    }
}
