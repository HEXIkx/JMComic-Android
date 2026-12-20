package com.jmcomic.android.ui.mine

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Comment
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Help
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.jmcomic.android.core.net.JmImageUrls
import com.jmcomic.android.di.AppGraph
import com.jmcomic.android.ui.account.SignInDialog
import com.jmcomic.android.ui.navigation.Routes
import kotlinx.coroutines.launch

private data class MineEntry(val title: String, val icon: ImageVector, val route: String)

@Composable
fun MineScreen(nav: NavController) {
    val settings by AppGraph.settings.state.collectAsState()
    val session by AppGraph.auth.state.collectAsState()
    var showSign by remember { mutableStateOf(false) }
    var showLogout by remember { mutableStateOf(false) }
    var showEdit by remember { mutableStateOf(false) }
    var showAvatarHelp by remember { mutableStateOf(false) }
    var profile by remember { mutableStateOf<com.jmcomic.android.core.model.UserProfile?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(session?.uid) {
        if (session == null) {
            profile = null
        } else {
            // 进入“我的”页先校验 token，失效时自动重登或清掉本地登录态，避免继续展示过期账号信息。
            profile = runCatching {
                AppGraph.auth.validateSession(force = true)
                AppGraph.auth.profile()
            }.getOrNull()
        }
    }

    val entries = remember {
        listOf(
            MineEntry("我的收藏", Icons.Filled.Star, Routes.FAVORITES),
            MineEntry("我的评论", Icons.Filled.Comment, Routes.MY_COMMENTS),
            MineEntry("观看记录", Icons.Filled.History, Routes.REMOTE_HISTORY),
            MineEntry("历史", Icons.Filled.History, Routes.HISTORY),
            MineEntry("本地收藏", Icons.Filled.Collections, Routes.LOCAL_FAVORITES),
            MineEntry("本地漫画", Icons.Filled.Folder, Routes.LOCAL_LIBRARY),
            MineEntry("网络存储", Icons.Filled.Cloud, Routes.NAS),
            MineEntry("全部评论", Icons.Filled.Comment, Routes.ALL_COMMENTS),
            MineEntry("通知", Icons.Filled.Notifications, Routes.NOTIFICATIONS),
            MineEntry("连载跟踪", Icons.Filled.History, Routes.TRACKING),
            MineEntry("收藏标签", Icons.Filled.Star, Routes.TAG_FAVORITES),
            MineEntry("任务/金币", Icons.Filled.ShoppingCart, Routes.TASKS),
            MineEntry("屏蔽词", Icons.Filled.VisibilityOff, Routes.FORBID),
            MineEntry("账号工具", Icons.Filled.Person, Routes.USER_TOOLS),
            MineEntry("分流与代理", Icons.Filled.Whatshot, Routes.PROXY),
            MineEntry("配置备份", Icons.Filled.Lock, Routes.BACKUP),
            MineEntry("帮助", Icons.Filled.Help, Routes.HELP),
            MineEntry("设置", Icons.Filled.Settings, Routes.SETTINGS),
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp)
    ) {
        // 账号卡片
        Column(
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(16.dp))
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val avatarPath = session?.photo?.let { photo ->
                    if (photo.isBlank() || photo.contains("nopic")) "" else "/media/users/$photo"
                }.orEmpty()
                val avatarUrl = if (avatarPath.isNotBlank()) {
                    JmImageUrls.image(avatarPath, settings, AppGraph.config)
                } else {
                    ""
                }
                Box(
                    Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                        .clickable { showAvatarHelp = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Person, contentDescription = null)
                    if (avatarUrl.isNotBlank()) {
                        AsyncImage(
                            model = avatarUrl,
                            contentDescription = "头像",
                            modifier = Modifier.size(56.dp).clip(CircleShape),
                        )
                    }
                }
                Spacer(Modifier.size(12.dp))
                Column(Modifier.weight(1f)) {
                    val s = session
                    if (s == null) {
                        Text("未登录", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "登录后可同步收藏、评论与观看记录",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(s.name.ifBlank { "用户" }, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "LV${s.level}(${s.exp}/${s.nextExp})  ${s.levelName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            "JCoins ${s.coin}   收藏 ${s.favorites}/${s.canFavorites}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val p = profile
                        if (p != null) {
                            val extra = listOf(p.nickname, p.email, p.aboutMe)
                                .filter { it.isNotBlank() }
                                .joinToString(" · ")
                            if (extra.isNotBlank()) {
                                Text(
                                    extra,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (session == null) {
                    Button(onClick = { nav.navigate(Routes.LOGIN) }) { Text("登录 / 注册") }
                } else {
                    val compact = ButtonDefaults.ContentPadding
                    OutlinedButton(
                        onClick = { showSign = true },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) { Text("签到") }
                    OutlinedButton(
                        onClick = { nav.navigate(Routes.LOGIN) },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) { Text("账号") }
                    OutlinedButton(
                        onClick = { showEdit = true },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) { Text("编辑资料") }
                    OutlinedButton(
                        onClick = { showLogout = true },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Icon(Icons.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("登出")
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // 离线模式
        Row(
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("离线模式", style = MaterialTheme.typography.titleSmall)
                Text(
                    "只阅读已下载章节，封面走本地缓存",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = settings.offlineMode,
                onCheckedChange = { value ->
                    AppGraph.settings.update { it.copy(offlineMode = value) }
                },
            )
        }

        Spacer(Modifier.height(8.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
        ) {
            entries.forEachIndexed { index, entry ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { nav.navigate(entry.route) }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        entry.icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.size(12.dp))
                    Text(
                        entry.title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Normal,
                        modifier = Modifier.weight(1f),
                    )
                    Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (index != entries.lastIndex) HorizontalDivider(modifier = Modifier.padding(start = 46.dp))
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "JMComic ${AppGraph.update.currentVersion()}  ·  仅供技术研究使用",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
    }

    if (showAvatarHelp) {
        val uid = session?.uid.orEmpty()
        val context = androidx.compose.ui.platform.LocalContext.current
        AlertDialog(
            onDismissRequest = { showAvatarHelp = false },
            title = { Text("头像") },
            text = {
                Text(
                    "头像由禁漫账号的个人资料决定。官方 APP API 只返回头像文件名，不提供上传接口，所以 APP 内不能直接换头像。\n\n" +
                        "你可以在网页版个人资料页上传/修改头像，修改后重新登录本 APP 即可显示新头像。" +
                        if (uid.isNotBlank()) "\n\n当前账号 UID：$uid" else ""
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showAvatarHelp = false
                    if (uid.isNotBlank()) {
                        runCatching {
                            context.startActivity(
                                android.content.Intent(
                                    android.content.Intent.ACTION_VIEW,
                                    android.net.Uri.parse(
                                        com.jmcomic.android.core.protocol.JmConstants.WEB_URL + "/user/" + uid
                                    ),
                                )
                            )
                        }
                    }
                }) { Text("打开网页版") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        showAvatarHelp = false
                        nav.navigate(Routes.LOGIN)
                    }) { Text("重新登录") }
                    TextButton(onClick = { showAvatarHelp = false }) { Text("关闭") }
                }
            },
        )
    }

    if (showEdit) {
        val p = profile
        var nick by remember { mutableStateOf(p?.nickname ?: "") }
        var about by remember { mutableStateOf(p?.aboutMe ?: "") }
        var city by remember { mutableStateOf(p?.city ?: "") }
        var country by remember { mutableStateOf(p?.country ?: "") }
        var busy by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showEdit = false },
            title = { Text("编辑资料") },
            text = {
                Column {
                    OutlinedTextField(value = nick, onValueChange = { nick = it }, label = { Text("昵称") }, singleLine = true)
                    OutlinedTextField(value = about, onValueChange = { about = it }, label = { Text("简介") })
                    OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text("城市") }, singleLine = true)
                    OutlinedTextField(value = country, onValueChange = { country = it }, label = { Text("国家") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    scope.launch {
                        busy = true
                        runCatching {
                            AppGraph.auth.editProfile(
                                mapOf(
                                    "nickName" to nick,
                                    "aboutMe" to about,
                                    "city" to city,
                                    "country" to country,
                                )
                            )
                        }.onSuccess {
                            profile = it
                            showEdit = false
                        }
                        busy = false
                    }
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { showEdit = false }) { Text("取消") } },
        )
    }

    if (showSign) SignInDialog { showSign = false }
    if (showLogout) {
        AlertDialog(
            onDismissRequest = { showLogout = false },
            title = { Text("退出登录") },
            text = { Text("只会清除登录状态，已下载漫画和本地阅读记录不受影响。") },
            confirmButton = {
                TextButton(onClick = {
                    showLogout = false
                    scope.launch { AppGraph.auth.serverLogout() }
                }) { Text("退出") }
            },
            dismissButton = { TextButton(onClick = { showLogout = false }) { Text("取消") } },
        )
    }
}
