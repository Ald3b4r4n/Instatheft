package br.com.antoniorafael.instatheft.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** Apps de WhatsApp suportados e onde cada um guarda os status já vistos. */
enum class WhatsAppApp(val packageName: String, internal val modernPath: String, internal val legacyPath: String) {
    WHATSAPP("com.whatsapp", "Android/media/com.whatsapp/WhatsApp/Media/.Statuses", "WhatsApp/Media/.Statuses"),
    BUSINESS(
        "com.whatsapp.w4b",
        "Android/media/com.whatsapp.w4b/WhatsApp Business/Media/.Statuses",
        "WhatsApp Business/Media/.Statuses",
    );

    /** Android 11+ guarda em Android/media; versões antigas, na raiz do armazenamento. */
    val relativePath: String get() = if (Build.VERSION.SDK_INT >= 30) modernPath else legacyPath
}

data class StatusItem(
    val uri: Uri,
    val name: String,
    val isVideo: Boolean,
    val modified: Long,
    val size: Long,
)

/**
 * Status do WhatsApp que o próprio WhatsApp já baixou no aparelho (os que você viu).
 *
 * O Android não deixa um app ler a pasta de outro: o usuário concede acesso só à pasta
 * `.Statuses` pelo seletor de pastas do sistema (Storage Access Framework), uma vez.
 * O Instatheft só lê essa pasta e copia para a galeria o que você escolher salvar.
 */
class WhatsAppStatuses(private val context: Context) {

    private val resolver get() = context.contentResolver

    fun isInstalled(app: WhatsAppApp): Boolean =
        runCatching { context.packageManager.getPackageInfo(app.packageName, 0); true }.getOrDefault(false)

    /** Endereço inicial do seletor de pastas, já apontando para `.Statuses`. */
    fun initialUri(app: WhatsAppApp): Uri =
        DocumentsContract.buildDocumentUri(EXTERNAL_STORAGE_AUTHORITY, "primary:${app.relativePath}")

    /** Pasta já concedida (e ainda válida) para este app, se houver. */
    fun grantedTree(app: WhatsAppApp): Uri? =
        resolver.persistedUriPermissions.firstOrNull { it.isReadPermission && isTreeFor(it.uri, app) }?.uri

    /** Guarda a permissão se a pasta escolhida for mesmo a de status deste app. */
    fun accept(uri: Uri, app: WhatsAppApp): Boolean {
        if (!isTreeFor(uri, app)) return false
        resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return true
    }

    suspend fun list(tree: Uri): List<StatusItem> = withContext(Dispatchers.IO) {
        val treeId = DocumentsContract.getTreeDocumentId(tree)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, treeId)
        val columns = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE,
        )
        val items = mutableListOf<StatusItem>()
        resolver.query(children, columns, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(1) ?: continue
                val kind = mediaKind(name, c.getString(2)) ?: continue
                items += StatusItem(
                    uri = DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0)),
                    name = name,
                    isVideo = kind == MediaType.VIDEO,
                    modified = c.getLong(3),
                    size = c.getLong(4),
                )
            }
        }
        items.sortedByDescending { it.modified }
    }

    /** Copia o status para Imagens/Instatheft/Status ou Filmes/Instatheft/Status. */
    suspend fun save(item: StatusItem): Unit = withContext(Dispatchers.IO) {
        val name = "status_${item.name}"
        val mime = mimeFor(item.name, item.isVideo)
        if (Build.VERSION.SDK_INT >= 29) {
            val collection = if (item.isVideo) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val dir = if (item.isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "$dir/${MediaDownloader.FOLDER}/$SUBFOLDER")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val target = resolver.insert(collection, values) ?: throw IOException("MediaStore insert")
            try {
                copy(item.uri, resolver.openOutputStream(target) ?: throw IOException("openOutputStream"))
                resolver.update(target, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            } catch (e: Exception) {
                resolver.delete(target, null, null)
                throw e
            }
        } else {
            // Android 8/9: grava direto na pasta pública (exige WRITE_EXTERNAL_STORAGE) e avisa a galeria.
            @Suppress("DEPRECATION")
            val base = Environment.getExternalStoragePublicDirectory(
                if (item.isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES,
            )
            val dir = File(base, "${MediaDownloader.FOLDER}/$SUBFOLDER").apply { mkdirs() }
            val file = File(dir, name)
            copy(item.uri, file.outputStream())
            MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf(mime), null)
        }
    }

    private fun copy(from: Uri, output: java.io.OutputStream) {
        output.use { out ->
            (resolver.openInputStream(from) ?: throw IOException("openInputStream")).use { it.copyTo(out) }
        }
    }

    companion object {
        const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"
        const val SUBFOLDER = "Status"

        /** O documento da pasta é "volume:caminho" (ex.: "primary:Android/media/com.whatsapp/…/.Statuses"). */
        internal fun isStatusFolder(documentId: String, app: WhatsAppApp): Boolean {
            val path = documentId.substringAfter(':').trimEnd('/')
            return path.equals(app.modernPath, ignoreCase = true) || path.equals(app.legacyPath, ignoreCase = true)
        }

        internal fun mediaKind(name: String, mime: String?): MediaType? {
            if (name.startsWith('.')) return null // .nomedia e afins
            val lower = name.lowercase()
            return when {
                mime?.startsWith("video/") == true || lower.endsWith(".mp4") || lower.endsWith(".3gp") -> MediaType.VIDEO
                mime?.startsWith("image/") == true || lower.endsWith(".jpg") || lower.endsWith(".jpeg") ||
                    lower.endsWith(".png") || lower.endsWith(".webp") -> MediaType.IMAGE
                else -> null
            }
        }

        internal fun mimeFor(name: String, isVideo: Boolean): String {
            val lower = name.lowercase()
            return when {
                isVideo && lower.endsWith(".3gp") -> "video/3gpp"
                isVideo -> "video/mp4"
                lower.endsWith(".png") -> "image/png"
                lower.endsWith(".webp") -> "image/webp"
                else -> "image/jpeg"
            }
        }

        private fun isTreeFor(uri: Uri, app: WhatsAppApp): Boolean =
            uri.authority == EXTERNAL_STORAGE_AUTHORITY &&
                runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()?.let { isStatusFolder(it, app) } == true
    }
}
