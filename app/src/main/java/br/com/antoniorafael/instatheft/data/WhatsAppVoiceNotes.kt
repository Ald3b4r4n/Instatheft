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

/**
 * Mensagens de voz que o WhatsApp já baixou no aparelho.
 *
 * Nem toda versão do WhatsApp oferece "Compartilhar" em mensagens de voz. Como nos status
 * ([WhatsAppStatuses]), o usuário concede uma vez o acesso só a esta pasta pelo seletor do sistema.
 * O WhatsApp separa os arquivos em subpastas por semana (`202650`); só elas são lidas.
 */
class WhatsAppVoiceNotes(private val context: Context) {

    private val resolver get() = context.contentResolver

    /** Endereço inicial do seletor, já apontando para a pasta de mensagens de voz. */
    fun initialUri(app: WhatsAppApp): Uri = DocumentsContract.buildDocumentUri(
        WhatsAppStatuses.EXTERNAL_STORAGE_AUTHORITY,
        "primary:" + if (Build.VERSION.SDK_INT >= 30) modernPath(app) else legacyPath(app),
    )

    fun grantedTree(app: WhatsAppApp): Uri? =
        resolver.persistedUriPermissions.firstOrNull { it.isReadPermission && isTreeFor(it.uri, app) }?.uri

    /** Guarda a permissão se a pasta escolhida for mesmo a de mensagens de voz deste app. */
    fun accept(uri: Uri, app: WhatsAppApp): Boolean {
        if (!isTreeFor(uri, app)) return false
        resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return true
    }

    /** Áudios das [weeks] semanas mais recentes, do mais novo para o mais antigo. */
    suspend fun list(tree: Uri, weeks: Int): VoiceNotePage = withContext(Dispatchers.IO) {
        val folders = children(tree, DocumentsContract.getTreeDocumentId(tree))
            .filter { it.mime == Document.MIME_TYPE_DIR && isWeekFolder(it.name) }
            .sortedByDescending { it.name }
        val items = folders.take(weeks).flatMap { folder ->
            ensureActive()
            children(tree, folder.id).filter { isVoiceNote(it.name, it.mime) }.map {
                VoiceNote(DocumentsContract.buildDocumentUriUsingTree(tree, it.id), it.name, it.modified, it.size)
            }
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
        private val extensions = setOf("opus", "ogg", "m4a", "aac", "amr", "mp3")

        internal fun modernPath(app: WhatsAppApp) = app.modernPath.replace(".Statuses", folderName(app))
        internal fun legacyPath(app: WhatsAppApp) = app.legacyPath.replace(".Statuses", folderName(app))

        private fun folderName(app: WhatsAppApp) = when (app) {
            WhatsAppApp.WHATSAPP -> "WhatsApp Voice Notes"
            WhatsAppApp.BUSINESS -> "WhatsApp Business Voice Notes"
        }

        internal fun isVoiceFolder(documentId: String, app: WhatsAppApp): Boolean {
            val path = documentId.substringAfter(':').trimEnd('/')
            return path.equals(modernPath(app), ignoreCase = true) || path.equals(legacyPath(app), ignoreCase = true)
        }

        internal fun isWeekFolder(name: String) = weekFolder.matches(name)

        internal fun isVoiceNote(name: String, mime: String?): Boolean =
            !name.startsWith('.') && mime != Document.MIME_TYPE_DIR &&
                name.substringAfterLast('.', "").lowercase() in extensions

        private fun isTreeFor(uri: Uri, app: WhatsAppApp): Boolean =
            uri.authority == WhatsAppStatuses.EXTERNAL_STORAGE_AUTHORITY &&
                runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()?.let { isVoiceFolder(it, app) } == true
    }
}
