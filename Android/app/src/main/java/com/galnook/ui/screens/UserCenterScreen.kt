package com.galnook.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.SimCardDownload
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.widget.Toast
import coil3.compose.AsyncImage
import io.github.jan.supabase.auth.auth
import com.galnook.data.CloudFiles
import com.galnook.data.SupabaseAuth
import com.galnook.ui.GalViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 用户中心（登录用户点「我的」页信息卡片进入；未登录仍是原弹窗）。
 * 本页只做三件事：账号信息卡（右侧退出登录图标）+ 三个入口（我的资源 / 上传资源 / 资源下载），
 * 实际功能分别进 MyFilesScreen 与 UploadScreen。资源存 R2（经 Worker），
 * 不出现在任何公共界面，只靠口令或分享内容流转。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserCenterScreen(
    vm: GalViewModel,
    onBack: () -> Unit,
    onSignedOut: () -> Unit,
    onOpenFiles: () -> Unit,
    onOpenUpload: () -> Unit,
    onOpenDownload: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var signingOut by remember { mutableStateOf(false) }
    val avatar = remember { SupabaseAuth.avatarUrl() }
    val name = remember {
        SupabaseAuth.client?.auth?.currentUserOrNull()?.userMetadata
            ?.get("nickname")?.let { it as? kotlinx.serialization.json.JsonPrimitive }?.content
            ?.takeIf { it.isNotBlank() } ?: vm.profile.value.userName
    }
    val email = remember { SupabaseAuth.userEmail() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("用户中心", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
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
                .padding(horizontal = 16.dp),
        ) {
            // 账号信息卡：布局与「我的」页一致，中间右侧是退出登录图标。
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface) {
                        if (avatar != null) {
                            AsyncImage(
                                model = avatar,
                                contentDescription = null,
                                modifier = Modifier.size(56.dp).clip(CircleShape),
                            )
                        } else {
                            Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    name.take(1).ifBlank { "本" },
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            email ?: "云账号",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    // 退出登录：图标按钮，点击即退出（网络撤销失败也清本地会话）。
                    IconButton(
                        onClick = {
                            if (signingOut) return@IconButton
                            signingOut = true
                            scope.launch {
                                // 撤销服务端会话失败不阻断退出：本地令牌必须清掉。
                                runCatching { SupabaseAuth.signOut() }
                                runCatching { SupabaseAuth.clearLocalSession() }
                                Toast.makeText(context, "已退出登录", Toast.LENGTH_SHORT).show()
                                signingOut = false
                                onSignedOut()
                            }
                        },
                        enabled = !signingOut,
                    ) {
                        if (signingOut) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Logout, contentDescription = "退出登录")
                        }
                    }
                }
            }

            // 功能入口：圆角方框内两个图标+文字。
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            ) {
                Column(Modifier.padding(vertical = 4.dp)) {
                    HubEntry(Icons.Rounded.Folder, "我的资源", "查看、分享、下载与删除你上传的云端资源", onOpenFiles)
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHigh)
                    HubEntry(Icons.Rounded.CloudUpload, "上传资源", "选一个文件传进你的云端空间", onOpenUpload)
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHigh)
                    HubEntry(Icons.Rounded.SimCardDownload, "资源下载", "输入别人给的口令，直接兑换下载", onOpenDownload)
                }
            }

            Text(
                "资源不在任何公共界面出现，只通过口令（24 小时）或复制内容（7 天）分享给别人。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp),
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun HubEntry(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 我的资源：列表 + 分享两通道 + 口令兑换 + 删除。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyFilesScreen(vm: GalViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var files by remember { mutableStateOf<List<CloudFiles.CloudFile>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var shareTarget by remember { mutableStateOf<CloudFiles.CloudFile?>(null) }
    var shareResult by remember { mutableStateOf<Pair<String, String>?>(null) }
    var deleteTarget by remember { mutableStateOf<CloudFiles.CloudFile?>(null) }
    var menuFor by remember { mutableStateOf<CloudFiles.CloudFile?>(null) }
    var renameTarget by remember { mutableStateOf<CloudFiles.CloudFile?>(null) }
    var renameText by remember { mutableStateOf("") }
    var renaming by remember { mutableStateOf(false) }

    fun refresh() {
        scope.launch {
            loading = true
            runCatching { CloudFiles.list() }
                .onSuccess { files = it; errorText = null }
                .onFailure { e -> errorText = e.message }
            loading = false
        }
    }
    LaunchedEffect(Unit) { refresh() }

    fun download(file: CloudFiles.CloudFile) {
        scope.launch {
            runCatching { cloudDownloadUrl(file.id) }
                .onSuccess { r ->
                    val ok = vm.enqueueDownload(r.first, r.second)
                    Toast.makeText(
                        context,
                        if (ok) "已加入下载管理" else "加入下载管理失败，稍后再试",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
                .onFailure { e -> errorText = e.message }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("我的资源", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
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
                .padding(horizontal = 16.dp),
        ) {
            if (loading) {
                Box(Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (files.isEmpty()) {
                Text(
                    "还没有资源。去「上传资源」把文件传进你的云端空间。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                )
            } else {
                files.forEach { file ->
                    ListItem(
                        headlineContent = { Text(file.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text("${formatSize(file.size)} · ${formatDate(file.createdAt)}") },
                        leadingContent = {
                            Icon(Icons.Rounded.InsertDriveFile, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        },
                        trailingContent = {
                            IconButton(onClick = { menuFor = file }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "更多操作")
                            }
                            DropdownMenu(expanded = menuFor == file, onDismissRequest = { menuFor = null }) {
                                DropdownMenuItem(
                                    text = { Text("重命名") },
                                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                    onClick = { menuFor = null; renameTarget = file; renameText = file.name },
                                )
                                DropdownMenuItem(
                                    text = { Text("分享") },
                                    leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                                    onClick = { menuFor = null; shareTarget = file },
                                )
                                DropdownMenuItem(
                                    text = { Text("下载") },
                                    leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                                    onClick = { menuFor = null; download(file) },
                                )
                                DropdownMenuItem(
                                    text = { Text("删除") },
                                    leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                                    onClick = { menuFor = null; deleteTarget = file },
                                )
                            }
                        },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerLow)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (shareTarget != null) {
        ModalBottomSheet(onDismissRequest = { shareTarget = null; shareResult = null }) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(
                    "分享「${shareTarget!!.name}」",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(12.dp))
                if (shareResult == null) {
                    Button(
                        onClick = {
                            scope.launch {
                                runCatching { CloudFiles.share(shareTarget!!.id, "code") }
                                    .onSuccess { shareResult = "code" to it.token }
                                    .onFailure { e -> errorText = e.message }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("口令分享（24 小时有效）") }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                runCatching { CloudFiles.share(shareTarget!!.id, "link") }
                                    .onSuccess {
                                        clipboard.setText(AnnotatedString(CloudFiles.shareText(shareTarget!!.name, it.token)))
                                        Toast.makeText(context, "分享内容已复制，发给朋友即可", Toast.LENGTH_SHORT).show()
                                        shareTarget = null
                                    }
                                    .onFailure { e -> errorText = e.message }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("复制内容分享（7 天有效）") }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "口令：对方登录后进用户中心输入口令即可下载。\n复制内容：对方复制后打开 GalNook 会弹窗询问是否下载，无需登录。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    val (kind, token) = shareResult!!
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(
                                if (kind == "code") "口令（24 小时内有效）" else "分享内容（7 天内有效）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(token, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            clipboard.setText(AnnotatedString(token))
                            Toast.makeText(context, "已复制", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("复制") }
                    Spacer(Modifier.height(8.dp))
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("删除资源") },
            text = { Text("确定从云端删除「${deleteTarget!!.name}」吗？已发出的口令和分享内容也会一并失效。") },
            confirmButton = {
                TextButton(onClick = {
                    val target = deleteTarget!!
                    deleteTarget = null
                    scope.launch {
                        runCatching { CloudFiles.delete(target.id) }
                            .onSuccess {
                                Toast.makeText(context, "已删除", Toast.LENGTH_SHORT).show()
                                refresh()
                            }
                            .onFailure { e -> errorText = e.message }
                    }
                }) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("取消") } },
        )
    }

    renameTarget?.let { target ->
        RenameDialog(
            target = target,
            initial = renameText,
            busy = renaming,
            onDismiss = { renameTarget = null },
            onConfirm = { newName ->
                scope.launch {
                    renaming = true
                    runCatching { CloudFiles.rename(target.id, newName) }
                        .onSuccess {
                            Toast.makeText(context, "已重命名", Toast.LENGTH_SHORT).show()
                            renameTarget = null
                            refresh()
                        }
                        .onFailure { e -> errorText = e.message }
                    renaming = false
                }
            },
        )
    }

    if (errorText != null) {
        AlertDialog(
            onDismissRequest = { errorText = null },
            title = { Text("出错了") },
            text = { Text(errorText ?: "") },
            confirmButton = {
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(errorText ?: ""))
                    Toast.makeText(context, "错误信息已复制", Toast.LENGTH_SHORT).show()
                }) { Text("复制") }
            },
            dismissButton = { TextButton(onClick = { errorText = null }) { Text("关闭") } },
        )
    }
}

/** 上传资源：选文件 → 分片上传 → 进度。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UploadScreen(vm: GalViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var uploading by remember { mutableStateOf(false) }
    var uploadProgress by remember { mutableStateOf(0f) }
    var uploadName by remember { mutableStateOf<String?>(null) }
    var recent by remember { mutableStateOf<List<CloudFiles.CloudFile>>(emptyList()) }
    var errorText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        runCatching { CloudFiles.list() }.onSuccess { recent = it }
    }

    val uploadLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            uploading = true
            uploadProgress = 0f
            runCatching { CloudFiles.upload(context, uri) { p -> uploadProgress = p } }
                .onSuccess {
                    uploadName = it.name
                    runCatching { CloudFiles.list() }.onSuccess { recent = it }
                    Toast.makeText(context, "已上传到云端空间", Toast.LENGTH_SHORT).show()
                }
                .onFailure { e -> errorText = e.message }
            uploading = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("上传资源", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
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
                .padding(horizontal = 16.dp),
        ) {
            // 顶部说明卡
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            ) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface) {
                        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.CloudUpload,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text("上传到云端空间", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "分片直传，断点安全，只有你能管理",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            Button(
                onClick = { uploadLauncher.launch("*/*") },
                enabled = !uploading,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (uploading) "上传中…" else "选择文件并上传", style = MaterialTheme.typography.titleMedium)
            }

            if (uploading) {
                Spacer(Modifier.height(16.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.fillMaxWidth().padding(14.dp)) {
                        Text(
                            uploadName ?: "正在读取文件…",
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(progress = { uploadProgress }, modifier = Modifier.fillMaxWidth())
                        Text(
                            "${"%.0f".format(uploadProgress * 100)}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }

            // 最近上传
            if (recent.isNotEmpty()) {
                Spacer(Modifier.height(24.dp))
                Text("最近上传", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                recent.take(3).forEach { file ->
                    ListItem(
                        headlineContent = { Text(file.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text("${formatSize(file.size)} · ${formatDate(file.createdAt)}") },
                        leadingContent = {
                            Icon(Icons.Rounded.InsertDriveFile, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        },
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (errorText != null) {
        AlertDialog(
            onDismissRequest = { errorText = null },
            title = { Text("出错了") },
            text = { Text(errorText ?: "") },
            confirmButton = {
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(errorText ?: ""))
                    Toast.makeText(context, "错误信息已复制", Toast.LENGTH_SHORT).show()
                }) { Text("复制") }
            },
            dismissButton = { TextButton(onClick = { errorText = null }) { Text("关闭") } },
        )
    }
}

/** 重命名：只改云端元数据里的文件名，R2 对象键不动，分享与下载显示都会跟着变。 */
@Composable
private fun RenameDialog(
    target: CloudFiles.CloudFile,
    initial: String,
    busy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember(target.id) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("重命名") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(120) },
                label = { Text("文件名") },
                singleLine = true,
                enabled = !busy,
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text.trim()) }, enabled = !busy && text.trim().isNotBlank() && text.trim() != target.name) {
                if (busy) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                else Text("保存")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/** 资源下载：输入别人给的口令（GALN-XXXXXXXX，24 小时有效），兑换后直接进下载管理。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RedeemScreen(vm: GalViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var redeeming by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("资源下载", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            ) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface) {
                        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.SimCardDownload,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text("口令兑换", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "对方在「我的资源」里生成的口令，24 小时内有效",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = code,
                onValueChange = { code = it.uppercase().trim() },
                label = { Text("输入口令") },
                placeholder = { Text("GALN-XXXXXXXX") },
                singleLine = true,
                enabled = !redeeming,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    scope.launch {
                        redeeming = true
                        runCatching { CloudFiles.redeem(code) }
                            .onSuccess { r ->
                                val ok = vm.enqueueDownload(r.name, r.url)
                                Toast.makeText(
                                    context,
                                    if (ok) "已加入下载管理" else "加入下载管理失败，稍后再试",
                                    Toast.LENGTH_SHORT,
                                ).show()
                                code = ""
                            }
                            .onFailure { e -> errorText = e.message }
                        redeeming = false
                    }
                },
                enabled = !redeeming && code.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                if (redeeming) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text("兑换下载", style = MaterialTheme.typography.titleMedium)
            }
            Text(
                "兑换成功后资源会出现在下载管理里，可暂停、继续与查看进度。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
    }

    if (errorText != null) {
        AlertDialog(
            onDismissRequest = { errorText = null },
            title = { Text("出错了") },
            text = { Text(errorText ?: "") },
            confirmButton = {
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(errorText ?: ""))
                    Toast.makeText(context, "错误信息已复制", Toast.LENGTH_SHORT).show()
                }) { Text("复制") }
            },
            dismissButton = { TextButton(onClick = { errorText = null }) { Text("关闭") } },
        )
    }
}

/** 所有者下载：向 Worker 要一个 1 小时有效的直下地址。 */
private suspend fun cloudDownloadUrl(fileId: String): Pair<String, String> =
    com.galnook.data.CloudFiles.ownerDownload(fileId)

private fun formatSize(bytes: Long): String = when {
    bytes >= 1 shl 30 -> "%.1f GB".format(bytes.toDouble() / (1 shl 30))
    bytes >= 1 shl 20 -> "%.1f MB".format(bytes.toDouble() / (1 shl 20))
    bytes >= 1 shl 10 -> "%.1f KB".format(bytes.toDouble() / (1 shl 10))
    else -> "$bytes B"
}

private fun formatDate(ts: Long): String =
    if (ts <= 0) "" else SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(ts))

/**
 * 启动剪贴板识别：复制内容分享（GNSHARE- 开头的分享码）无论是否登录，
 * 打开 APP 就弹窗询问是否下载对应资源。同一分享码只询问一次（记录在本机）。
 */
@Composable
fun ShareClipboardHost(vm: GalViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var offer by remember { mutableStateOf<Pair<String, String>?>(null) } // (分享码, 文件名)

    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(1800)
        val base = SupabaseAuth.cloudBase() ?: return@LaunchedEffect
        val cm = context.getSystemService(android.content.ClipboardManager::class.java) ?: return@LaunchedEffect
        val text = runCatching {
            cm.primaryClip?.getItemAt(0)?.text?.toString()
        }.getOrNull() ?: return@LaunchedEffect
        val token = CloudFiles.extractToken(text) ?: return@LaunchedEffect
        val prefs = context.getSharedPreferences("galnook.clip", android.content.Context.MODE_PRIVATE)
        if (prefs.getString("last", null) == token) return@LaunchedEffect
        prefs.edit().putString("last", token).apply()
        runCatching { CloudFiles.clipboardInfo(token) }
            .onSuccess { (name, _) -> offer = token to name }
            .onFailure { /* 分享码失效就静默跳过，不打扰 */ }
    }

    offer?.let { (token, name) ->
        AlertDialog(
            onDismissRequest = { offer = null },
            title = { Text("发现分享内容") },
            text = { Text("检测到你复制的分享内容，是否下载资源「$name」？") },
            confirmButton = {
                TextButton(onClick = {
                    offer = null
                    scope.launch {
                        runCatching {
                            val url = "${SupabaseAuth.cloudBase()}/files/dl/$token"
                            vm.enqueueDownload(name, url) to url
                        }.onSuccess { (ok, _) ->
                            android.widget.Toast.makeText(
                                context,
                                if (ok) "已加入下载管理" else "加入下载管理失败，稍后再试",
                                android.widget.Toast.LENGTH_SHORT,
                            ).show()
                        }.onFailure {
                            android.widget.Toast.makeText(
                                context,
                                "下载失败：${it.message}",
                                android.widget.Toast.LENGTH_LONG,
                            ).show()
                        }
                    }
                }) { Text("下载") }
            },
            dismissButton = { TextButton(onClick = { offer = null }) { Text("取消") } },
        )
    }
}
