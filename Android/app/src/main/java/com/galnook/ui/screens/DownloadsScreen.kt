package com.galnook.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.galnook.ui.GalViewModel
import com.galnook.ui.components.EmptyState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(vm: GalViewModel, onBack: () -> Unit) {
    val tasks by vm.downloads.collectAsState()
    val speeds by vm.downloadSpeeds.collectAsState()

    // 页面可见时轮询系统下载管理器，进度条与状态才会动。
    LaunchedEffect(Unit) {
        while (true) {
            vm.refreshDownloads()
            kotlinx.coroutines.delay(1200)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("下载") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, contentDescription = "返回") }
                },
                actions = {
                    if (tasks.any { it.finished || it.failed }) {
                        TextButton(onClick = { vm.clearFinishedDownloads() }) { Text("清除已完成") }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { padding ->
        if (tasks.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(padding)) {
                EmptyState("还没有下载任务", "在作品详情页点右下角「下载」，选一条直链就会在这里显示进度。")
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(tasks, key = { it.id }) { task ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Text(
                                task.title,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { if (task.finished) 1f else task.progress },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(6.dp))
                            val speed = speeds[task.id] ?: 0L
                            val percent = (task.progress * 100).toInt()
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        buildString {
                                            append(task.statusLabel)
                                            if (task.status == 1) append(if (task.segments > 1) " · ${task.segments} 分片" else " · 单线程")
                                            if (task.total > 0) {
                                                append(" · $percent%")
                                                append(" · ${formatBytes(task.bytes)} / ${formatBytes(task.total)}")
                                            }
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (task.wifiPaused) {
                                        Text(
                                            "已暂停：当前是移动流量且文件超过 100MB，连接 Wi-Fi 后点继续，或点「继续」用流量下载",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                    if (!task.finished && !task.failed) {
                                        // 速度与剩余时间一直显示：还没算出速度时写「正在连接」，
                                        // 有速度就同时给剩多少时间，不让这两行一会儿有一会儿没有。
                                        Text(
                                            buildString {
                                                if (speed > 0) {
                                                    append(formatBytes(speed))
                                                    append("/s")
                                                    if (task.total > task.bytes) {
                                                        append(" · 剩余 ")
                                                        append(formatEta((task.total - task.bytes) / speed))
                                                    } else {
                                                        append(" · 总大小未知")
                                                    }
                                                } else {
                                                    append("正在连接…")
                                                }
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                                if (task.finished) {
                                    val ctx = LocalContext.current
                                    TextButton(onClick = {
                                        val error = vm.openDownloaded(ctx, task.id)
                                        if (error != null) {
                                            android.widget.Toast.makeText(ctx, error, android.widget.Toast.LENGTH_LONG).show()
                                        }
                                    }) { Text("打开") }
                                } else if (task.paused || task.failed) {
                                    TextButton(onClick = { vm.resumeDownload(task.id) }) { Text("继续") }
                                } else {
                                    TextButton(onClick = { vm.pauseDownload(task.id) }) { Text("暂停") }
                                }
                                TextButton(onClick = { vm.removeDownload(task.id) }) { Text("移除") }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 1.2 MB / 640 KB 这类可读大小。 */
/** 剩余时间：小于 1 分钟写秒，小于 1 小时写分:秒，再长写时:分:秒。 */
private fun formatEta(seconds: Long): String {
    val s = seconds.coerceAtLeast(0)
    return when {
        s < 60 -> "${s} 秒"
        s < 3600 -> String.format("%d:%02d", s / 60, s % 60)
        else -> String.format("%d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60)
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1L shl 30 -> String.format("%.2f GB", bytes / 1073741824.0)
    bytes >= 1L shl 20 -> String.format("%.1f MB", bytes / 1048576.0)
    bytes >= 1024L -> String.format("%.0f KB", bytes / 1024.0)
    else -> "$bytes B"
}
