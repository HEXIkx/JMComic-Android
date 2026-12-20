package com.jmcomic.android.ui.account

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.jmcomic.android.di.AppGraph
import com.jmcomic.android.ui.common.JmTopBar
import com.jmcomic.android.ui.common.userMessage
import kotlinx.coroutines.launch

private enum class AuthMode { Login, Register, Forgot, Tools }

@Composable
fun LoginScreen(nav: NavController) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val settings by AppGraph.settings.state.collectAsState()
    val session by AppGraph.auth.state.collectAsState()
    var mode by remember { mutableStateOf(AuthMode.Login) }

    var username by remember { mutableStateOf(settings.UserId) }
    var password by remember { mutableStateOf(AppGraph.auth.savedPassword()) }
    var email by remember { mutableStateOf("") }
    var password2 by remember { mutableStateOf("") }
    var captcha by remember { mutableStateOf("") }
    var captchaBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var verifyUrl by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    fun toast(text: String) {
        scope.launch { snackbar.showSnackbar(text) }
    }

    suspend fun loadCaptcha() {
        runCatching { AppGraph.auth.captcha() }.getOrNull()?.let { bytes ->
            captchaBitmap = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
        }
    }

    LaunchedEffect(mode) {
        if (mode == AuthMode.Register && captchaBitmap == null) loadCaptcha()
    }

    Scaffold(
        topBar = { JmTopBar("账号", onBack = { nav.popBackStack() }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            val current = session
            if (current != null) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp))
                        .padding(14.dp)
                ) {
                    Text("已登录：${current.name}", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "LV${current.level}  JCoins ${current.coin}  收藏 ${current.favorites}/${current.canFavorites}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Spacer(Modifier.height(12.dp))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    AuthMode.Login to "登录",
                    AuthMode.Register to "注册",
                    AuthMode.Forgot to "找回密码",
                    AuthMode.Tools to "账号工具",
                ).forEach { (value, label) ->
                    FilterChip(selected = mode == value, onClick = { mode = value }, label = { Text(label) })
                }
            }
            Spacer(Modifier.height(12.dp))

            when (mode) {
                AuthMode.Login -> {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("用户名") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("密码") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Checkbox(
                            checked = settings.AutoLogin != 0,
                            onCheckedChange = { AppGraph.settings.update { s -> s.copy(AutoLogin = if (it) 1 else 0) } },
                        )
                        Text("自动登录")
                        Spacer(Modifier.size(12.dp))
                        androidx.compose.material3.Checkbox(
                            checked = settings.SavePassword != 0,
                            onCheckedChange = { AppGraph.settings.update { s -> s.copy(SavePassword = if (it) 1 else 0) } },
                        )
                        Text("保存密码")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Checkbox(
                            checked = settings.AutoSign != 0,
                            onCheckedChange = { AppGraph.settings.update { s -> s.copy(AutoSign = if (it) 1 else 0) } },
                        )
                        Text("自动签到")
                    }
                    Button(
                        enabled = !busy && username.isNotBlank() && password.isNotBlank(),
                        onClick = {
                            scope.launch {
                                busy = true
                                try {
                                    AppGraph.auth.login(username.trim(), password)
                                    toast("登录成功")
                                    nav.popBackStack()
                                } catch (t: Throwable) {
                                    toast("登录失败：${t.userMessage()}")
                                } finally {
                                    busy = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (busy) CircularProgressIndicator(modifier = Modifier.size(18.dp)) else Text("登录")
                    }
                }

                AuthMode.Register -> {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("用户名") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("邮箱") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("密码") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = password2,
                        onValueChange = { password2 = it },
                        label = { Text("确认密码") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val bitmap = captchaBitmap
                        Box(
                            Modifier
                                .size(width = 120.dp, height = 44.dp)
                                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(6.dp))
                                .clickable { scope.launch { loadCaptcha() } },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (bitmap != null) {
                                Image(bitmap = bitmap.asImageBitmap(), contentDescription = "验证码")
                            } else {
                                Text("点击刷新")
                            }
                        }
                        Spacer(Modifier.size(8.dp))
                        OutlinedTextField(
                            value = captcha,
                            onValueChange = { captcha = it },
                            label = { Text("验证码") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        enabled = !busy,
                        onClick = {
                            scope.launch {
                                busy = true
                                try {
                                    val (ok, msg) = AppGraph.auth.register(
                                        username.trim(), email.trim(), password, password2, captcha.trim()
                                    )
                                    if (ok) {
                                        toast(msg.ifBlank { "注册成功，请查收验证邮件" })
                                        mode = AuthMode.Login
                                    } else {
                                        toast("注册失败：${msg.ifBlank { "请检查输入" }}")
                                        loadCaptcha()
                                    }
                                } catch (t: Throwable) {
                                    toast("注册失败：${t.userMessage()}")
                                } finally {
                                    busy = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("注册") }
                }

                AuthMode.Forgot -> {
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("注册邮箱") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        enabled = !busy && email.isNotBlank(),
                        onClick = {
                            scope.launch {
                                busy = true
                                try {
                                    val (ok, msg) = AppGraph.auth.resetPassword(email.trim())
                                    toast(if (ok) msg.ifBlank { "已发送重置邮件" } else "发送失败：$msg")
                                } catch (t: Throwable) {
                                    toast("发送失败：${t.userMessage()}")
                                } finally {
                                    busy = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("发送重置邮件") }
                }

                AuthMode.Tools -> {
                    OutlinedTextField(
                        value = verifyUrl,
                        onValueChange = { verifyUrl = it },
                        label = { Text("邮箱验证链接") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val (ok, msg) = runCatching { AppGraph.auth.verifyMail(verifyUrl.trim()) }
                                    .getOrElse { false to it.userMessage() }
                                toast(if (ok) msg.ifBlank { "验证成功" } else "验证失败：$msg")
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("验证邮箱") }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val (ok, msg) = runCatching {
                                    AppGraph.auth.resendVerifyMail(username.trim(), password)
                                }.getOrElse { false to it.userMessage() }
                                toast(if (ok) msg.ifBlank { "已发送验证邮件" } else "发送失败：$msg")
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("重发验证邮件（使用上方账号密码）") }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            val url = com.jmcomic.android.core.net.JmImageUrls.webUrl(
                                "/", settings, AppGraph.config
                            )
                            runCatching {
                                nav.context.startActivity(
                                    android.content.Intent(
                                        android.content.Intent.ACTION_VIEW,
                                        android.net.Uri.parse(url),
                                    )
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("打开官网") }
                }
            }

            Spacer(Modifier.height(20.dp))
            Text(
                "提示：登录信息保存在本机，密码使用系统密钥库加密。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
