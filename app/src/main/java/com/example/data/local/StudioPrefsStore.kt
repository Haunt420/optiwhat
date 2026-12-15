package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.engine.InfSugMode
import com.example.domain.model.OptiHauntParams
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "optihaunt_prefs")

data class DevicePrefs(
    val tileColumnsCompact: Int = 2,
    val tileColumnsExpanded: Int = 4,
    val feedZoomScale: Float = 1.0f,
    val infSugMode: InfSugMode = InfSugMode.KEEP,
    val params: OptiHauntParams = OptiHauntParams(),
    val showPromptPeekAlways: Boolean = false
)

class StudioPrefsStore(private val context: Context) {

    private object Keys {
        val TILE_COLS_COMPACT = intPreferencesKey("tile_cols_compact")
        val TILE_COLS_EXPANDED = intPreferencesKey("tile_cols_expanded")
        val FEED_ZOOM = floatPreferencesKey("feed_zoom")
        val INF_SUG_MODE = stringPreferencesKey("inf_sug_mode")
        val SHOW_PROMPT_PEEK = booleanPreferencesKey("show_prompt_peek")
        val CACHE_TTL_HOURS = intPreferencesKey("cache_ttl_hours")
        val CACHE_MAX_COUNT = intPreferencesKey("cache_max_count")
        val ARCHIVE_PINNED = booleanPreferencesKey("archive_pinned")
        val DEEP_TTL_DAYS = intPreferencesKey("deep_ttl_days")
        val DEEP_MAX_COUNT = intPreferencesKey("deep_max_count")
        val DEEP_SIZE_PCT = intPreferencesKey("deep_size_pct")
        val MIN_PROMPTS_READY = intPreferencesKey("min_prompts_ready")
    }

    val prefsFlow: Flow<DevicePrefs> = context.studioPrefsDataStore.data.map { p ->
        DevicePrefs(
            tileColumnsCompact = p[Keys.TILE_COLS_COMPACT] ?: 2,
            tileColumnsExpanded = p[Keys.TILE_COLS_EXPANDED] ?: 4,
            feedZoomScale = p[Keys.FEED_ZOOM] ?: 1.0f,
            infSugMode = InfSugMode.fromKey(p[Keys.INF_SUG_MODE]),
            showPromptPeekAlways = p[Keys.SHOW_PROMPT_PEEK] ?: false,
            params = OptiHauntParams(
                cacheTtlHours = p[Keys.CACHE_TTL_HOURS] ?: 72,
                cacheMaxCount = p[Keys.CACHE_MAX_COUNT] ?: 500,
                archivePinnedInsteadOfTrim = p[Keys.ARCHIVE_PINNED] ?: true,
                deepArchiveTtlDays = p[Keys.DEEP_TTL_DAYS] ?: 91,
                deepArchiveMaxCount = p[Keys.DEEP_MAX_COUNT] ?: 5000,
                deepArchiveSizePct = p[Keys.DEEP_SIZE_PCT] ?: 50,
                minPromptsReady = p[Keys.MIN_PROMPTS_READY] ?: 6
            )
        )
    }

    suspend fun updateTileColumns(isExpanded: Boolean, delta: Int) {
        context.studioPrefsDataStore.edit { p ->
            if (isExpanded) {
                val cur = p[Keys.TILE_COLS_EXPANDED] ?: 4
                p[Keys.TILE_COLS_EXPANDED] = (cur + delta).coerceIn(2, 7)
            } else {
                val cur = p[Keys.TILE_COLS_COMPACT] ?: 2
                p[Keys.TILE_COLS_COMPACT] = (cur + delta).coerceIn(1, 4)
            }
        }
    }

    suspend fun setInfSugMode(mode: InfSugMode) {
        context.studioPrefsDataStore.edit { it[Keys.INF_SUG_MODE] = mode.key }
    }

    suspend fun setShowPromptPeek(always: Boolean) {
        context.studioPrefsDataStore.edit { it[Keys.SHOW_PROMPT_PEEK] = always }
    }

    suspend fun updateCacheParams(
        cacheTtlHours: Int,
        cacheMaxCount: Int,
        archivePinned: Boolean,
        deepTtlDays: Int,
        deepMaxCount: Int,
        deepSizePct: Int,
        minPromptsReady: Int
    ) {
        context.studioPrefsDataStore.edit { p ->
            p[Keys.CACHE_TTL_HOURS] = cacheTtlHours.coerceIn(1, 720)
            p[Keys.CACHE_MAX_COUNT] = cacheMaxCount.coerceIn(20, 5000)
            p[Keys.ARCHIVE_PINNED] = archivePinned
            p[Keys.DEEP_TTL_DAYS] = deepTtlDays.coerceIn(1, 365)
            p[Keys.DEEP_MAX_COUNT] = deepMaxCount.coerceIn(50, 20000)
            p[Keys.DEEP_SIZE_PCT] = deepSizePct.coerceIn(20, 100)
            p[Keys.MIN_PROMPTS_READY] = minPromptsReady.coerceIn(1, 30)
        }
    }
}
