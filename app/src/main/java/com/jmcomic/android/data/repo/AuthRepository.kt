package com.jmcomic.android.data.repo

import android.content.Context
import com.jmcomic.android.core.model.DailyInfo
import com.jmcomic.android.core.model.UserInfo
import com.jmcomic.android.core.model.UserProfile
import com.jmcomic.android.core.net.BaseUrl
import com.jmcomic.android.core.net.JmApiClient
import com.jmcomic.android.core.net.JmApiSpec
import com.jmcomic.android.core.net.JmMethod
import com.jmcomic.android.core.net.SessionStore
import com.jmcomic.android.core.net.StoredSession
import com.jmcomic.android.core.parse.JmParser
import com.jmcomic.android.core.protocol.JmException
import com.jmcomic.android.core.protocol.apiLang
import com.jmcomic.android.core.storage.KeystoreSecret
import com.jmcomic.android.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** 登录、注册、找回密码、邮箱验证、签到；并负责会话失效恢复与自动登录/自动签到。 */
class AuthRepository(
    private val api: JmApiClient,
    private val settings: SettingsRepository,
    private val session: SessionStore,
    private val keystore: KeystoreSecret,
    private val context: Context,
    private val scope: CoroutineScope,
) {
    val state = session.state
    /** 自动恢复失败时向 UI 发出的提示消息。 */
    val events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    private val recoveryMutex = Mutex()
    private val autoSignMutex = Mutex()
    @Volatile
    private var lastValidatedAt = 0L

    fun isLoggedIn(): Boolean = session.isLoggedIn

    fun currentUser(): StoredSession? = session.current()

    fun savedPassword(): String = session.loadPassword()

    suspend fun login(username: String, password: String): UserInfo {
        val result = api.execute(
            JmApiSpec(
                path = "/login",
                params = mapOf("username" to username, "password" to password),
                method = JmMethod.POST,
                withAuth = false,
            )
        )
        val data = result.data
        (data as? kotlinx.serialization.json.JsonObject)
            ?.let { it["s"] as? kotlinx.serialization.json.JsonPrimitive }
            ?.content
            ?.takeIf { it.isNotBlank() }
            ?.let { api.saveCookieForApi("AVS", it) }
        val user = JmParser.parseUser(data)
        if (user.token.isBlank() || user.uid.isBlank()) {
            throw JmException.Parse("登录响应缺少 token")
        }
        session.save(user.toStoredSession())
        val s = settings.current()
        // 自动登录也需要密码可用；开启自动登录但未单独勾“保存密码”时同样加密保存。
        val keepPassword = s.SavePassword != 0 || s.AutoLogin != 0
        val encryptedPassword = if (keepPassword) keystore.encrypt(password) ?: "" else ""
        settings.update {
            it.copy(UserId = username, Password = encryptedPassword)
        }
        session.savePassword(if (keepPassword) password else "")
        if (settings.current().AutoSign != 0) {
            scope.launch { runCatching { autoSignIfNeeded() } }
        }
        return user
    }

    /** 旧会话没有 AVS Cookie 时，用已保存的密码静默重登一次补齐（金币商店等接口需要）。 */
    suspend fun ensureAvsCookie() {
        val current = session.current() ?: return
        if (api.hasCookie("AVS")) return
        val password = session.loadPassword()
        if (password.isBlank()) return
        runCatching { login(current.name, password) }
    }

    /** 启动时自动登录：有 token 直接可用；有账号密码且开启自动登录则重新登录。 */
    suspend fun autoLogin(): Boolean {
        if (session.isLoggedIn) return true
        val s = settings.current()
        if (s.AutoLogin == 0 || s.UserId.isBlank()) return false
        val password = session.loadPassword()
        if (password.isBlank()) return false
        return runCatching { login(s.UserId, password); true }.getOrDefault(false)
    }

    /**
     * 应用启动：无会话且开启自动登录就登录；有旧会话则向服务端校验 token，
     * 过期时由 [handleAuthRequired] 静默重登或清掉本地失效登录态。
     */
    suspend fun initSession() {
        runCatching { settings.awaitReady() }
        if (!session.isLoggedIn) {
            autoLogin()
            return
        }
        lastValidatedAt = System.currentTimeMillis()
        runCatching { checkSessionAlive() }
    }

    /** 用对失效 token 明确返回 401 的接口校验登录态。 */
    private suspend fun checkSessionAlive() {
        // /useredit、/daily、/notifications 在 token 失效时仍返回 200 空数据，不能用来判断登录态；
        // /tags_favorite 对失效 token 明确返回 HTTP 401 + 請先登入會員，可稳定触发恢复/清理。
        api.execute(JmApiSpec("/tags_favorite"))
    }

    /** 从后台回到前台时校正会话（默认 15 分钟节流；force 供进入“我的”页时立即校验）。 */
    suspend fun validateSession(force: Boolean = false) {
        runCatching { settings.awaitReady() }
        if (!session.isLoggedIn) {
            if (settings.current().AutoLogin != 0) autoLogin()
            return
        }
        val now = System.currentTimeMillis()
        if (!force && now - lastValidatedAt < VALIDATE_INTERVAL_MS) return
        lastValidatedAt = now
        runCatching { checkSessionAlive() }
        // 跨天常驻/后台恢复时也触发一次自动签到（当天已处理会直接返回）。
        runCatching { autoSignIfNeeded() }
    }

    /**
     * JmApiClient 收到“请先登录”时回调：
     * 1. 若已由其它并发请求完成静默重登（token 已变化），直接返回 true；
     * 2. 开启自动登录且保存了密码时，静默重新登录并让原请求重试；
     * 3. 否则清理失效的本地会话（保留账号/密码供预填，网络错误时保留自动登录配置），
     *    并通过 [events] 通知界面刷新为未登录状态。
     */
    suspend fun handleAuthRequired(failedToken: String): Boolean {
        if (session.token.isNotBlank() && session.token != failedToken) return true
        return recoveryMutex.withLock {
            if (session.token.isNotBlank() && session.token != failedToken) return@withLock true
            if (!session.isLoggedIn) return@withLock false
            val s = settings.current()
            val password = session.loadPassword()
            if (s.AutoLogin != 0 && s.UserId.isNotBlank() && password.isNotBlank()) {
                val result = runCatching { login(s.UserId, password) }
                if (result.isSuccess) return@withLock true
                val error = result.exceptionOrNull()
                val transientNetwork = error is JmException.Network || error is JmException.Timeout ||
                    error is JmException.Dns || error is JmException.Proxy || error is JmException.Tls
                if (transientNetwork) {
                    // 网络原因导致静默重登失败：保留加密密码与自动登录开关，下次启动/联网后再试。
                    session.clearSessionOnly()
                    events.tryEmit("登录状态已失效，请检查网络或重新登录")
                } else {
                    session.clear()
                    settings.update { it.copy(AutoLogin = 0) }
                    events.tryEmit("账号登录已失效，请重新登录")
                }
            } else {
                val autoConfigured = s.AutoLogin != 0
                session.clearSessionOnly()
                if (autoConfigured && password.isBlank()) settings.update { it.copy(AutoLogin = 0) }
                events.tryEmit("登录状态已失效，请重新登录")
            }
            false
        }
    }

    /**
     * 自动签到（设置项 AutoSign，默认开启）：每天最多一次，当天已签到则只记录日期；
     * 登录成功、自动重登成功和应用启动后都会调用，失败不记日期以便下次重试。
     */
    suspend fun autoSignIfNeeded(): Boolean = autoSignMutex.withLock {
        runCatching { settings.awaitReady() }
        if (settings.current().AutoSign == 0 || !session.isLoggedIn) return@withLock false
        val prefs = context.getSharedPreferences("auto_sign", Context.MODE_PRIVATE)
        val cal = java.util.Calendar.getInstance()
        val today = "${cal.get(java.util.Calendar.YEAR)}-${cal.get(java.util.Calendar.DAY_OF_YEAR)}"
        if (prefs.getString("last_date", "") == today) return@withLock false
        val info = daily()
        if (info.signedToday) {
            prefs.edit().putString("last_date", today).apply()
            return@withLock false
        }
        sign()
        prefs.edit().putString("last_date", today).apply()
        events.tryEmit("已自动签到")
        true
    }

    /** 服务端登出（失败也继续清本地）。 */
    suspend fun serverLogout() {
        runCatching { api.data(JmApiSpec("/logout", method = JmMethod.POST)) }
        logout()
    }

    fun logout() {
        session.clear()
        settings.update { it.copy(UserId = "", Password = "", AutoLogin = 0) }
    }

    suspend fun profile(): UserProfile {
        val uid = session.current()?.uid ?: throw JmException.AuthRequired()
        return JmParser.parseUserProfile(api.data(JmApiSpec("/useredit/$uid")))
    }

    suspend fun editProfile(params: Map<String, String>): UserProfile {
        val uid = session.current()?.uid ?: throw JmException.AuthRequired()
        return JmParser.parseUserProfile(
            api.data(JmApiSpec("/useredit/$uid", params, method = JmMethod.POST))
        )
    }

    suspend fun daily(): DailyInfo {
        val uid = session.current()?.uid ?: throw JmException.AuthRequired()
        val data = api.data(JmApiSpec("/daily", mapOf("user_id" to uid)))
        return JmParser.parseDaily(data)
    }

    /** 签到；day 非空表示补签（当月日期）。 */
    suspend fun sign(day: Int? = null): Pair<Boolean, String> {
        val uid = session.current()?.uid ?: throw JmException.AuthRequired()
        val daily = daily()
        val params = mutableMapOf(
            "user_id" to uid,
            "daily_id" to daily.dailyId,
        )
        if (day != null) params["date"] = day.toString()
        val msg = api.message(JmApiSpec("/daily_chk", params, JmMethod.POST))
        return true to msg
    }

    suspend fun captcha(): ByteArray = api.fetchWebBinary("/captcha")

    suspend fun register(
        username: String,
        email: String,
        password: String,
        passwordConfirm: String,
        captcha: String,
        gender: String = "Male",
    ): Pair<Boolean, String> {
        val html = api.rawText(
            JmApiSpec(
                path = "/signup",
                params = mapOf(
                    "username" to username,
                    "password" to password,
                    "email" to email,
                    "verification" to captcha,
                    "password_confirm" to passwordConfirm,
                    "gender" to gender,
                    "age" to "on",
                    "terms" to "on",
                    "submit_signup" to "",
                ),
                method = JmMethod.POST,
                web = true,
            )
        )
        return JmParser.parseWebMessage(html)
    }

    suspend fun resendVerifyMail(username: String, password: String): Pair<Boolean, String> {
        val html = api.rawText(
            JmApiSpec(
                path = "/confirm",
                params = mapOf(
                    "username" to username,
                    "password" to password,
                    "submit_confirm" to "發送EMAIL",
                ),
                method = JmMethod.POST,
                web = true,
            )
        )
        return JmParser.parseWebMessage(html)
    }

    suspend fun resetPassword(email: String): Pair<Boolean, String> {
        val html = api.rawText(
            JmApiSpec(
                path = "/lost",
                params = mapOf("email" to email, "submit_lost" to "恢復密碼"),
                method = JmMethod.POST,
                web = true,
            )
        )
        return JmParser.parseWebMessage(html)
    }

    suspend fun verifyMail(url: String): Pair<Boolean, String> {
        if (url.isBlank()) return false to ""
        val html = api.rawText(
            JmApiSpec(
                path = url.trim(),
                web = true,
                candidateOverride = listOf(BaseUrl("", "direct")),
            )
        )
        return JmParser.parseWebMessage(html)
    }

    companion object {
        private const val VALIDATE_INTERVAL_MS = 15L * 60 * 1000
    }

    private fun UserInfo.toStoredSession(): StoredSession = StoredSession(
        uid = uid,
        name = name,
        level = level,
        levelName = levelName,
        coin = coin,
        gender = gender,
        favorites = favorites,
        canFavorites = canFavorites,
        exp = exp,
        nextExp = nextExp,
        token = token,
        photo = photo,
        savedAt = System.currentTimeMillis(),
    )
}
