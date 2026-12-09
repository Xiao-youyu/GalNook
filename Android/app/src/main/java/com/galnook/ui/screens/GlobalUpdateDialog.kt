package com.galnook.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.galnook.ui.GalViewModel
import com.galnook.ui.UpdateState
import java.util.Locale

/**
 * 全局更新弹窗：不管在哪个页面，检测到新版本都直接提示，不再只限「关于」页。
 * 已是最新版本时只显示「关闭」，不出现下载入口。
 */
@Composable
fun GlobalUpdateDialog(vm: GalViewModel, state: UpdateState) {
    if (!state.show) return
    val context = LocalContext.current
    val info = state.info
    if (!state.hasUpdate) {
        AlertDialog(
            onDismissRequest = { vm.dismissUpdate() },
            title = { Text("已是最新版本") },
            text = {
                Text(
                    "当前版本 " + com.galnook.BuildConfig.VERSION_NAME + "，没有更新的版本可用。",
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            confirmButton = { TextButton(onClick = { vm.dismissUpdate() }) { Text("关闭") } },
        )
        return
    }
    AlertDialog(
        onDismissRequest = { vm.dismissUpdate() },
        title = { Text("发现新版本 " + (info?.tag ?: info?.version ?: "")) },
        text = {
            Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                Text(
                    "发布时间：" + (info?.publishedAt?.take(10) ?: "未知"),
                    style = MaterialTheme.typography.labelSmall,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    info?.body?.ifBlank { "这个版本没有写更新说明。" } ?: "",
                    style = MaterialTheme.typography.bodySmall,
                )
                if (state.downloading || state.downloaded) {
                    Spacer(Modifier.height(10.dp))
                    val percent = if (state.progress >= 0) "${state.progress}%" else "下载中"
                    val mb = String.format(Locale.CHINA, "%.1f MB", state.downloadedBytes / 1024f / 1024f)
                    val total = if (state.totalBytes > 0) String.format(Locale.CHINA, " / %.1f MB", state.totalBytes / 1024f / 1024f) else ""
                    Text("$percent · $mb$total", style = MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.height(6.dp))
                    if (state.progress >= 0) {
                        LinearProgressIndicator(progress = { state.progress / 100f }, modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
                if (state.installing) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "已拉起系统安装器，按提示安装即可覆盖当前版本。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (!state.error.isNullOrBlank() && !state.downloading) {
                    Spacer(Modifier.height(8.dp))
                    Text(state.error ?: "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !state.downloading,
                onClick = {
                    val saved = state.savedPath
                    if (saved != null && !state.installing) {
                        runCatching { vm.installApk(context, saved) }
                    } else {
                        vm.downloadUpdate(context)
                    }
                },
            ) {
                Text(
                    when {
                        state.downloading -> if (state.progress >= 0) "下载中 ${state.progress}%" else "下载中…"
                        state.savedPath != null -> "安装"
                        else -> "应用内下载"
                    },
                )
            }
        },
        dismissButton = {
            Row {
                info?.pageUrl?.let { url ->
                    TextButton(onClick = {
                        runCatching {
                            context.startActivity(
                                android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    }) { Text("浏览器打开") }
                }
                if (!state.downloading) {
                    TextButton(onClick = { vm.skipUpdateVersion() }) { Text("跳过此版本") }
                }
                TextButton(onClick = { vm.dismissUpdate() }) { Text("关闭") }
            }
        },
    )
}
