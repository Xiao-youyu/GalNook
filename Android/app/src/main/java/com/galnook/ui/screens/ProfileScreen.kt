package com.galnook.ui.screens

import android.widget.Toast
import kotlinx.coroutines.launch
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VerifiedUser
import com.galnook.core.PlayState
import com.galnook.core.WorkSummary
import com.galnook.ui.GalViewModel
import com.galnook.ui.components.CoverImage
import com.galnook.ui.components.EmptyState
import com.galnook.ui.components.RatingRow

private val tabs = listOf(
    PlayState.PLAYED to "已玩",
    PlayState.PLAYING to "在玩",
    PlayState.DROPPED to "弃坑",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(vm: GalViewModel, onOpenWork: (String) -> Unit, onOpenSettings: () -> Unit, onOpenAuth: () -> Unit, onOpenUserCenter: () -> Unit) {
    val state by vm.profile.collectAsState()
    val settings by vm.settingsState.collectAsState()
    val context = LocalContext.current
    var selectedTab by remember { mutableStateOf(0) }
    var searchGalUrl by remember { mutableStateOf(settings.searchGalBaseUrl) }
    var newApiUrl by remember { mutableStateOf("") }
    val avatarLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val path = runCatching {
                val dir = java.io.File(context.filesDir, "avatar").apply { mkdirs() }
                val target = java.io.File(dir, "avatar_${System.currentTimeMillis()}.jpg")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                }
                target.absolutePath
            }.getOrNull()
            if (path != null) {
                vm.setAvatar(path)
                Toast.makeText(context, "头像已更新", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "头像保存失败，换个图片再试", Toast.LENGTH_LONG).show()
            }
        }
    }
    var showNameDialog by remember { mutableStateOf(false) }
    var showUserList by remember { mutableStateOf(false) }
    var nameDraft by remember { mutableStateOf("") }
    var showNsfwWarning by remember { mutableStateOf(false) }
    var nsfwCountdown by remember { mutableStateOf(3) }
    // 弹窗打开后倒计时 3 秒，期间确认与取消都不可点，也不能点外部关闭。
    LaunchedEffect(showNsfwWarning) {
        if (showNsfwWarning) {
            nsfwCountdown = 3
            while (nsfwCountdown > 0) {
                kotlinx.coroutines.delay(1000)
                nsfwCountdown--
            }
        }
    }
    if (showUserList) {
        UserListDialog(
            userName = state.userName,
            avatarPath = state.avatarPath,
            onDismiss = { showUserList = false },
            onOpenAuth = onOpenAuth,
            onSignedOut = { vm.refreshProfile() },
        )
    }
    if (showNameDialog) {
        AlertDialog(
            onDismissRequest = { showNameDialog = false },
            title = { Text("修改显示名") },
            text = {
                Column {
                    OutlinedTextField(
                        value = nameDraft,
                        onValueChange = { nameDraft = it.take(24) },
                        label = { Text("显示名") },
                        singleLine = true,
                        supportingText = { Text("只在本机显示，最多 24 个字；留空会恢复为「本地用户」。") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.setUserName(nameDraft)
                    showNameDialog = false
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showNameDialog = false }) { Text("取消") }
            },
        )
    }
    if (showNsfwWarning) {
        AlertDialog(
            onDismissRequest = { if (nsfwCountdown == 0) showNsfwWarning = false },
            title = { Text("开启 R18 内容") },
            text = {
                Column {
                    Text("开启后会显示包含成人向、性描写或暴力等敏感题材的作品与封面，这类内容可能影响身心健康，请自行判断是否继续。")
                    Spacer(Modifier.height(12.dp))
                    Text(
                        if (nsfwCountdown > 0) "请先读完提醒，${nsfwCountdown} 秒后才可确认" else "已阅读提醒，可以确认开启",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.setNsfw(true)
                        showNsfwWarning = false
                    },
                    enabled = nsfwCountdown == 0,
                ) {
                    Text(if (nsfwCountdown > 0) "请稍候（${nsfwCountdown}s）" else "我已了解，开启")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNsfwWarning = false }) {
                    Text("取消")
                }
            },
        )
    }
    var showSettings by remember { mutableStateOf(false) }

    var apiUrl by remember(settings.apiBaseUrl) { mutableStateOf(settings.apiBaseUrl) }
    var ymId by remember(settings.ymgalClientId) { mutableStateOf(settings.ymgalClientId) }

    LaunchedEffect(Unit) { vm.refreshProfile(scanInstalled = true) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (text.isNullOrBlank()) {
                Toast.makeText(context, "读取失败：文件是空的或不可读", Toast.LENGTH_LONG).show()
            } else {
                val count = vm.importJson(text)
                Toast.makeText(context, "已导入 $count 条作品记录", Toast.LENGTH_LONG).show()
                vm.refreshProfile()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("我的", style = MaterialTheme.typography.titleLarge) },
                actions = {
                    // 右上角用图标而不是「设置」两个字，和系统应用一致。
                    androidx.compose.material3.IconButton(onClick = onOpenSettings) {
                        androidx.compose.material3.Icon(
                            androidx.compose.material.icons.Icons.Rounded.Settings,
                            contentDescription = "设置",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
                ProfileHeader(
                    userName = state.userName,
                    avatarPath = state.avatarPath,
                    onPickAvatar = { avatarLauncher.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    favorites = state.favorites,
                    played = state.played,
                    reviews = state.reviews,
                    onEditName = {
                        nameDraft = state.cloudName ?: state.userName
                        showNameDialog = true
                    },
                    onOpenUsers = { showUserList = true },
                    onOpenUserCenter = onOpenUserCenter,
                    cloudName = state.cloudName,
                    cloudAvatarUrl = state.cloudAvatarUrl,
                )
                TabRow(selectedTabIndex = selectedTab) {
                    tabs.forEachIndexed { index, (_, label) ->
                        Tab(
                            selected = selectedTab == index,
                            onClick = {
                                selectedTab = index
                                vm.selectProfileTab(tabs[index].first)
                            },
                            text = { Text(label) },
                        )
                    }
                }
                if (state.entries.isEmpty()) {
                    EmptyState("这里还是空的", "在作品详情页点收藏或设置游玩状态，就会出现在这里。")
                } else {
                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(state.entries, key = { it.first.id }) { (work, record) ->
                            CollectionRow(work, record.state.label + if (record.favorite) " · 已收藏" else "", record.score) {
                                onOpenWork(work.id)
                            }
                        }
                    }
                }
            }
        }
    }

@Composable
private fun SettingRow(title: String, subtitle: String, control: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        control()
    }
}

@Composable
private fun ProfileHeader(
    userName: String,
    avatarPath: String?,
    onPickAvatar: () -> Unit,
    favorites: Int,
    played: Int,
    reviews: Int,
    onEditName: () -> Unit,
    onOpenUsers: () -> Unit,
    onOpenUserCenter: () -> Unit = {},
    cloudName: String? = null,
    cloudAvatarUrl: String? = null,
) {
    Card(
        // 登录用户进全新用户中心；本地用户（未登录）维持用户列表弹窗。
        onClick = { if (com.galnook.data.SupabaseAuth.isSignedIn()) onOpenUserCenter() else onOpenUsers() },
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable(onClick = onPickAvatar),
                contentAlignment = Alignment.Center,
            ) {
                if (cloudAvatarUrl != null) {
                    coil3.compose.AsyncImage(
                        model = cloudAvatarUrl,
                        contentDescription = "头像",
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else if (avatarPath != null) {
                    coil3.compose.AsyncImage(
                        model = java.io.File(avatarPath),
                        contentDescription = "头像",
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        (cloudName ?: userName).take(1).ifBlank { "本" },
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable(onClick = onEditName),
                ) {
                    Text(cloudName ?: userName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "点击修改",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "收藏 $favorites · 已玩 $played · 评论 $reviews",
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

@Composable
private fun CollectionRow(work: WorkSummary, stateLabel: String, score: Double?, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            CoverImage(
                url = work.coverUrl,
                modifier = Modifier.size(width = 56.dp, height = 74.dp),
                contentDescription = work.title,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    work.titleZh ?: work.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(stateLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                score?.let {
                    Text("我的评分 ${"%.1f".format(it)}", style = MaterialTheme.typography.labelSmall)
                }
                Spacer(Modifier.height(4.dp))
                RatingRow(work.ratings)
            }
        }
    }
}

/**
 * 用户列表弹窗：本地用户 + 云账号。右上角加号进入登录/注册。
 */
@Composable
private fun UserListDialog(
    userName: String,
    avatarPath: String?,
    onDismiss: () -> Unit,
    onOpenAuth: () -> Unit,
    onSignedOut: () -> Unit,
) {
    val authRevision = com.galnook.data.SupabaseAuth.revision
    val authStatus = remember(authRevision) { com.galnook.data.SupabaseAuth.statusFlow }
    val st by (authStatus ?: remember { kotlinx.coroutines.flow.MutableStateFlow(io.github.jan.supabase.auth.status.SessionStatus.NotAuthenticated() as io.github.jan.supabase.auth.status.SessionStatus) }).collectAsState()
    val loggedIn = st is io.github.jan.supabase.auth.status.SessionStatus.Authenticated
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("用户", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = { onDismiss(); onOpenAuth() }) {
                    androidx.compose.material3.Icon(
                        androidx.compose.material.icons.Icons.Rounded.Add,
                        contentDescription = "添加账号（登录 / 注册）",
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                UserRow(
                    avatarPath = avatarPath,
                    name = userName,
                    subtitle = "本机资料 · 头像和名字只存在这台手机上",
                    onClick = onDismiss,
                )
                if (loggedIn) {
                    UserRow(
                        avatarPath = null,
                        avatarUrl = com.galnook.data.SupabaseAuth.avatarUrl(),
                        name = com.galnook.data.SupabaseAuth.displayName() ?: "云账号",
                        subtitle = com.galnook.data.SupabaseAuth.email() ?: "Supabase",
                        onClick = onDismiss,
                        trailing = {
                            TextButton(onClick = {
                                kotlinx.coroutines.MainScope().launch {
                                    com.galnook.data.SupabaseAuth.signOut()
                                    onSignedOut()
                                    Toast.makeText(context, "已退出登录", Toast.LENGTH_SHORT).show()
                                }
                            }) { Text("退出") }
                        },
                    )
                } else {
                    Text(
                        "云账号未登录：点右上角 + 登录或注册",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        },
    )
}

@Composable
private fun UserRow(
    avatarPath: String?,
    name: String,
    subtitle: String,
    onClick: () -> Unit,
    avatarUrl: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            when {
                avatarUrl != null -> coil3.compose.AsyncImage(
                    model = avatarUrl,
                    contentDescription = "头像",
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                avatarPath != null -> coil3.compose.AsyncImage(
                    model = java.io.File(avatarPath),
                    contentDescription = "头像",
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                else -> androidx.compose.material3.Icon(
                    androidx.compose.material.icons.Icons.Rounded.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (trailing != null) trailing()
    }
}
