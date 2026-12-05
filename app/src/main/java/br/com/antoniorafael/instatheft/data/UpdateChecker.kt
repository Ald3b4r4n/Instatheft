package br.com.antoniorafael.instatheft.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

/** Versão semântica simples (MAJOR.MINOR.PATCH), tolerante a prefixo "v" e sufixos como "-debug". */
data class SemVer(val major: Int, val minor: Int, val patch: Int) : Comparable<SemVer> {
    override fun compareTo(other: SemVer) = compareValuesBy(this, other, SemVer::major, SemVer::minor, SemVer::patch)
    override fun toString() = "$major.$minor.$patch"

    companion object {
        fun parse(raw: String?): SemVer? {
            val core = raw?.trim()?.removePrefix("v")?.removePrefix("V")?.substringBefore('-')?.substringBefore('+') ?: return null
            val parts = core.split('.').map { it.toIntOrNull() ?: return null }
            if (parts.isEmpty() || parts.size > 3) return null
            return SemVer(parts[0], parts.getOrElse(1) { 0 }, parts.getOrElse(2) { 0 })
        }
    }
}

data class ReleaseInfo(
    val version: SemVer,
    val tag: String,
    val pageUrl: String,
    val apkUrl: String?,
    val notes: String?,
    /** Arquivo `.sha256` publicado junto com o APK (formato "hash  nome"). */
    val sha256Url: String? = null,
    val apkSize: Long = 0,
)

/** Consulta a última release pública no GitHub para avisar sobre novas versões. */
class UpdateChecker(
    private val client: OkHttpClient,
    private val repo: String,
    /** Arquiteturas do aparelho, da preferida para a menos preferida (Build.SUPPORTED_ABIS). */
    private val abis: List<String> = android.os.Build.SUPPORTED_ABIS.toList(),
) {

    @Serializable
    private data class GhAsset(val name: String, @SerialName("browser_download_url") val url: String, val size: Long = 0)

    @Serializable
    private data class GhRelease(
        @SerialName("tag_name") val tag: String,
        @SerialName("html_url") val htmlUrl: String,
        val body: String? = null,
        val draft: Boolean = false,
        val prerelease: Boolean = false,
        val assets: List<GhAsset> = emptyList(),
    )

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun latest(): ReleaseInfo? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://api.github.com/repos/$repo/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Instatheft-Android")
            .build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) return@withContext null
            val release = json.decodeFromString<GhRelease>(res.body?.string().orEmpty())
            val version = SemVer.parse(release.tag) ?: return@withContext null
            val apkName = pickApk(release.assets.map { it.name }, abis)
            val apk = release.assets.firstOrNull { it.name == apkName }
            ReleaseInfo(
                version = version,
                tag = release.tag,
                pageUrl = release.htmlUrl,
                apkUrl = apk?.url,
                notes = release.body,
                sha256Url = apk?.let { a -> release.assets.firstOrNull { it.name.equals("${a.name}.sha256", ignoreCase = true) }?.url },
                apkSize = apk?.size ?: 0,
            )
        }
    }

    companion object {
        /**
         * Escolhe o APK da release para este aparelho: primeiro o da arquitetura dele
         * (`Instatheft-vX.Y.Z-arm64-v8a.apk`), depois o universal (`Instatheft-vX.Y.Z.apk`).
         * APKs de outra arquitetura nunca são escolhidos, porque não instalariam.
         */
        internal fun pickApk(names: List<String>, abis: List<String>): String? {
            val apks = names.filter { it.endsWith(".apk", ignoreCase = true) }
            abis.forEach { abi -> apks.firstOrNull { it.endsWith("-$abi.apk", ignoreCase = true) }?.let { return it } }
            return apks.firstOrNull { name -> KNOWN_ABIS.none { name.endsWith("-$it.apk", ignoreCase = true) } }
        }

        private val KNOWN_ABIS = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
    }
}
