package br.com.antoniorafael.instatheft.data

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

data class VoiceNote(val uri: Uri, val name: String, val modified: Long, val size: Long)

data class VoiceNotePage(val items: List<VoiceNote>, val hasOlder: Boolean)

/** As duas pastas em que o WhatsApp guarda áudio. Cada uma tem a sua permissão. */
enum class AudioFolder(internal val suffix: String) {
    /** Mensagens de voz gravadas na conversa, em subpastas por semana (`202650`). */
    VOICE("Voice Notes"),

    /** Áudios que chegam como arquivo, o que inclui os encaminhados. Também há subpastas, como `Sent`. */
    FILES("Audio"),
}

/**
 * Áudios que o WhatsApp já baixou no aparelho.
 *
 * Nem toda versão do WhatsApp oferece "Compartilhar" em mensagens de voz. Como nos status
 * ([WhatsAppStatuses]), o usuário concede uma vez o acesso só a cada pasta ([AudioFolder]) pelo
 * seletor do sistema.
 */
class WhatsAppVoiceNotes(private val context: Context) {

    private val resolver get() = context.contentResolver

    /** Endereço inicial do seletor, já apontando para a pasta. */
    fun initialUri(app: WhatsAppApp, folder: AudioFolder): Uri = DocumentsContract.buildDocumentUri(
        WhatsAppStatuses.EXTERNAL_STORAGE_AUTHORITY,
        "primary:" + if (Build.VERSION.SDK_INT >= 30) modernPath(app, folder) else legacyPath(app, folder),
    )

    fun grantedTree(app: WhatsAppApp, folder: AudioFolder): Uri? =
        resolver.persistedUriPermissions.firstOrNull { it.isReadPermission && isTreeFor(it.uri, app, folder) }?.uri

    /** Guarda a permissão se a pasta escolhida for mesmo a esperada. */
    fun accept(uri: Uri, app: WhatsAppApp, folder: AudioFolder): Boolean {
        if (!isTreeFor(uri, app, folder)) return false
        resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return true
    }

    /** Os áudios mais recentes, do mais novo para o mais antigo. Cada página traz mais alguns. */
    suspend fun list(tree: Uri, folder: AudioFolder, pages: Int): VoiceNotePage = when (folder) {
        AudioFolder.VOICE -> listVoice(tree, pages * PAGE_WEEKS)
        AudioFolder.FILES -> listFiles(tree, pages * PAGE_FILES)
    }

    private suspend fun listFiles(tree: Uri, limit: Int): VoiceNotePage = withContext(Dispatchers.IO) {
        val root = children(tree, DocumentsContract.getTreeDocumentId(tree))
        val nested = root.filter { it.mime == Document.MIME_TYPE_DIR }.flatMap {
            ensureActive()
            children(tree, it.id)
        }
        val items = (root + nested).filter { isVoiceNote(it.name, it.mime) }.sortedByDescending { it.modified }
        VoiceNotePage(items.take(limit).map { it.toNote(tree) }, hasOlder = items.size > limit)
    }

    private suspend fun listVoice(tree: Uri, weeks: Int): VoiceNotePage = withContext(Dispatchers.IO) {
        val folders = children(tree, DocumentsContract.getTreeDocumentId(tree))
            .filter { it.mime == Document.MIME_TYPE_DIR && isWeekFolder(it.name) }
            .sortedByDescending { it.name }
        val items = folders.take(weeks).flatMap { folder ->
            ensureActive()
            children(tree, folder.id).filter { isVoiceNote(it.name, it.mime) }.map { it.toNote(tree) }
        }
        VoiceNotePage(items.sortedByDescending { it.modified }, hasOlder = folders.size > weeks)
    }

    /** Duração em milissegundos, ou null se o arquivo não puder ser lido. */
    suspend fun duration(uri: Uri): Long? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private class Entry(val id: String, val name: String, val mime: String?, val modified: Long, val size: Long)

    private fun Entry.toNote(tree: Uri) =
        VoiceNote(DocumentsContract.buildDocumentUriUsingTree(tree, id), name, modified, size)

    private fun children(tree: Uri, parentId: String): List<Entry> {
        val columns = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_LAST_MODIFIED,
            Document.COLUMN_SIZE,
        )
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
        return buildList {
            resolver.query(uri, columns, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    add(Entry(c.getString(0) ?: continue, c.getString(1) ?: continue, c.getString(2), c.getLong(3), c.getLong(4)))
                }
            }
        }
    }

    companion object {
        private val weekFolder = Regex("""\d{6}""")
        private val extensions = setOf("opus", "ogg", "oga", "m4a", "aac", "amr", "mp3", "wav", "flac")
        private const val PAGE_WEEKS = 8
        private const val PAGE_FILES = 100

        internal fun modernPath(app: WhatsAppApp, folder: AudioFolder) =
            app.modernPath.replace(".Statuses", folderName(app, folder))

        internal fun legacyPath(app: WhatsAppApp, folder: AudioFolder) =
            app.legacyPath.replace(".Statuses", folderName(app, folder))

        private fun folderName(app: WhatsAppApp, folder: AudioFolder) = when (app) {
            WhatsAppApp.WHATSAPP -> "WhatsApp "
            WhatsAppApp.BUSINESS -> "WhatsApp Business "
        } + folder.suffix

        internal fun isAudioFolder(documentId: String, app: WhatsAppApp, folder: AudioFolder): Boolean {
            val path = documentId.substringAfter(':').trimEnd('/')
            return path.equals(modernPath(app, folder), ignoreCase = true) || path.equals(legacyPath(app, folder), ignoreCase = true)
        }

        internal fun isWeekFolder(name: String) = weekFolder.matches(name)

        internal fun isVoiceNote(name: String, mime: String?): Boolean =
            !name.startsWith('.') && mime != Document.MIME_TYPE_DIR &&
                name.substringAfterLast('.', "").lowercase() in extensions

        private fun isTreeFor(uri: Uri, app: WhatsAppApp, folder: AudioFolder): Boolean =
            uri.authority == WhatsAppStatuses.EXTERNAL_STORAGE_AUTHORITY &&
                runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()?.let { isAudioFolder(it, app, folder) } == true
    }
}
