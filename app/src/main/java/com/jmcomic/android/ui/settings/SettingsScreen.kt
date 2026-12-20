package com.jmcomic.android.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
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
import com.jmcomic.android.data.settings.AppSettings
import com.jmcomic.android.data.settings.SettingAction
import com.jmcomic.android.data.settings.SettingControl
import com.jmcomic.android.data.settings.SettingItem
import com.jmcomic.android.data.settings.SettingsGroup
import com.jmcomic.android.data.settings.SettingsSchema
import com.jmcomic.android.di.AppGraph
import com.jmcomic.android.ui.common.JmTopBar
import com.jmcomic.android.ui.navigation.Routes
import com.jmcomic.android.util.ConfigIniImporter
import com.jmcomic.android.util.LocaleUtil
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(nav: NavController) {
    val settings by AppGraph.settings.state.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var editing by remember { mutableStateOf<SettingItem?>(null) }
    var pickSaveDir by remember { mutableStateOf(false) }

    val saveDirLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            AppGraph.settings.update { it.copy(SavePath = uri.toString(), IsInitSave = 1) }
            scope.launch { snackbar.showSnackbar("已选择下载目录：$uri") }
        }
    }

    val importFontLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val name = FontImporter.importFont(context, uri)
                if (name != null) {
                    AppGraph.settings.update { it.copy(FontName = name) }
                    snackbar.showSnackbar("已导入字体：$name")
                } else {
                    snackbar.showSnackbar("字体导入失败")
                }
            }
        }
    }

    val importIniLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = ConfigIniImporter.import(context, uri)
                if (result.success) {
                    snackbar.showSnackbar("已导入 ${result.count} 项桌面版设置")
                } else {
                    snackbar.showSnackbar("导入失败：${result.message}")
                }
            }
        }
    }

    fun execute(action: SettingAction) {
        when (action) {
            SettingAction.ChooseSaveDir -> saveDirLauncher.launch(null)
            SettingAction.ImportFont -> importFontLauncher.launch(arrayOf("font/*"))
            SettingAction.ImportDesktopConfig -> importIniLauncher.launch(arrayOf("*/*"))
            SettingAction.OpenLogDir -> {
                scope.launch {
                    snackbar.showSnackbar("日志目录：${LogFiles.logDir(context).absolutePath}")
                }
            }
            SettingAction.ClearCache -> {
                scope.launch {
                    var bytes = ImageCache.locate(context).deleteAll()
                    bytes += ImageCache.clearCovers(context)
                    com.jmcomic.android.di.AppGraph.images.clearMemoryCache()
                    com.jmcomic.android.di.AppGraph.images.trimMemory()
                    snackbar.showSnackbar("已清理图片缓存：${bytes / 1024 / 1024} MB")
                }
            }
            SettingAction.ManageConvertRules -> nav.navigate(Routes.DOWNLOAD_FORMAT)
            SettingAction.ManageForbidWords -> nav.navigate(Routes.FORBID)
            SettingAction.OpenBackup -> nav.navigate(Routes.BACKUP)
        }
    }

    Scaffold(
        topBar = { JmTopBar("设置", onBack = { nav.popBackStack() }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            SettingsGroup.entries.forEach { group ->
                val groupItems = SettingsSchema.items.filter { it.group == group }
                if (groupItems.isEmpty()) return@forEach
                item(key = "header-${group.name}") {
                    Text(
                        group.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 16.dp, top = 18.dp, bottom = 4.dp),
                    )
                }
                items(groupItems, key = { it.key }) { item ->
                    SettingRow(
                        item = item,
                        settings = settings,
                        onChange = { value ->
                            val previousLanguage = settings.Language
                            AppGraph.settings.update { current -> item.set(current, value) }
                            if (item.key == "Language" && previousLanguage != settings.Language) {
                                LocaleUtil.applyLanguage(context, (value as? Int) ?: 0)
                            }
                        },
                        onAction = { execute(it) },
                        onEdit = { editing = item },
                    )
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    editing?.let { item ->
        var text by remember(item.key) { mutableStateOf(item.get(settings).toString()) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(item.title) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text((item.control as? SettingControl.Text)?.placeholder ?: "") },
                    singleLine = (item.control as? SettingControl.Text)?.multiline != true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    AppGraph.settings.update { current -> item.set(current, text) }
                    editing = null
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("取消") } },
        )
    }
}

@Composable
private fun SettingRow(
    item: SettingItem,
    settings: AppSettings,
    onChange: (Any) -> Unit,
    onAction: (SettingAction) -> Unit,
    onEdit: () -> Unit,
) {
    val value = item.get(settings)
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = item.enabled) {
                when (val control = item.control) {
                    is SettingControl.Action -> onAction(control.action)
                    is SettingControl.Text -> onEdit()
                    is SettingControl.Toggle -> onChange(if ((value as Int) == 0) 1 else 0)
                    else -> Unit
                }
            }
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(item.title, style = MaterialTheme.typography.bodyLarge)
                if (item.description.isNotBlank()) {
                    Text(
                        item.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (item.note.isNotBlank()) {
                    Text(
                        item.note,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            when (val control = item.control) {
                is SettingControl.Toggle -> Switch(
                    checked = (value as Int) != 0,
                    onCheckedChange = { onChange(if (it) 1 else 0) },
                    enabled = item.enabled,
                )
                is SettingControl.Choice -> ChoiceControl(control, value as Int, item.enabled, onChange)
                is SettingControl.Text -> {
                    Text(
                        "修改",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                }
                is SettingControl.Action -> {
                    if (item.key == "SavePath" || item.key == "FontName" || item.key == "DownloadConvertFmt") {
                        Text(
                            (value as? String).orEmpty().ifBlank { "未设置" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                }
                is SettingControl.Slider -> Text("${value}${control.unit}", style = MaterialTheme.typography.bodyMedium)
                is SettingControl.Info -> Text(
                    value.toString().ifBlank { "-" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        if (item.control is SettingControl.Text) {
            Text(
                (value as? String).orEmpty().ifBlank { "未设置" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 6,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
        }
        if (item.control is SettingControl.Slider) {
            val control = item.control as SettingControl.Slider
            Slider(
                value = (value as Int).toFloat(),
                onValueChange = { onChange(it.toInt()) },
                valueRange = control.min.toFloat()..control.max.toFloat(),
                steps = ((control.max - control.min) / control.step - 1).coerceAtLeast(0),
                enabled = item.enabled,
            )
        }
    }
}

@Composable
private fun ChoiceControl(
    control: SettingControl.Choice,
    value: Int,
    enabled: Boolean,
    onChange: (Any) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val current = control.options.firstOrNull { it.value == value }
    Box {
        TextButton(onClick = { expanded = true }, enabled = enabled) {
            Text(current?.label ?: value.toString())
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            control.options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.label) },
                    onClick = {
                        expanded = false
                        onChange(option.value)
                    },
                )
            }
        }
    }
}

private object LogFiles {
    fun logDir(context: android.content.Context): java.io.File =
        java.io.File(context.filesDir, "logs").apply { mkdirs() }
}

private object ImageCache {
    fun locate(context: android.content.Context): CacheDir = CacheDir(java.io.File(context.cacheDir, "page_cache"))

    fun clearCovers(context: android.content.Context): Long {
        var total = 0L
        java.io.File(context.cacheDir, "image_cache").listFiles()?.forEach { file ->
            val len = sizeOf(file)
            if (file.deleteRecursively()) total += len
        }
        return total
    }

    private fun sizeOf(file: java.io.File): Long =
        if (file.isDirectory) file.listFiles()?.sumOf { sizeOf(it) } ?: 0L else file.length()

    class CacheDir(private val dir: java.io.File) {
        fun deleteAll(): Long {
            var total = 0L
            dir.listFiles()?.forEach { file ->
                total += sizeOf(file)
                file.deleteRecursively()
            }
            return total
        }

        private fun sizeOf(file: java.io.File): Long =
            if (file.isDirectory) file.listFiles()?.sumOf { sizeOf(it) } ?: 0L else file.length()
    }
}
