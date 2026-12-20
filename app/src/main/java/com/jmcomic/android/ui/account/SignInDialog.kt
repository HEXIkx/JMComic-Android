package com.jmcomic.android.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.jmcomic.android.core.model.DailyInfo
import com.jmcomic.android.di.AppGraph
import com.jmcomic.android.ui.common.userMessage
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * 签到面板：展示当月签到记录，支持当日签到与补签。
 * 桌面端签到日历在日历控件中展示，这里改成月历网格。
 */
@Composable
fun SignInDialog(onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var daily by remember { mutableStateOf<DailyInfo?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    suspend fun reload() {
        busy = true
        error = null
        try {
            daily = AppGraph.auth.daily()
        } catch (t: Throwable) {
            error = t.userMessage()
        } finally {
            busy = false
        }
    }

    LaunchedEffect(Unit) { reload() }

    val calendar = remember { Calendar.getInstance() }
    val today = calendar.get(Calendar.DAY_OF_MONTH)
    val maxDay = calendar.getActualMaximum(Calendar.DAY_OF_MONTH)
    val firstWeekday = remember {
        val c = Calendar.getInstance()
        c.set(Calendar.DAY_OF_MONTH, 1)
        c.get(Calendar.DAY_OF_WEEK) - 1
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("签到") },
        text = {
            Column {
                val info = daily
                if (busy && info == null) {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else if (error != null && info == null) {
                    Text(error!!, color = MaterialTheme.colorScheme.error)
                } else if (info != null) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (info.signedToday) "今日已签到" else "今日未签到",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            enabled = !busy && !info.signedToday,
                            onClick = {
                                scope.launch {
                                    busy = true
                                    val (ok, msg) = runCatching { AppGraph.auth.sign() }
                                        .getOrElse { false to it.userMessage() }
                                    message = if (ok) (msg.ifBlank { "签到成功" }) else "签到失败：$msg"
                                    reload()
                                }
                            },
                        ) { Text("签到") }
                    }
                    Text(
                        "补签次数：${info.makeupUsed}/${info.makeupLimit}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(7),
                        modifier = Modifier.fillMaxWidth().height(220.dp),
                    ) {
                        repeat(firstWeekday) { item { } }
                        items((1..maxDay).toList()) { day ->
                            val signed = info.signMap[day] == true
                            Box(
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .padding(2.dp)
                                    .background(
                                        when {
                                            signed -> MaterialTheme.colorScheme.primaryContainer
                                            day == today -> MaterialTheme.colorScheme.surfaceVariant
                                            else -> MaterialTheme.colorScheme.surface
                                        },
                                        RoundedCornerShape(6.dp),
                                    )
                                    .clickable(
                                        enabled = !signed && day <= today && !busy &&
                                            !(day == today && info.signedToday),
                                    ) {
                                        if (day == today) {
                                            scope.launch {
                                                busy = true
                                                val (ok, msg) = runCatching { AppGraph.auth.sign() }
                                                    .getOrElse { false to it.userMessage() }
                                                message = if (ok) msg.ifBlank { "签到成功" } else {
                                                    "签到失败：$msg"
                                                }
                                                reload()
                                            }
                                        } else if (info.makeupUsed < info.makeupLimit) {
                                            scope.launch {
                                                busy = true
                                                val (ok, msg) = runCatching { AppGraph.auth.sign(day) }
                                                    .getOrElse { false to it.userMessage() }
                                                message = if (ok) msg.ifBlank { "补签成功" } else {
                                                    "补签失败：$msg"
                                                }
                                                reload()
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("$day", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    if (message.isNotBlank()) {
                        Text(
                            message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}
