package br.com.antoniorafael.instatheft.data

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.Base64

internal const val WHATSAPP_AUDIO_BRIDGE = "InstatheftAudio"
internal const val WHATSAPP_AUDIO_MAX_BYTES = 64 * 1024 * 1024

/** Formato reconhecido pelo conteúdo do arquivo, não pelo nome ou tipo que veio de fora. */
internal enum class AudioFormat(val extension: String, val mime: String) {
    OGG("ogg", "audio/ogg"),
    MP3("mp3", "audio/mpeg"),
    AAC("aac", "audio/aac"),
    M4A("m4a", "audio/mp4"),
    AMR("amr", "audio/amr"),
    WAV("wav", "audio/x-wav"),
    FLAC("flac", "audio/flac");

    companion object {
        const val HEADER_BYTES = 12

        fun detect(header: ByteArray): AudioFormat? {
            fun has(text: String, at: Int = 0) =
                header.size >= at + text.length && text.indices.all { header[at + it] == text[it].code.toByte() }
            val first = header.getOrNull(0)?.toInt()?.and(0xFF) ?: return null
            val second = header.getOrNull(1)?.toInt()?.and(0xFF) ?: return null
            return when {
                has("OggS") -> OGG
                has("ID3") -> MP3
                has("fLaC") -> FLAC
                has("#!AMR") -> AMR
                has("RIFF") && has("WAVE", at = 8) -> WAV
                has("ftyp", at = 4) -> M4A
                first == 0xFF && (second and 0xF6) == 0xF0 -> AAC
                first == 0xFF && (second and 0xE0) == 0xE0 -> MP3
                else -> null
            }
        }
    }
}

private val audioSuffix = Regex("""\.(ogg|oga|opus|mp3|m4a|mp4|aac|amr|wav|flac)$""", RegexOption.IGNORE_CASE)

/** Nome seguro para a galeria, com a extensão do formato real (mensagens de voz .opus viram .ogg). */
internal fun whatsAppAudioName(raw: String?, format: AudioFormat, now: Long = System.currentTimeMillis()): String {
    val base = raw.orEmpty().replace(audioSuffix, "")
        .map { if (it.isLetterOrDigit() || it in " ._-()") it else '_' }.joinToString("")
        .trim(' ', '.', '_').take(80).trim()
    return "${base.ifEmpty { "whatsapp_audio_$now" }}.${format.extension}"
}

/** Salva em Música/Instatheft/WhatsApp os áudios que a pessoa escolheu. */
internal class WhatsAppAudios(private val context: Context) {

    /** Áudio recebido pelo "Compartilhar" do Android. */
    suspend fun saveShared(uri: Uri): Unit = withContext(Dispatchers.IO) {
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) throw IOException("Unsupported source")
        val resolver = context.contentResolver
        val name = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()
        save(resolver.openInputStream(uri) ?: throw IOException("openInputStream"), name)
    }

    /** Áudio baixado no WhatsApp Web. O arquivo temporário é apagado no fim. */
    suspend fun saveDownloaded(file: File, name: String?): Unit = withContext(Dispatchers.IO) {
        try {
            save(file.inputStream(), name)
        } finally {
            file.delete()
        }
    }

    private suspend fun save(source: InputStream, rawName: String?) = withContext(Dispatchers.IO) {
        BufferedInputStream(source).use { input ->
            input.mark(AudioFormat.HEADER_BYTES)
            val header = ByteArray(AudioFormat.HEADER_BYTES)
            var read = 0
            while (read < header.size) {
                val n = input.read(header, read, header.size - read)
                if (n < 0) break
                read += n
            }
            input.reset()
            val format = AudioFormat.detect(header.copyOf(read)) ?: throw IOException("Not an audio file")
            ensureActive()
            write(input, whatsAppAudioName(rawName, format), format.mime)
        }
    }

    private fun write(input: InputStream, name: String, mime: String) {
        if (Build.VERSION.SDK_INT >= 29) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/${MediaDownloader.FOLDER}/$SUBFOLDER")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val target = resolver.insert(collection, values) ?: throw IOException("MediaStore insert")
            try {
                (resolver.openOutputStream(target) ?: throw IOException("openOutputStream")).use { copy(input, it) }
                resolver.update(target, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            } catch (e: Exception) {
                resolver.delete(target, null, null)
                throw e
            }
        } else {
            @Suppress("DEPRECATION")
            val base = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
            val dir = File(base, "${MediaDownloader.FOLDER}/$SUBFOLDER").apply { mkdirs() }
            var file = File(dir, name)
            if (file.exists()) file = File(dir, "${file.nameWithoutExtension}_${System.currentTimeMillis()}.${file.extension}")
            try {
                file.outputStream().use { copy(input, it) }
            } catch (e: Exception) {
                file.delete()
                throw e
            }
            MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf(mime), null)
        }
    }

    private fun copy(input: InputStream, output: OutputStream) {
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            total += n
            if (total > MAX_SHARED_BYTES) throw IOException("Audio too large")
            output.write(buffer, 0, n)
        }
    }

    private companion object {
        const val SUBFOLDER = "WhatsApp"
        const val MAX_SHARED_BYTES = 512L * 1024 * 1024
    }
}

/**
 * Monta em arquivos temporários os áudios que a página envia em partes (ver [WHATSAPP_AUDIO_SCRIPT]).
 * Mensagens: `start|id|bytes|nome`, `chunk|id|base64`, `end|id` e `fail|id`.
 */
internal class WhatsAppAudioReceiver(private val dir: File, private val maxBytes: Int = WHATSAPP_AUDIO_MAX_BYTES) {
    sealed interface Event {
        data object Started : Event
        data class Finished(val file: File, val name: String) : Event
        data object Failed : Event
    }

    private class Transfer(val file: File, val name: String, val expected: Int) {
        val output: OutputStream = file.outputStream()
        var received = 0
    }

    private val transfers = mutableMapOf<String, Transfer>()

    fun accept(message: String): Event? {
        val parts = message.split('|', limit = 4)
        val id = parts.getOrNull(1)?.takeIf(idPattern::matches) ?: return null
        return try {
            when (parts[0]) {
                "start" -> start(id, parts)
                "chunk" -> chunk(id, parts)
                "end" -> end(id)
                "fail" -> {
                    discard(id)
                    Event.Failed
                }
                else -> null
            }
        } catch (_: IOException) {
            discard(id)
            Event.Failed
        } catch (_: IllegalArgumentException) { // base64 inválido
            discard(id)
            Event.Failed
        }
    }

    private fun start(id: String, parts: List<String>): Event? {
        if (id in transfers) return null
        val size = parts.getOrNull(2)?.toIntOrNull()
        if (size == null || size !in 1..maxBytes || transfers.size >= MAX_PARALLEL) return Event.Failed
        dir.mkdirs()
        transfers[id] = Transfer(File.createTempFile("audio-", ".part", dir), parts.getOrNull(3).orEmpty(), size)
        return Event.Started
    }

    private fun chunk(id: String, parts: List<String>): Event? {
        val transfer = transfers[id] ?: return null
        val bytes = Base64.getDecoder().decode(parts.getOrNull(2).orEmpty())
        if (bytes.size > transfer.expected - transfer.received) throw IOException("Unexpected audio size")
        transfer.output.write(bytes)
        transfer.received += bytes.size
        return null
    }

    private fun end(id: String): Event? {
        val transfer = transfers[id] ?: return null
        if (transfer.received != transfer.expected) throw IOException("Incomplete audio")
        transfer.output.close()
        transfers.remove(id)
        return Event.Finished(transfer.file, transfer.name)
    }

    private fun discard(id: String) {
        transfers.remove(id)?.let {
            runCatching { it.output.close() }
            it.file.delete()
        }
    }

    /** Descarta transferências interrompidas (a página recarregou ou a tela fechou). */
    fun clear() {
        transfers.keys.toList().forEach(::discard)
        dir.listFiles()?.forEach { it.delete() }
    }

    private companion object {
        const val MAX_PARALLEL = 4
        val idPattern = Regex("[a-z0-9]{1,32}")
    }
}

/**
 * O "Baixar" do WhatsApp Web cria um link `blob:` com o atributo download, clica nele e o revoga
 * 100 ms depois. O fetch começa dentro do próprio clique, antes da revogação, e só segue para áudio.
 * O WhatsApp não oferece "Baixar" em áudios de visualização única; isso continua igual.
 */
internal const val WHATSAPP_AUDIO_SCRIPT = """
(() => {
    if (window.top !== window || window.__instatheftAudio) return;
    const bridge = window.InstatheftAudio;
    if (!bridge) return;
    window.__instatheftAudio = true;
    const MAX_BYTES = 67108864;
    const CHUNK = 393216;
    let counter = 0;
    const base64 = part => new Promise((resolve, reject) => {
        const reader = new FileReader();
        reader.onload = () => resolve(String(reader.result).split(',')[1] || '');
        reader.onerror = () => reject(reader.error);
        reader.readAsDataURL(part);
    });
    document.addEventListener('click', event => {
        const link = event.target instanceof Element ? event.target.closest('a[download]') : null;
        if (!link || !link.href.startsWith('blob:https://web.whatsapp.com/')) return;
        const name = String(link.download || '').slice(0, 200);
        const named = /\.(ogg|oga|opus|mp3|m4a|aac|amr|wav|flac)$/i.test(name);
        const request = fetch(link.href);
        const id = Date.now().toString(36) + (counter++).toString(36);
        (async () => {
            let announced = named;
            try {
                const blob = await (await request).blob();
                if (!named && !blob.type.startsWith('audio/')) return;
                announced = true;
                if (!blob.size || blob.size > MAX_BYTES) throw new Error('size');
                bridge.postMessage('start|' + id + '|' + blob.size + '|' + name);
                for (let offset = 0; offset < blob.size; offset += CHUNK) {
                    bridge.postMessage('chunk|' + id + '|' + await base64(blob.slice(offset, offset + CHUNK)));
                }
                bridge.postMessage('end|' + id);
            } catch (_) {
                if (announced) bridge.postMessage('fail|' + id);
            }
        })();
    }, true);
})();
"""
