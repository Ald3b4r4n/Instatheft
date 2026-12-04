package br.com.antoniorafael.instatheft.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val Context.dataStore by preferencesDataStore(name = "instatheft")

enum class ThemeMode { SYSTEM, LIGHT, DARK }

@Serializable
data class HistoryEntry(
    val shortcode: String,
    val ownerUsername: String? = null,
    val caption: String? = null,
    val thumbnailUrl: String? = null,
    val itemCount: Int = 1,
    val hasVideo: Boolean = false,
    val savedAt: Long,
    val isProfile: Boolean = false,
    /** Link do post quando não é do Instagram (ex.: TikTok). */
    val link: String? = null,
)

/** Histórico de buscas e preferências, persistidos localmente (nada sai do aparelho). */
class AppPreferences(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }
    private val historyKey = stringPreferencesKey("history_json")
    private val themeKey = stringPreferencesKey("theme_mode")
    private val igUsernameKey = stringPreferencesKey("ig_username")

    /** Nome de usuário da conta conectada (só para exibição). */
    val instagramUsername: Flow<String?> = context.dataStore.data.map { it[igUsernameKey] }

    suspend fun setInstagramUsername(username: String?) {
        context.dataStore.edit { if (username == null) it.remove(igUsernameKey) else it[igUsernameKey] = username }
    }

    val history: Flow<List<HistoryEntry>> = context.dataStore.data.map { prefs ->
        prefs[historyKey]?.let { runCatching { json.decodeFromString<List<HistoryEntry>>(it) }.getOrNull() }.orEmpty()
    }

    val themeMode: Flow<ThemeMode> = context.dataStore.data.map { prefs ->
        prefs[themeKey]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM
    }

    suspend fun addToHistory(post: InstagramPost) {
        val entry = HistoryEntry(
            shortcode = post.shortcode,
            ownerUsername = post.ownerUsername,
            caption = post.caption?.take(200),
            thumbnailUrl = post.items.firstOrNull()?.thumbnailUrl,
            itemCount = post.items.size,
            hasVideo = post.items.any { it.isVideo },
            savedAt = System.currentTimeMillis(),
            isProfile = post.isProfile,
            link = post.sourceUrl,
        )
        context.dataStore.edit { prefs ->
            val current = prefs[historyKey]?.let { runCatching { json.decodeFromString<List<HistoryEntry>>(it) }.getOrNull() }.orEmpty()
            val updated = (listOf(entry) + current.filterNot { it.shortcode == entry.shortcode }).take(MAX_HISTORY)
            prefs[historyKey] = json.encodeToString(updated)
        }
    }

    suspend fun removeFromHistory(shortcode: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[historyKey]?.let { runCatching { json.decodeFromString<List<HistoryEntry>>(it) }.getOrNull() }.orEmpty()
            prefs[historyKey] = json.encodeToString(current.filterNot { it.shortcode == shortcode })
        }
    }

    suspend fun clearHistory() {
        context.dataStore.edit { it.remove(historyKey) }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[themeKey] = mode.name }
    }

    private companion object {
        const val MAX_HISTORY = 100
    }
}
