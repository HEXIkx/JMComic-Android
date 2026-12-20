package com.jmcomic.android.core.net

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** 登录会话。token 加密后落盘；内存态供网络层读取。 */
@Serializable
data class StoredSession(
    val uid: String = "",
    val name: String = "",
    val level: String = "",
    val levelName: String = "",
    val coin: Int = 0,
    val gender: String = "",
    val favorites: Int = 0,
    val canFavorites: Int = 0,
    val exp: Int = 0,
    val nextExp: Int = 0,
    val token: String = "",
    val photo: String = "",
    val savedAt: Long = 0,
)

class SessionStore(
    context: android.content.Context,
    private val keystore: com.jmcomic.android.core.storage.KeystoreSecret,
    private val passwordStoreKey: String = "jm_password",
) {
    private val file = File(context.filesDir, "session.json")
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var session: StoredSession? = null

    private val _state = MutableStateFlow<StoredSession?>(null)
    val state: StateFlow<StoredSession?> = _state.asStateFlow()

    val token: String get() = session?.token ?: ""
    val isLoggedIn: Boolean get() = !token.isBlank()

    fun load() {
        if (!file.isFile) return
        session = runCatching {
            json.decodeFromString<StoredSession>(file.readText()).takeIf { it.token.isNotBlank() }
        }.getOrNull()
        _state.value = session
    }

    fun current(): StoredSession? = session

    fun save(newSession: StoredSession) {
        session = newSession
        _state.value = newSession
        runCatching { file.writeText(json.encodeToString(newSession)) }
    }

    fun updateCoinOrInfo(newSession: StoredSession) = save(newSession)

    /** 仅清除失效的登录令牌，保留加密保存的账号密码供自动重登/预填使用。 */
    fun clearSessionOnly() {
        session = null
        _state.value = null
        runCatching { file.delete() }
    }

    fun clear() {
        clearSessionOnly()
        keystore.remove(passwordStoreKey)
    }

    fun savePassword(password: String) {
        if (password.isBlank()) keystore.remove(passwordStoreKey) else keystore.put(passwordStoreKey, password)
    }

    fun loadPassword(): String = keystore.get(passwordStoreKey) ?: ""
}
