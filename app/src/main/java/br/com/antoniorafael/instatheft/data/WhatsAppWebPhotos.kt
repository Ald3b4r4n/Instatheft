package br.com.antoniorafael.instatheft.data

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import br.com.antoniorafael.instatheft.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

internal const val WHATSAPP_WEB_ORIGIN = "https://web.whatsapp.com"
internal const val WHATSAPP_PHOTO_MAX_BYTES = 4 * 1024 * 1024

private fun httpsUrl(url: String): HttpUrl? = url.toHttpUrlOrNull()?.takeIf {
    it.isHttps && it.port == 443 && it.username.isEmpty() && it.password.isEmpty()
}

internal fun isWhatsAppWebPage(url: String): Boolean = httpsUrl(url)?.host == "web.whatsapp.com"

internal fun isWhatsAppBrowserPhoto(url: String): Boolean = isWhatsAppWebPage(url.removePrefix("blob:"))

internal fun isWhatsAppCdnPhoto(url: String): Boolean =
    httpsUrl(url)?.host?.endsWith(".whatsapp.net") == true

internal fun whatsAppDesktopUserAgent(defaultUserAgent: String): String {
    val chromium = Regex("Chrome/[0-9.]+").find(defaultUserAgent)?.value ?: return defaultUserAgent
    return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) $chromium Safari/537.36"
}

internal class WhatsAppWebPhotos(private val context: Context, httpClient: OkHttpClient) {
    private val client = httpClient.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .callTimeout(15, TimeUnit.SECONDS)
        .build()

    private class Photo(val bytes: ByteArray, val mime: String, val suffix: String)

    private fun load(source: String, userAgent: String): Photo {
        val bytes = if (source.startsWith("data:")) decodeDataUrl(source) else download(source, userAgent)
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        val mime = options.outMimeType ?: throw IOException("Invalid image")
        val suffix = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: throw IOException("Unknown image type")
        return Photo(bytes, mime, suffix)
    }

    /** Salva em Imagens/Instatheft/WhatsApp. */
    suspend fun saveToGallery(source: String, userAgent: String): Unit = withContext(Dispatchers.IO) {
        val photo = load(source, userAgent)
        ensureActive()
        val name = "whatsapp_foto_${System.currentTimeMillis()}.${photo.suffix}"
        if (Build.VERSION.SDK_INT >= 29) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, photo.mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/${MediaDownloader.FOLDER}/$GALLERY_SUBFOLDER")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val target = resolver.insert(collection, values) ?: throw IOException("MediaStore insert")
            try {
                (resolver.openOutputStream(target) ?: throw IOException("openOutputStream")).use { it.write(photo.bytes) }
                resolver.update(target, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            } catch (e: Exception) {
                resolver.delete(target, null, null)
                throw e
            }
        } else {
            @Suppress("DEPRECATION")
            val base = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
            val dir = File(base, "${MediaDownloader.FOLDER}/$GALLERY_SUBFOLDER").apply { mkdirs() }
            val file = File(dir, name)
            file.writeBytes(photo.bytes)
            MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf(photo.mime), null)
        }
    }

    suspend fun copyToClipboard(source: String, userAgent: String): Unit = withContext(Dispatchers.IO) {
        val photo = load(source, userAgent)
        val bytes = photo.bytes
        val suffix = photo.suffix

        ensureActive()
        val dir = File(context.cacheDir, "whatsapp-clipboard")
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Could not create photo cache")
        val file = File.createTempFile("photo-", ".$suffix", dir)
        try {
            file.writeBytes(bytes)
            ensureActive()
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.whatsapp.photos", file)
            val clip = ClipData.newUri(context.contentResolver, context.getString(R.string.whatsapp_web_photo), uri)
            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
        } catch (e: Exception) {
            file.delete()
            throw e
        }

        // Keep the previous photo available if preparing its replacement fails.
        dir.listFiles()?.filter { it != file }?.forEach { it.delete() }
    }

    companion object {
        const val GALLERY_SUBFOLDER = "WhatsApp"
    }

    private fun download(url: String, userAgent: String): ByteArray {
        require(isWhatsAppCdnPhoto(url))
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Referer", "$WHATSAPP_WEB_ORIGIN/")
            .build()
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Photo request failed (${response.code})")
            val body = response.body ?: throw IOException("Empty photo response")
            val source = body.source()
            if (source.request(WHATSAPP_PHOTO_MAX_BYTES.toLong() + 1)) throw IOException("Photo too large")
            source.readByteArray()
        }
    }

    private fun decodeDataUrl(data: String): ByteArray {
        val metadata = data.substringBefore(',')
        if (!metadata.endsWith(";base64") || data.length > WHATSAPP_PHOTO_MAX_BYTES * 4 / 3 + 100) {
            throw IOException("Invalid photo data URL")
        }
        return Base64.decode(data.substringAfter(',', ""), Base64.DEFAULT).also {
            if (it.size > WHATSAPP_PHOTO_MAX_BYTES) throw IOException("Photo too large")
        }
    }
}

class WhatsAppPhotoProvider : FileProvider()
