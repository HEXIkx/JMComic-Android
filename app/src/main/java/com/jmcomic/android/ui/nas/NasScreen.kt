package com.jmcomic.android.ui.nas

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.jmcomic.android.data.db.NasProfileEntity
import com.jmcomic.android.di.AppGraph
import com.jmcomic.android.ui.common.EmptyView
import com.jmcomic.android.ui.common.JmTopBar
import com.jmcomic.android.ui.navigation.Routes
import kotlinx.coroutines.launch

val NAS_PROTOCOLS = listOf("WebDAV", "SMB", "本地路径", "SMBv3")

fun nasProtocolName(protocol: Int): String =
    NAS_PROTOCOLS.getOrElse(protocol) { "未知" }

@Composable
fun NasScreen(nav: NavController) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val profiles by AppGraph.nas.observeProfiles().collectAsState(initial = emptyList())
    val uploads by AppGraph.nas.observeUploads().collectAsState(initial = emptyList())

    Scaffold(
        topBar = {
            JmTopBar(
                title = "网络存储",
                onBack = { nav.popBackStack() },
                actions = {
                    IconButton(onClick = { nav.navigate(Routes.nasEdit(0)) }) {
                        Icon(Icons.Filled.Add, contentDescription = "添加存储")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            if (profiles.isEmpty()) {
                item { EmptyView("还没有配置网络存储，点击右上角 + 添加") }
            } else {
                item {
                    Text(
                        "存储配置",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                items(profiles, key = { it.id }) { profile ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable { nav.navigate(Routes.nasEdit(profile.id)) }
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(profile.name.ifBlank { "未命名存储" }, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${nasProtocolName(profile.protocol)} · ${profile.host}" +
                                        if (profile.path.isNotBlank()) " · ${profile.path}" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = {
                                scope.launch {
                                    val (ok, msg) = AppGraph.nas.testConnection(profile)
                                    snackbar.showSnackbar(if (ok) "连接成功" else "连接失败：$msg")
                                }
                            }) {
                                Icon(Icons.Filled.NetworkCheck, contentDescription = "测试连接")
                            }
                            IconButton(onClick = {
                                scope.launch {
                                    AppGraph.nas.deleteProfile(profile.id)
                                    snackbar.showSnackbar("已删除存储配置")
                                }
                            }) {
                                Icon(Icons.Filled.Delete, contentDescription = "删除")
                            }
                        }
                    }
                    HorizontalDivider(Modifier.padding(start = 16.dp))
                }
            }
            if (uploads.isNotEmpty()) {
                item {
                    Text(
                        "上传记录",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                items(uploads, key = { it.id }) { record ->
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text(record.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                        Text(
                            "${record.status} · ${record.message}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    HorizontalDivider(Modifier.padding(start = 16.dp))
                }
            }
        }
    }
}

@Composable
fun NasEditScreen(nav: NavController, nasId: Long) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var loaded by remember { mutableStateOf(nasId <= 0) }
    var name by remember { mutableStateOf("") }
    var protocol by remember { mutableStateOf(0) }
    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var path by remember { mutableStateOf("") }
    var useCbz by remember { mutableStateOf(true) }
    var dirMode by remember { mutableStateOf(1) }
    var protocolMenu by remember { mutableStateOf(false) }
    var cbzMenu by remember { mutableStateOf(false) }
    var dirMenu by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(nasId) {
        if (nasId > 0) {
            val profile = AppGraph.nas.profile(nasId)
            if (profile != null) {
                name = profile.name
                protocol = profile.protocol
                host = profile.host
                port = if (profile.port > 0) profile.port.toString() else ""
                user = profile.user
                path = profile.path
                password = ""
                useCbz = profile.optionsJson.contains("\"package\":\"cbz\"")
                dirMode = Regex("\"dirMode\":(\\d+)").find(profile.optionsJson)
                    ?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 1
            }
            loaded = true
        }
    }

    val treeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            host = uri.toString()
            runCatching {
                androidx.core.content.ContextCompat.getMainExecutor(nav.context)
                nav.context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
        }
    }

    Scaffold(
        topBar = {
            JmTopBar(
                title = if (nasId > 0) "编辑存储" else "添加存储",
                onBack = { nav.popBackStack() },
                actions = {
                    TextButton(enabled = loaded && name.isNotBlank() && host.isNotBlank(), onClick = {
                        scope.launch {
                            val options = "{\"package\":\"${if (useCbz) "cbz" else "zip"}\",\"dirMode\":$dirMode}"
                            AppGraph.nas.saveProfile(
                                id = nasId,
                                name = name.trim(),
                                protocol = protocol,
                                host = host.trim(),
                                port = port.toIntOrNull() ?: 0,
                                user = user.trim(),
                                passwordPlain = password,
                                path = path.trim(),
                                optionsJson = options,
                            )
                            snackbar.showSnackbar("已保存")
                            nav.popBackStack()
                        }
                    }) { Text("保存") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("存储名/别名") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                AssistChip(onClick = { protocolMenu = true }, label = { Text("协议：${NAS_PROTOCOLS[protocol]}") })
                DropdownMenu(expanded = protocolMenu, onDismissRequest = { protocolMenu = false }) {
                    NAS_PROTOCOLS.forEachIndexed { index, item ->
                        DropdownMenuItem(text = { Text(item) }, onClick = {
                            protocol = index
                            protocolMenu = false
                        })
                    }
                }
                Spacer(Modifier.padding(4.dp))
                if (protocol == 2) {
                    AssistChip(onClick = { treeLauncher.launch(null) }, label = { Text("选择文件夹") })
                }
            }
            OutlinedTextField(
                value = host,
                onValueChange = { host = it },
                label = {
                    Text(
                        when (protocol) {
                            0 -> "地址（如 http://192.168.1.10）"
                            2 -> "目录 URI（点击上方选择）"
                            else -> "地址（如 192.168.1.10）"
                        }
                    )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if (protocol != 2) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = port,
                        onValueChange = { port = it.filter(Char::isDigit) },
                        label = { Text("端口") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = path,
                        onValueChange = { path = it },
                        label = { Text("路径") },
                        singleLine = true,
                        modifier = Modifier.weight(2f),
                    )
                }
                OutlinedTextField(
                    value = user,
                    onValueChange = { user = it },
                    label = { Text("用户名") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("密码（编辑时留空表示不修改）") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                AssistChip(onClick = { cbzMenu = true }, label = { Text("打包：${if (useCbz) "cbz（带漫画信息）" else "zip"}") })
                DropdownMenu(expanded = cbzMenu, onDismissRequest = { cbzMenu = false }) {
                    DropdownMenuItem(text = { Text("zip") }, onClick = { useCbz = false; cbzMenu = false })
                    DropdownMenuItem(text = { Text("cbz（带漫画信息）") }, onClick = { useCbz = true; cbzMenu = false })
                }
                Spacer(Modifier.padding(4.dp))
                AssistChip(onClick = { dirMenu = true }, label = {
                    Text(
                        "目录：" + when (dirMode) {
                            1 -> "每本单独目录"
                            2 -> "按日期分目录"
                            else -> "不单独新增目录"
                        }
                    )
                })
                DropdownMenu(expanded = dirMenu, onDismissRequest = { dirMenu = false }) {
                    DropdownMenuItem(text = { Text("不单独新增目录") }, onClick = { dirMode = 0; dirMenu = false })
                    DropdownMenuItem(text = { Text("每本漫画单独目录") }, onClick = { dirMode = 1; dirMenu = false })
                    DropdownMenuItem(text = { Text("按添加日期分目录") }, onClick = { dirMode = 2; dirMenu = false })
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(enabled = !testing && host.isNotBlank(), onClick = {
                    scope.launch {
                        testing = true
                        val temp = NasProfileEntity(
                            id = nasId,
                            name = name,
                            protocol = protocol,
                            host = host,
                            port = port.toIntOrNull() ?: 0,
                            user = user,
                            path = path,
                        )
                        val (ok, msg) = AppGraph.nas.testConnection(temp)
                        snackbar.showSnackbar(if (ok) "连接成功：$msg" else "连接失败：$msg")
                        testing = false
                    }
                }) { Text("测试连接") }
                if (nasId > 0) {
                    TextButton(onClick = {
                        scope.launch {
                            AppGraph.nas.deleteProfile(nasId)
                            nav.popBackStack()
                        }
                    }) { Text("删除", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
}
