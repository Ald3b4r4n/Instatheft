package br.com.antoniorafael.instatheft.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import br.com.antoniorafael.instatheft.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

/**
 * Atualização pelo próprio app: baixa o APK da release do GitHub, confere o SHA-256 publicado,
 * o pacote, a versão e a assinatura, e abre o instalador do Android.
 *
 * O Android sempre pede a confirmação do usuário; instalação silenciosa não existe
 * para apps fora da Play Store.
 */
class UpdateInstaller(private val context: Context, private val client: OkHttpClient) {

    class UpdateException(val reason: Reason, cause: Throwable? = null) : Exception(reason.name, cause)

    enum class Reason { NETWORK, CHECKSUM, WRONG_PACKAGE, NOT_NEWER, SIGNATURE, NO_APK }

    private val dir get() = File(context.cacheDir, "updates").apply { mkdirs() }

    /** Permissão "Instalar apps desconhecidos" concedida ao Instatheft? */
    fun canInstall(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    /** Abre a tela do sistema para permitir que o Instatheft instale apps. */
    fun openInstallPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    /** Remove APKs de atualizações antigas (ou já instaladas). */
    fun cleanup() {
        runCatching { dir.listFiles()?.forEach { it.delete() } }
    }

    /**
     * Baixa e valida o APK. [onProgress] recebe 0..1 (ou null quando o tamanho é desconhecido).
     * Reaproveita um download anterior íntegro da mesma versão.
     */
    suspend fun download(release: ReleaseInfo, onProgress: (Float?) -> Unit): File = withContext(Dispatchers.IO) {
        val apkUrl = release.apkUrl ?: throw UpdateException(Reason.NO_APK)
        val target = File(dir, "Instatheft-v${release.version}.apk")
        val expectedSha = release.sha256Url?.let { url ->
            runCatching { parseSha256(get(url).use { it.readBytes().toString(Charsets.UTF_8) }) }.getOrNull()
        }

        if (target.exists() && expectedSha != null && sha256Hex(target) == expectedSha) {
            onProgress(1f)
        } else {
            dir.listFiles()?.forEach { if (it != target) it.delete() }
            val part = File(target.path + ".part")
            try {
                val request = Request.Builder().url(apkUrl).header("User-Agent", USER_AGENT).build()
                client.newCall(request).execute().use { res ->
                    if (!res.isSuccessful) throw UpdateException(Reason.NETWORK)
                    val body = res.body ?: throw UpdateException(Reason.NETWORK)
                    val total = body.contentLength().takeIf { it > 0 } ?: release.apkSize.takeIf { it > 0 }
                    if ((total ?: 0) > MAX_BYTES) throw UpdateException(Reason.NETWORK)
                    body.byteStream().use { input ->
                        part.outputStream().use { out ->
                            val buf = ByteArray(64 * 1024)
                            var done = 0L
                            var lastReport = 0L
                            while (true) {
                                ensureActive()
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                done += n
                                if (done > MAX_BYTES) throw UpdateException(Reason.NETWORK)
                                if (done - lastReport > 64 * 1024) {
                                    lastReport = done
                                    onProgress(total?.let { (done.toFloat() / it).coerceIn(0f, 1f) })
                                }
                            }
                        }
                    }
                }
            } catch (e: UpdateException) {
                part.delete()
                throw e
            } catch (t: Throwable) {
                part.delete()
                if (t is kotlinx.coroutines.CancellationException) throw t
                throw UpdateException(Reason.NETWORK, t)
            }
            if (expectedSha != null && sha256Hex(part) != expectedSha) {
                part.delete()
                throw UpdateException(Reason.CHECKSUM)
            }
            target.delete()
            if (!part.renameTo(target)) {
                part.copyTo(target, overwrite = true)
                part.delete()
            }
            onProgress(1f)
        }

        verifyPackage(target)
        target
    }

    /** Confere se o APK é do Instatheft, mais novo que o instalado e assinado com a mesma chave. */
    private fun verifyPackage(apk: File) {
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES
        else PackageManager.GET_SIGNATURES
        val archive = pm.getPackageArchiveInfo(apk.path, flags)
            ?: run { apk.delete(); throw UpdateException(Reason.WRONG_PACKAGE) }
        if (archive.packageName != context.packageName) {
            apk.delete()
            throw UpdateException(Reason.WRONG_PACKAGE)
        }
        if (versionCode(archive) <= BuildConfig.VERSION_CODE.toLong()) throw UpdateException(Reason.NOT_NEWER)

        val installed = pm.getPackageInfo(context.packageName, flags)
        val a = signatures(archive)
        val b = signatures(installed)
        // Se o sistema não informar a assinatura do arquivo, o próprio instalador fará a checagem.
        if (a.isNotEmpty() && b.isNotEmpty() && a != b) {
            apk.delete()
            throw UpdateException(Reason.SIGNATURE)
        }
    }

    /** Abre o instalador do Android com o APK baixado. */
    fun install(apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    private fun get(url: String): InputStream {
        val res = client.newCall(Request.Builder().url(url).header("User-Agent", USER_AGENT).build()).execute()
        if (!res.isSuccessful) {
            res.close()
            throw UpdateException(Reason.NETWORK)
        }
        return res.body?.byteStream() ?: run { res.close(); throw UpdateException(Reason.NETWORK) }
    }

    companion object {
        private const val MAX_BYTES = 100L * 1024 * 1024
        private const val USER_AGENT = "Instatheft-Android"

        /** Lê o hash do arquivo .sha256 no formato "hash  nome-do-arquivo". */
        fun parseSha256(text: String): String? =
            text.trim().split(Regex("\\s+")).firstOrNull()?.lowercase()?.takeIf { it.matches(Regex("[0-9a-f]{64}")) }

        fun sha256Hex(file: File): String = file.inputStream().use { sha256Hex(it) }

        fun sha256Hex(bytes: ByteArray): String = sha256Hex(bytes.inputStream())

        private fun sha256Hex(input: InputStream): String {
            val md = MessageDigest.getInstance("SHA-256")
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        }

        @Suppress("DEPRECATION")
        private fun versionCode(info: PackageInfo): Long =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()

        @Suppress("DEPRECATION")
        private fun signatures(info: PackageInfo): Set<String> {
            val sigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.signingInfo?.let { if (it.hasMultipleSigners()) it.apkContentsSigners else it.signingCertificateHistory }
            } else {
                info.signatures
            }
            return sigs.orEmpty().map { sha256Hex(it.toByteArray()) }.toSet()
        }
    }
}
