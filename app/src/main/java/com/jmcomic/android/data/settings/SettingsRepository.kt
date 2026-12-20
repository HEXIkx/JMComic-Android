package com.jmcomic.android.data.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.jmcomic.android.util.LocaleUtil
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.settingsDataStore by preferencesDataStore(name = "jm_settings")

/**
 * 设置存储。内存里保存一份 [AppSettings] 快照，UI/网络/下载读取快照而不是
 * 每次读 DataStore，避免高频读取带来的主线程 IO。
 */
class SettingsRepository(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    private val store = context.settingsDataStore
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    private val _state = MutableStateFlow(AppSettings())
    val state: StateFlow<AppSettings> = _state.asStateFlow()

    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    private val writeMutex = Mutex()
    private var loaded = false

    /** 启动时调用；失败时使用默认值继续运行，保证应用可用。 */
    fun start() {
        scope.launch {
            try {
                store.data
                    .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
                    .first()
                    .let { prefs ->
                        prefs[KEY]?.let { raw ->
                            runCatching { json.decodeFromString(AppSettings.serializer(), raw) }
                                .getOrNull()
                                ?.let { _state.value = it }
                        }
                    }
            } finally {
                loaded = true
                LocaleUtil.remember(context, _state.value.Language)
                _ready.value = true
            }
        }
    }

    suspend fun awaitReady(): AppSettings {
        if (!_ready.value) {
            // 不阻塞主线程：用一个短轮询等待首读完成（DataStore 首读通常 < 50ms）。
            repeat(200) {
                if (_ready.value) return _state.value
                kotlinx.coroutines.delay(10)
            }
        }
        return _state.value
    }

    fun current(): AppSettings = _state.value

    fun update(transform: (AppSettings) -> AppSettings) {
        val old = _state.value
        val new = transform(old)
        if (new == old) return
        _state.value = new
        if (old.Language != new.Language) LocaleUtil.remember(context, new.Language)
        persist(new)
    }

    fun updateAndPersist(transform: (AppSettings) -> AppSettings) {
        update(transform)
    }

    private fun persist(value: AppSettings) {
        scope.launch {
            writeMutex.withLock {
                runCatching {
                    val raw = json.encodeToString(AppSettings.serializer(), value)
                    store.edit { it[KEY] = raw }
                }
            }
        }
    }

    /** 备份/恢复用：把当前设置序列化为 JSON 字符串。 */
    fun exportJson(): String = json.encodeToString(AppSettings.serializer(), _state.value)

    /** 恢复设置；返回是否成功。会立即覆盖内存快照并持久化。 */
    fun importJson(raw: String): Boolean {
        val parsed = runCatching { json.decodeFromString(AppSettings.serializer(), raw) }.getOrNull()
            ?: return false
        _state.value = parsed
        persist(parsed)
        return true
    }

    companion object {
        private val KEY = stringPreferencesKey("settings_v1")
        const val SCHEMA_VERSION = 1
    }
}
