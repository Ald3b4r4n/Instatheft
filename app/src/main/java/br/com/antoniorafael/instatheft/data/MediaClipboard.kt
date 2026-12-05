package br.com.antoniorafael.instatheft.data

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

/**
 * Copia uma foto ou um vídeo para a área de transferência, para colar em outro app.
 *
 * O arquivo é baixado para o cache do app e entra no clipboard como endereço `content://`
 * (o Android libera a leitura para o app onde a pessoa colar). Só o último item copiado fica
 * guardado.
 */
class MediaClipboard(private val context: Context, private val client: OkHttpClient) {

    class CopyException(cause: Throwable? = null) : Exception(cause)

    private val dir get() = File(context.cacheDir, "clipboard").apply { mkdirs() }

    suspend fun copy(post: InstagramPost, item: MediaItem, index: Int) {
        val file = withContext(Dispatchers.IO) { download(post, item, index) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: throw CopyException()
        clipboard.setPrimaryClip(ClipData.newUri(context.contentResolver, file.name, uri))
    }

    private fun download(post: InstagramPost, item: MediaItem, index: Int): File {
        dir.listFiles()?.forEach { it.delete() }
        val target = File(dir, MediaDownloader.fileName(post, item, index))
        val part = File(dir, target.name + ".part")
        val builder = Request.Builder().url(item.url)
        post.downloadHeaders.ifEmpty { mapOf("User-Agent" to InstagramExtractor.DESKTOP_UA) }
            .forEach { (name, value) -> builder.header(name, value) }
        try {
            client.newCall(builder.build()).execute().use { res ->
                if (!res.isSuccessful) throw CopyException()
                val body = res.body ?: throw CopyException()
                if (body.contentLength() > MAX_BYTES) throw CopyException()
                body.byteStream().use { input ->
                    part.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        var total = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            total += n
                            if (total > MAX_BYTES) throw CopyException()
                            out.write(buf, 0, n)
                        }
                    }
                }
            }
            if (!part.renameTo(target)) throw CopyException()
            return target
        } catch (e: CopyException) {
            part.delete()
            throw e
        } catch (t: Throwable) {
            part.delete()
            throw CopyException(t)
        }
    }

    private companion object {
        const val MAX_BYTES = 300L * 1024 * 1024
    }
}
