package com.jmcomic.android.ui.account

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.jmcomic.android.core.model.JmTaskItem
import com.jmcomic.android.core.protocol.JmException
import com.jmcomic.android.di.AppGraph
import com.jmcomic.android.ui.common.EmptyView
import com.jmcomic.android.ui.common.ErrorView
import com.jmcomic.android.ui.common.JmTopBar
import com.jmcomic.android.ui.common.LoadingView
import com.jmcomic.android.ui.common.userMessage
import com.jmcomic.android.ui.navigation.Routes
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

@Composable
fun TaskCenterScreen(nav: NavController) {
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var tasks by remember { mutableStateOf<List<JmTaskItem>>(emptyList()) }
    var coinData by remember { mutableStateOf<JsonElement?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }

    suspend fun reload() {
        loading = true
        error = null
        notice = null
        runCatching { AppGraph.auth.ensureAvsCookie() }
        try {
            tasks = AppGraph.tasks.tasks().items
            coinData = runCatching { AppGraph.tasks.coinShop() }.getOrNull()
        } catch (t: Throwable) {
            error = t.userMessage()
        } finally {
            loading = false
        }
    }
    LaunchedEffect(Unit) { reload() }

    Scaffold(
        topBar = {
            JmTopBar(
                "任务 / 金币商店",
                onBack = { nav.popBackStack() },
                actions = { TextButton(onClick = { scope.launch { reload() } }) { Text("刷新") } },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = tab) {
                listOf("任务", "金币商店").forEachIndexed { index, title ->
                    Tab(selected = tab == index, onClick = { tab = index }, text = { Text(title) })
                }
            }
            notice?.let {
                Text(
                    it,
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            when {
                loading && tasks.isEmpty() && coinData == null -> LoadingView()
                error != null && tasks.isEmpty() -> ErrorView(error!!) { scope.launch { reload() } }
                tab == 0 -> TaskList(
                    tasks = tasks,
                    onClaim = { task ->
                        scope.launch {
                            runCatching { AppGraph.tasks.claim(task.id) }
                                .onSuccess { msg -> notice = msg; reload() }
                                .onFailure { notice = "领取失败：${it.userMessage()}" }
                        }
                    },
                )
                else -> CoinShop(
                    data = coinData,
                    onRelogin = { nav.navigate(Routes.LOGIN) },
                    onCharge = {
                        scope.launch {
                            runCatching { AppGraph.tasks.chargeCoins() }
                                .onSuccess { notice = it }
                                .onFailure { notice = "充值失败：${it.userMessage()}" }
                        }
                    },
                    onAdFree = {
                        scope.launch {
                            runCatching { AppGraph.tasks.setAdFree(emptyMap()) }
                                .onSuccess { notice = it }
                                .onFailure { notice = "操作失败：${it.userMessage()}" }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun TaskList(tasks: List<JmTaskItem>, onClaim: (JmTaskItem) -> Unit) {
    if (tasks.isEmpty()) {
        EmptyView("暂无任务")
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(tasks, key = { it.id }) { task ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(task.name.ifBlank { "任务 ${task.id}" }, style = MaterialTheme.typography.titleSmall)
                    if (task.content.isNotBlank()) {
                        Text(task.content, style = MaterialTheme.typography.bodySmall)
                    }
                    if (task.coin != "0") {
                        Text(
                            "+${task.coin} JCoin",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                if (task.done) {
                    AssistChip(onClick = {}, label = { Text("已领取") })
                } else {
                    OutlinedButton(onClick = { onClaim(task) }) { Text("领取") }
                }
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun CoinShop(
    data: JsonElement?,
    onCharge: () -> Unit,
    onAdFree: () -> Unit,
    onRelogin: () -> Unit,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onCharge) { Text("充值 JCoin") }
            OutlinedButton(onClick = onAdFree) { Text("免广告") }
        }
        Spacer(Modifier.height(12.dp))
        val needLogin = data is JsonObject && run {
            val status = (data["status"] as? JsonPrimitive)?.content
            val msg = (data["msg"] as? JsonPrimitive)?.content ?: ""
            (status == "0" || status == null) && msg.contains("登入")
        }
        if (needLogin) {
            Text(
                "金币商店需要服务端 AVS 会话：请重新登录一次，登录成功后会自动启用。",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onRelogin) { Text("重新登录") }
            Spacer(Modifier.height(12.dp))
        }
        when (data) {
            null -> Text("金币商店加载失败（可能需要重新登录）", color = MaterialTheme.colorScheme.error)
            is JsonArray -> data.forEachIndexed { index, item -> CoinItemRow(item, index) }
            is JsonObject -> {
                val list = data["list"] as? JsonArray
                if (list != null) {
                    list.forEachIndexed { index, item -> CoinItemRow(item, index) }
                } else {
                    data.entries.forEach { (key, value) ->
                        if (value is JsonPrimitive) {
                            Text("$key: ${value.content}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            else -> Text(data.toString(), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun CoinItemRow(item: JsonElement, index: Int) {
    val obj = item as? JsonObject ?: return
    val name = (obj["name"] ?: obj["title"] ?: obj["coin_name"])?.let { (it as? JsonPrimitive)?.content }
    val coin = (obj["coin"] as? JsonPrimitive)?.content ?: (obj["price"] as? JsonPrimitive)?.content
    val desc = (obj["description"] ?: obj["content"])?.let { (it as? JsonPrimitive)?.content }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(name ?: "商品 ${index + 1}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Normal)
            if (!desc.isNullOrBlank()) Text(desc, style = MaterialTheme.typography.bodySmall)
        }
        if (!coin.isNullOrBlank()) {
            Text("$coin JCoin", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
    HorizontalDivider()
}
