package com.galnook.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.galnook.data.PanResult
import com.galnook.ui.GalViewModel

/**
 * 网盘分享链接的解析结果页。
 *
 * 网盘分享页本身是单页应用，用 WebView 打开时看到的往往是登录页、活动页或者白屏，
 * 跟「下载界面」没关系；所以点分享链接时不打开网页，直接在这里调各网盘的接口取直链，
 * 列文件名和大小，点「下载」进下载管理、点「复制」拿直链。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PanResolveScreen(
    vm: GalViewModel,
    url: String,
    onClose: () -> Unit,
    onManageAccounts: () -> Unit,
) {
    val context = LocalContext.current
    var loading by remember { mutableStateOf(true) }
    var result by remember { mutableStateOf<PanResult?>(null) }

    LaunchedEffect(url) {
        loading = true
        result = vm.resolvePan(url)
        loading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("网盘解析", maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.Rounded.ArrowBack, contentDescription = "返回") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text(
                url,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            if (loading) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.width(22.dp).height(22.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("正在取直链…", style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(Modifier.fillMaxWidth())
                return@Column
            }
            when (val current = result) {
                null -> Text("没有结果", style = MaterialTheme.typography.bodyMedium)
                is PanResult.Success -> {
                    Text(
                        "${current.site} · 共 ${current.files.size} 个文件",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    if (current.note.isNotBlank()) {
                        Text(
                            current.note,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    current.files.forEach { file ->
                        Card(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Text(file.name, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    if (file.size.isBlank()) "大小未知" else file.size,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(4.dp))
                                Row {
                                    TextButton(onClick = { vm.enqueueDownload(file.name, file.url, file.referer, file.cookie) }) {
                                        Text("下载")
                                    }
                                    TextButton(onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("直链", file.url))
                                        Toast.makeText(context, "直链已复制", Toast.LENGTH_SHORT).show()
                                    }) { Text("复制") }
                                }
                            }
                        }
                    }
                }
                is PanResult.NeedLogin -> {
                    Text("需要登录", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        current.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = onManageAccounts) { Text("去登录网盘账号") }
                }
                is PanResult.Failure -> {
                    Text("解析失败", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        current.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("网盘解析错误", current.message))
                        Toast.makeText(context, "错误信息已复制", Toast.LENGTH_SHORT).show()
                    }) { Text("复制错误信息") }
                }
            }
        }
    }
}
