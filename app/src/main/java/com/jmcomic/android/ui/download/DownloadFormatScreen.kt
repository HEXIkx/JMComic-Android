package com.jmcomic.android.ui.download

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.jmcomic.android.di.AppGraph
import com.jmcomic.android.ui.common.JmTopBar
import kotlinx.coroutines.launch

private data class ConvertRule(val type: Int, val source: String, val target: String)

private val SOURCE_FORMATS = listOf("*", "jpg", "png", "webp", "gif", "bmp", "avif", "jxl")
private val TARGET_FORMATS = listOf("jpg", "png", "webp")

private fun parseRules(raw: String): List<ConvertRule> {
    if (raw.isBlank()) return emptyList()
    return raw.split(':').mapNotNull { entry ->
        val parts = entry.split(',')
        if (parts.size < 3) return@mapNotNull null
        val type = parts[0].trim().toIntOrNull() ?: return@mapNotNull null
        ConvertRule(type, parts[1].trim(), parts[2].trim())
    }
}

private fun serializeRules(rules: List<ConvertRule>): String =
    rules.joinToString(":") { "${it.type},${it.source},${it.target}" }

@Composable
fun DownloadFormatScreen(nav: NavController) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val settings by AppGraph.settings.state.collectAsState()
    var rules by remember { mutableStateOf(parseRules(settings.DownloadConvertFmt)) }
    var source by remember { mutableStateOf("*") }
    var target by remember { mutableStateOf("webp") }
    var sourceMenu by remember { mutableStateOf(false) }
    var targetMenu by remember { mutableStateOf(false) }

    Scaffold(
        topBar = { JmTopBar("图片格式转换", onBack = { nav.popBackStack() }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            Text(
                "下载时按规则把图片转换为目标格式；动图与不支持解码的格式会保留原文件。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            LazyColumn(Modifier.weight(1f)) {
                itemsIndexed(rules) { index, rule ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "下载：${rule.source} → ${rule.target}",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        IconButton(onClick = { rules = rules.toMutableList().also { it.removeAt(index) } }) {
                            Icon(Icons.Filled.Delete, contentDescription = "删除")
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AssistChip(onClick = { sourceMenu = true }, label = { Text("源：$source") })
                DropdownMenu(expanded = sourceMenu, onDismissRequest = { sourceMenu = false }) {
                    SOURCE_FORMATS.forEach { fmt ->
                        DropdownMenuItem(text = { Text(fmt) }, onClick = { source = fmt; sourceMenu = false })
                    }
                }
                AssistChip(onClick = { targetMenu = true }, label = { Text("目标：$target") })
                DropdownMenu(expanded = targetMenu, onDismissRequest = { targetMenu = false }) {
                    TARGET_FORMATS.forEach { fmt ->
                        DropdownMenuItem(text = { Text(fmt) }, onClick = { target = fmt; targetMenu = false })
                    }
                }
                Button(onClick = {
                    rules = rules + ConvertRule(1, source, target)
                }) { Text("添加") }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    AppGraph.settings.update { it.copy(DownloadConvertFmt = serializeRules(rules)) }
                    scope.launch {
                        snackbar.showSnackbar("已保存")
                        nav.popBackStack()
                    }
                }) { Text("保存") }
                Button(onClick = {
                    rules = emptyList()
                }) { Text("清空规则") }
            }
        }
    }
}
