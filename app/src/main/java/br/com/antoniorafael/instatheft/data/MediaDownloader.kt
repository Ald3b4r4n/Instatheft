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
        val dir = if (item.isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
        val request = DownloadManager.Request(Uri.parse(item.url))
            .setTitle(fileName)
            .setDescription(post.ownerUsername?.let { "@$it" } ?: "Instatheft")
            .setMimeType(if (item.isVideo) "video/mp4" else mimeFor(item.url))
            .addRequestHeader("User-Agent", InstagramExtractor.DESKTOP_UA)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(dir, "$FOLDER/$fileName")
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
            val owner = post.ownerUsername?.replace(Regex("[^A-Za-z0-9._]"), "")?.takeIf { it.isNotEmpty() } ?: "instagram"
            val ext = if (item.isVideo) "mp4" else extensionFor(item.url)
            if (post.isProfile) return "${owner}_foto_perfil.$ext"
            val suffix = if (post.items.size > 1) "_${index + 1}" else ""
            return "${owner}_${post.shortcode}$suffix.$ext"
        }

        private fun extensionFor(url: String): String {
            val path = url.substringBefore('?').lowercase()
            return when {
                path.endsWith(".webp") -> "webp"
                path.endsWith(".png") -> "png"
                path.endsWith(".heic") -> "heic"
                else -> "jpg"
            }
        }

        private fun mimeFor(url: String) = when (extensionFor(url)) {
            "webp" -> "image/webp"
            "png" -> "image/png"
            "heic" -> "image/heic"
            else -> "image/jpeg"
        }
    }
}
