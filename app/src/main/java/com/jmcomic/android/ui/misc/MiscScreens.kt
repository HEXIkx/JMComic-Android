package com.jmcomic.android.ui.misc

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.jmcomic.android.di.AppGraph
import com.jmcomic.android.ui.account.SignInDialog
import com.jmcomic.android.ui.common.JmTopBar
import com.jmcomic.android.ui.common.userMessage
import com.jmcomic.android.ui.navigation.Routes
import kotlinx.coroutines.launch

private fun openUrl(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}

@Composable
fun HelpScreen(nav: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var checking by remember { mutableStateOf(false) }
    var update by remember { mutableStateOf<com.jmcomic.android.data.repo.AppUpdateInfo?>(null) }
    var configVersion by remember { mutableStateOf(AppGraph.update.remoteConfigVersion().toString()) }

    Scaffold(
        topBar = { JmTopBar("帮助", onBack = { nav.popBackStack() }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Text("JMComic ${AppGraph.update.currentVersion()}", style = MaterialTheme.typography.titleLarge)
            Text(
                "基于 JMComic-qt（PySide6）移植的原生 Android 客户端，仅供技术研究使用。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            Button(
                enabled = !checking,
                onClick = {
                    scope.launch {
                        checking = true
                        try {
                            update = AppGraph.update.checkAppUpdate()
                            if (update == null) snackbar.showSnackbar("已是最新版本")
                        } catch (t: Throwable) {
                            snackbar.showSnackbar("检查更新失败：${t.userMessage()}")
                        } finally {
                            checking = false
                        }
                    }
                },
            ) { Text(if (checking) "检查中…" else "检查更新") }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = {
                scope.launch {
                    val ok = runCatching { AppGraph.update.updateRemoteConfig() }.getOrDefault(false)
                    configVersion = AppGraph.update.remoteConfigVersion().toString()
                    snackbar.showSnackbar(if (ok) "已更新远端配置" else "已是最新配置或更新失败")
                }
            }) { Text("更新域名/分流配置（当前版本 $configVersion）") }
            Spacer(Modifier.height(12.dp))
            HorizontalDivider()
            Text("更多", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(vertical = 8.dp))
            TextButton(onClick = { nav.navigate(Routes.LOGS) }) { Text("日志") }
            TextButton(onClick = { nav.navigate(Routes.ABOUT) }) { Text("关于与许可") }
            TextButton(onClick = { openUrl(context, "https://github.com/tonquer/JMComic-qt") }) { Text("项目主页（GitHub）") }
            TextButton(onClick = { openUrl(context, "https://github.com/tonquer/JMComic-qt/issues") }) { Text("反馈问题") }
        }
    }

    update?.let { info ->
        AlertDialog(
            onDismissRequest = { update = null },
            title = { Text("发现新版本 ${info.newVersion}") },
            text = {
                Column(Modifier.height(300.dp).verticalScroll(rememberScrollState())) {
                    Text(info.changelog.ifBlank { "请前往发布页查看更新内容。" })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    openUrl(context, info.downloadUrl)
                    update = null
                }) { Text("打开发布页") }
            },
            dismissButton = { TextButton(onClick = { update = null }) { Text("关闭") } },
        )
    }
}

@Composable
fun AboutScreen(nav: NavController) {
    val context = LocalContext.current
    Scaffold(topBar = { JmTopBar("关于", onBack = { nav.popBackStack() }) }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Text("JMComic（Android）", style = MaterialTheme.typography.titleLarge)
            Text("版本 ${AppGraph.update.currentVersion()}")
            Spacer(Modifier.height(12.dp))
            Text(
                "本项目是 JMComic-qt 的 Android 原生移植版本，使用 Kotlin + Jetpack Compose 重写。\n" +
                    "原始项目：tonquer/JMComic-qt（LGPL-3.0）。\n" +
                    "本应用仅供技术研究与学习，请勿用于商业用途；内容版权归原作者及平台所有。",
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(12.dp))
            Text("已移除桌面端依赖 Vulkan/ncnn 的图片超分功能。", style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(12.dp))
            TextButton(onClick = { openUrl(context, "https://www.gnu.org/licenses/lgpl-3.0.txt") }) {
                Text("查看 LGPL-3.0 许可")
            }
        }
    }
}

@Composable
fun BackupScreen(nav: NavController) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var busy by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                busy = true
                val ok = AppGraph.backup.export(uri)
                busy = false
                snackbar.showSnackbar(if (ok) "备份已导出（含账号设置，请妥善保管）" else "导出失败")
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                busy = true
                val result = AppGraph.backup.import(uri)
                busy = false
                snackbar.showSnackbar(result.message)
            }
        }
    }
    val iniLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = com.jmcomic.android.util.ConfigIniImporter.import(
                    nav.context, uri
                )
                snackbar.showSnackbar(
                    if (result.success) "已从桌面版配置导入 ${result.count} 项" else "导入失败：${result.message}"
                )
            }
        }
    }

    Scaffold(
        topBar = { JmTopBar("配置备份", onBack = { nav.popBackStack() }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            Text(
                "导出内容：设置、收藏、历史、下载清单、本地漫画索引、网络存储配置、搜索历史。" +
                    "不包含漫画文件本身。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            Button(enabled = !busy, onClick = {
                exportLauncher.launch(AppGraph.backup.defaultFileName())
            }) { Text("导出备份") }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(enabled = !busy, onClick = {
                importLauncher.launch(arrayOf("application/zip", "*/*"))
            }) { Text("从备份恢复") }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(enabled = !busy, onClick = {
                iniLauncher.launch(arrayOf("*/*"))
            }) { Text("导入桌面版 config.ini") }
            Spacer(Modifier.height(16.dp))
            Text(
                "提示：备份中的密码为设备密钥加密值，恢复后需要重新登录；导入会覆盖当前记录。",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
fun ForbidWordsScreen(nav: NavController) {
    val settings by AppGraph.settings.state.collectAsState()
    var text by remember { mutableStateOf("") }
    Scaffold(topBar = { JmTopBar("屏蔽词", onBack = { nav.popBackStack() }) }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Text(
                "命中屏蔽词的漫画会在列表中隐藏（类型由下面开关决定）。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("添加屏蔽词") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Button(enabled = text.isNotBlank(), onClick = {
                    AppGraph.settings.update { it.copy(ForbidWords = (it.ForbidWords + text.trim()).distinct()) }
                    text = ""
                }) { Text("添加") }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = settings.IsForbidCategory != 0,
                    onClick = {
                        AppGraph.settings.update { s ->
                            s.copy(IsForbidCategory = if (s.IsForbidCategory != 0) 0 else 1)
                        }
                    },
                    label = { Text("按分类") },
                )
                FilterChip(
                    selected = settings.IsForbidTag != 0,
                    onClick = {
                        AppGraph.settings.update { s ->
                            s.copy(IsForbidTag = if (s.IsForbidTag != 0) 0 else 1)
                        }
                    },
                    label = { Text("按标签") },
                )
                FilterChip(
                    selected = settings.IsForbidTitle != 0,
                    onClick = {
                        AppGraph.settings.update { s ->
                            s.copy(IsForbidTitle = if (s.IsForbidTitle != 0) 0 else 1)
                        }
                    },
                    label = { Text("按标题") },
                )
            }
            Spacer(Modifier.height(8.dp))
            settings.ForbidWords.forEach { word ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(word, modifier = Modifier.weight(1f))
                    TextButton(onClick = {
                        AppGraph.settings.update { it.copy(ForbidWords = it.ForbidWords - word) }
                    }) { Text("删除") }
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
fun ProxyScreen(nav: NavController) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val settings by AppGraph.settings.state.collectAsState()
    var testing by remember { mutableStateOf(false) }
    var ipBusy by remember { mutableStateOf(false) }
    var ipProgress by remember { mutableStateOf("") }
    var apiProbes by remember { mutableStateOf<List<com.jmcomic.android.core.net.IpShunt.Probe>>(emptyList()) }
    var imgProbes by remember { mutableStateOf<List<com.jmcomic.android.core.net.IpShunt.Probe>>(emptyList()) }
    var ipDialog by remember { mutableStateOf(false) }
    val ipStatus = com.jmcomic.android.core.net.IpShunt.statusOf(settings)

    Scaffold(
        topBar = { JmTopBar("分流与代理", onBack = { nav.popBackStack() }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Text("API 分流", style = MaterialTheme.typography.titleSmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (1..7).forEach { index ->
                    FilterChip(
                        selected = settings.ProxySelectIndex == index,
                        onClick = {
                            AppGraph.settings.update { it.copy(ProxySelectIndex = index) }
                        },
                        label = { Text(if (index <= 4) "分流$index" else if (index == 5) "CDN" else if (index == 6) "US反代" else "自定义") },
                    )
                }
            }
            Text("图片分流", style = MaterialTheme.typography.titleSmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (1..7).forEach { index ->
                    FilterChip(
                        selected = settings.ProxyImgSelectIndex == index,
                        onClick = {
                            AppGraph.settings.update { it.copy(ProxyImgSelectIndex = index) }
                        },
                        label = { Text(if (index <= 4) "分流$index" else if (index == 5) "CDN" else if (index == 6) "US反代" else "自定义") },
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("启用 DoH", modifier = Modifier.weight(1f))
                Switch(
                    checked = settings.EnableDoh != 0,
                    onCheckedChange = { AppGraph.settings.update { s -> s.copy(EnableDoh = if (it) 1 else 0) } },
                )
            }
            OutlinedTextField(
                value = settings.DohAddress,
                onValueChange = { value -> AppGraph.settings.update { it.copy(DohAddress = value) } },
                label = { Text("DoH 地址") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Text("代理", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("无", "HTTP", "Sock5", "系统").forEachIndexed { index, label ->
                    FilterChip(
                        selected = settings.IsHttpProxy == index,
                        onClick = { AppGraph.settings.update { it.copy(IsHttpProxy = index) } },
                        label = { Text(label) },
                    )
                }
            }
            OutlinedTextField(
                value = settings.HttpProxy,
                onValueChange = { value -> AppGraph.settings.update { it.copy(HttpProxy = value) } },
                label = { Text("HTTP 代理地址") },
                placeholder = { Text("http://127.0.0.1:10809") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = settings.Sock5Proxy,
                onValueChange = { value -> AppGraph.settings.update { it.copy(Sock5Proxy = value) } },
                label = { Text("Sock5 代理地址") },
                placeholder = { Text("socks5://127.0.0.1:10808") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            HorizontalDivider()
            Text("IP 分流（优选 CDN IP）", style = MaterialTheme.typography.titleSmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("启用 IP 分流", modifier = Modifier.weight(1f))
                Switch(
                    checked = settings.ipShuntEnabled,
                    onCheckedChange = { enabled ->
                        AppGraph.ipShunt.setEnabled(enabled)
                        AppGraph.images.clearMemoryCache()
                        scope.launch {
                            snackbar.showSnackbar(if (enabled) "已启用 IP 分流，图片将走优选 IP" else "已关闭 IP 分流，恢复 DNS 解析")
                        }
                    },
                )
            }
            Text(
                "API：${ipStatus.apiIp.ifBlank { "未测速" }}" +
                    if (ipStatus.apiIp.isNotBlank()) " · ${ipStatus.apiMs}ms · 丢包 ${ipStatus.apiLoss}%" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "图片：${ipStatus.imgIp.ifBlank { "未测速" }}" +
                    if (ipStatus.imgIp.isNotBlank()) " · ${ipStatus.imgMs}ms · 丢包 ${ipStatus.imgLoss}%" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = !ipBusy, onClick = {
                    scope.launch {
                        ipBusy = true
                        apiProbes = emptyList()
                        imgProbes = emptyList()
                        try {
                            val outcome = AppGraph.ipShunt.optimize { text -> ipProgress = text }
                            apiProbes = outcome.apiProbes
                            imgProbes = outcome.imgProbes
                            AppGraph.images.clearMemoryCache()
                            snackbar.showSnackbar(outcome.message)
                        } catch (t: Throwable) {
                            snackbar.showSnackbar("测速失败：${t.userMessage()}")
                        } finally {
                            ipBusy = false
                            ipProgress = ""
                        }
                    }
                }) { Text(if (ipBusy) "测速中…" else "测速并优选 IP") }
                OutlinedButton(onClick = { ipDialog = true }) { Text("手动设置 IP") }
            }
            if (ipBusy) {
                LinearProgressIndicator(progress = { 0f }, modifier = Modifier.fillMaxWidth())
                Text(ipProgress, style = MaterialTheme.typography.bodySmall)
            }
            if (apiProbes.isNotEmpty() || imgProbes.isNotEmpty()) {
                Text("测速结果（延迟 / 丢包）", style = MaterialTheme.typography.bodySmall)
                apiProbes.take(6).forEach { probe ->
                    Text("API  ${probe.ip}  ${probe.latencyMs}ms  ${probe.lossPct}%", style = MaterialTheme.typography.labelSmall)
                }
                imgProbes.take(6).forEach { probe ->
                    Text("图片  ${probe.ip}  ${probe.latencyMs}ms  ${probe.lossPct}%", style = MaterialTheme.typography.labelSmall)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = !testing, onClick = {
                    scope.launch {
                        testing = true
                        val start = System.currentTimeMillis()
                        val result = runCatching {
                            AppGraph.api.plainText(
                                AppGraph.config.apiBase(AppGraph.settings.current()).base + "/latest/?page=0&lang=CN"
                            )
                        }
                        val cost = System.currentTimeMillis() - start
                        testing = false
                        snackbar.showSnackbar(
                            if (result.isSuccess) "连接成功（${cost}ms）" else "连接失败：${result.exceptionOrNull()?.userMessage()}"
                        )
                    }
                }) { Text(if (testing) "测速中…" else "测试连接") }
                OutlinedButton(onClick = { nav.navigate(Routes.SETTINGS) }) { Text("更多设置") }
            }

    if (ipDialog) {
        var apiText by remember { mutableStateOf(settings.PreferCDNIP) }
        var imgText by remember { mutableStateOf(settings.PreferCDNIPImg) }
        AlertDialog(
            onDismissRequest = { ipDialog = false },
            title = { Text("手动设置 IP") },
            text = {
                Column {
                    OutlinedTextField(
                        value = apiText,
                        onValueChange = { apiText = it },
                        label = { Text("API 分流 IP") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = imgText,
                        onValueChange = { imgText = it },
                        label = { Text("图片分流 IP") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "留空或非 IPv4 地址不会替换；保存后自动启用 IP 分流。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    AppGraph.ipShunt.setManual(apiText, imgText)
                    AppGraph.images.clearMemoryCache()
                    ipDialog = false
                    scope.launch { snackbar.showSnackbar("已保存并启用 IP 分流") }
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { ipDialog = false }) { Text("取消") } },
        )
    }
        }
    }
}


@Composable
fun UserToolsScreen(nav: NavController) {
    val context = LocalContext.current
    val session by AppGraph.auth.state.collectAsState()
    Scaffold(topBar = { JmTopBar("账号工具", onBack = { nav.popBackStack() }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            val user = session
            if (user != null) {
                Text("已登录：${user.name}", style = MaterialTheme.typography.titleMedium)
                Text("UID ${user.uid} · LV${user.level} · JCoins ${user.coin}")
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = { AppGraph.auth.logout() }) { Text("退出登录") }
            } else {
                Text("未登录")
                Spacer(Modifier.height(12.dp))
                Button(onClick = { nav.navigate(Routes.LOGIN) }) { Text("登录 / 注册") }
            }
            Spacer(Modifier.height(12.dp))
            TextButton(onClick = { openUrl(context, "https://18comic.vip") }) { Text("打开官网") }
            TextButton(onClick = { nav.navigate(Routes.LOGIN) }) { Text("邮箱验证 / 找回密码") }
        }
    }
}

@Composable
fun LogsScreen(nav: NavController) {
    val context = LocalContext.current
    val files = remember { java.io.File(context.filesDir, "logs").listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList() }
    val content = remember(files) {
        files.firstOrNull()?.takeIf { it.length() < 500_000 }?.let { file ->
            file.readLines().takeLast(300).joinToString("\n")
        }.orEmpty()
    }
    Scaffold(topBar = { JmTopBar("日志", onBack = { nav.popBackStack() }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            if (content.isBlank()) {
                Text("暂无日志文件")
            } else {
                Text(
                    content,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            }
        }
    }
}

@Composable
fun SignScreen(nav: NavController) {
    SignInDialog { nav.popBackStack() }
}
