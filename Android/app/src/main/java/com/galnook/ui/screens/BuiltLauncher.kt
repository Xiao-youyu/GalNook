package com.galnook.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * GalBuilt 是独立的本地模式应用（com.galbilt），GalNook 只负责打开或引导安装。
 * 未安装时弹窗下载发行版 APK，下载完直接拉起系统安装器。
 */
object BuiltInstaller {
    const val PACKAGE = "com.galbilt"

    /** 发行版直链，按顺序尝试。 */
    val URLS = listOf(
        "https://github.com/Xiao-youyu/GalBuild/releases/latest/download/GalBuilt.apk",
        "https://github.com/Xiao-youyu/GalBuild/releases/latest/download/app-release.apk",
        "https://github.com/Xiao-youyu/GalBuild/releases/latest/download/built-release.apk",
    )

    fun isInstalled(context: Context): Boolean = runCatching {
        context.packageManager.getLaunchIntentForPackage(PACKAGE) != null
    }.getOrDefault(false)

    /** 已安装则直接打开；返回是否成功打开。 */
    fun open(context: Context): Boolean {
        val intent = runCatching { context.packageManager.getLaunchIntentForPackage(PACKAGE) }.getOrNull()
            ?: return false
        return runCatching {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
    }

    /** 下载发行版 APK 到缓存目录，带进度；失败换下一个地址。 */
    suspend fun download(context: Context, onProgress: (Int) -> Unit): Result<File> = withContext(Dispatchers.IO) {
        var last: Throwable? = null
        URLS.forEach { url ->
            val result = runCatching {
                val target = File(context.cacheDir, "GalBuilt.apk")
                if (target.exists()) target.delete()
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 60_000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "GalNook/${com.galnook.BuildConfig.VERSION_NAME} (Android)")
                }
                val total = conn.contentLengthLong
                conn.inputStream.use { input ->
                    target.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var read: Int
                        var written = 0L
                        while (input.read(buffer).also { read = it } > 0) {
                            output.write(buffer, 0, read)
                            written += read
                            if (total > 0) onProgress(((written * 100) / total).toInt().coerceIn(0, 100))
                        }
                    }
                }
                if (target.length() < 1_000_000) error("下载到的文件不完整（${target.length()} 字节）")
                target
            }
            result.onSuccess { return@withContext Result.success(it) }
            last = result.exceptionOrNull()
            onProgress(0)
        }
        Result.failure(last ?: IllegalStateException("下载失败"))
    }

    /** 拉起系统安装器。 */
    fun install(context: Context, apk: File): String? = runCatching {
        val uri = androidx.core.content.FileProvider.getUriForFile(
            context,
            context.packageName + ".fileprovider",
            apk,
        )
        context.startActivity(
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )
        null
    }.getOrElse { it.message ?: it.javaClass.simpleName }
}

/** 未安装 GalBuilt 时的下载弹窗。 */
@Composable
fun BuiltLauncherDialog(onDismiss: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!downloading) onDismiss() },
        title = { Text("需要安装 GalBuilt") },
        text = {
            Column {
                Text(
                    "本地模式已经拆成独立应用 GalBuilt，扫描、引擎识别、游玩时长都在里面，和 GalNook 分开安装、分开更新。",
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "点下面的按钮会从 GalBuild 的发行版下载安装包，下载完自动打开系统安装界面。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (downloading) {
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    Text("正在下载 $progress%", style = MaterialTheme.typography.labelSmall)
                }
                val message = error
                if (message != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(message, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !downloading,
                onClick = {
                    if (BuiltInstaller.isInstalled(context) && BuiltInstaller.open(context)) {
                        onDismiss()
                        return@TextButton
                    }
                    downloading = true
                    error = null
                    scope.launch {
                        BuiltInstaller.download(context) { progress = it }
                            .onSuccess { apk ->
                                downloading = false
                                val installError = BuiltInstaller.install(context, apk)
                                if (installError == null) onDismiss() else error = "打开安装器失败：$installError"
                            }
                            .onFailure {
                                downloading = false
                                error = "下载失败（${it.javaClass.simpleName}）：${it.message ?: "未知错误"}"
                            }
                    }
                },
            ) {
                Text(if (downloading) "下载中…" else "下载并安装")
            }
        },
        dismissButton = {
            if (error != null) {
                TextButton(onClick = { clipboard.setText(AnnotatedString(error.orEmpty())) }) { Text("复制错误") }
            }
            TextButton(onClick = onDismiss, enabled = !downloading) { Text("取消") }
        },
    )
}
