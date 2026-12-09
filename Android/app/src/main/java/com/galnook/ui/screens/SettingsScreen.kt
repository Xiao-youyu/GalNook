package com.galnook.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import kotlinx.coroutines.launch
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.galnook.ui.GalViewModel

/** 一级：设置入口列表（独立页面，不带底部导航）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    vm: GalViewModel,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
) {
    val settings by vm.settingsState.collectAsState()
    val appContext = androidx.compose.ui.platform.LocalContext.current
    var showBuiltLauncher by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var rewardOpen by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("设置") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, contentDescription = "返回") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            SettingsItem("外观", "动态取色（莫奈取色）与深色模式") { onOpen("settings/appearance") }
            SettingsItem("内容", "R18 内容开关、优先加载与仅加载 SearchGal") { onOpen("settings/content") }
            SettingsItem("通用", "默认软件内访问、自动检查更新、下载重试") {
                onOpen("settings/general")
            }
            SettingsItem("权限", "读取已安装应用、通知等权限的授予状态") { onOpen("settings/permissions") }
            SettingsItem("赞助作者", "觉得好用可以赞助一下，赞助后不会有额外的特殊功能 QAQ") { rewardOpen = true }
            SettingsItem(
                "关于",
                "版本 " + com.galnook.BuildConfig.VERSION_NAME +
                    " · 数据来自 NextMoe / VNDB / 月幕 / CnGal",
            ) { onOpen("settings/about") }
            SettingsItem("特别鸣谢", "致谢为 GalNook 出力的小伙伴") { onOpen("settings/thanks") }
        }
    }

    if (showBuiltLauncher) {
        BuiltLauncherDialog(onDismiss = { showBuiltLauncher = false })
    }
    if (rewardOpen) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { rewardOpen = false },
            title = { Text("赞助作者") },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    Text(
                        "觉得好用可以赞助一下，赞助后不会有额外的特殊功能 QAQ",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(12.dp))
                    androidx.compose.foundation.Image(
                        painter = androidx.compose.ui.res.painterResource(com.galnook.R.drawable.reward_qrcode),
                        contentDescription = "赞赏码",
                        modifier = Modifier.fillMaxWidth(),
                        contentScale = androidx.compose.ui.layout.ContentScale.FillWidth,
                    )
                }
            },
            confirmButton = { TextButton(onClick = { rewardOpen = false }) { Text("关闭") } },
        )
    }
}

@Composable
private fun SettingsItem(title: String, subtitle: String, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null)
        }
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsPage(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, contentDescription = "返回") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)) {
            content()
        }
    }
}

@Composable
fun AppearanceSettingsScreen(vm: GalViewModel, onBack: () -> Unit) {
    val settings by vm.settingsState.collectAsState()
    SettingsPage("外观", onBack) {
        SwitchRow("动态取色（莫奈取色）", "Android 12+ 从壁纸生成配色；关掉用下面的内置配色", settings.dynamicColor) {
            vm.setDynamicColor(it)
        }
        Spacer(Modifier.height(12.dp))
        var paletteMenu by remember { mutableStateOf(false) }
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("内置颜色", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Box {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.clickable { paletteMenu = true }.padding(vertical = 4.dp),
                ) {
                    Box(
                        Modifier
                            .size(12.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                    Text(
                        com.galnook.ui.theme.GalPalettes
                            .getOrElse(settings.paletteIndex) { com.galnook.ui.theme.GalPalettes.first() }
                            .name,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Icon(
                        Icons.Rounded.KeyboardArrowRight,
                        contentDescription = "切换配色",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                DropdownMenu(expanded = paletteMenu, onDismissRequest = { paletteMenu = false }) {
                    com.galnook.ui.theme.GalPalettes.forEachIndexed { index, palette ->
                        DropdownMenuItem(
                            text = { Text(palette.name) },
                            onClick = {
                                vm.setPalette(index)
                                if (settings.dynamicColor) vm.setDynamicColor(false)
                                paletteMenu = false
                            },
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        val followSystem = settings.darkMode !in listOf("light", "dark")
        val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
        SwitchRow(
            "跟随系统外观",
            "打开后随手机的深色设置自动切换",
            followSystem,
        ) { on ->
            vm.setDarkMode(if (on) "system" else if (systemDark) "dark" else "light")
        }
        // 开启深色模式会自动关掉「跟随系统外观」，所以这个开关任何时候都能点。
        SwitchRow(
            "深色模式",
            if (followSystem) "打开会关闭「跟随系统外观」" else "关闭则使用浅色主题",
            settings.darkMode == "dark",
        ) { on ->
            vm.setDarkMode(if (on) "dark" else "light")
        }
        SwitchRow(
            "预测性返回",
            "Android 13+ 返回手势跟随系统动画；关闭后由应用自己处理返回",
            settings.predictiveBack,
        ) { vm.setPredictiveBack(it) }
    }
}

@Composable
fun ContentSettingsScreen(vm: GalViewModel, onBack: () -> Unit) {
    val settings by vm.settingsState.collectAsState()
    val context = LocalContext.current
    // 开启 R18 之前必须过一遍提醒弹窗，确认按钮 3 秒后才可点；关闭不需要确认。
    var showNsfwDialog by remember { mutableStateOf(false) }
    var nsfwCountdown by remember { mutableIntStateOf(3) }
    LaunchedEffect(showNsfwDialog) {
        if (showNsfwDialog) {
            nsfwCountdown = 3
            while (nsfwCountdown > 0) {
                kotlinx.coroutines.delay(1000)
                nsfwCountdown -= 1
            }
        }
    }
    SettingsPage("内容", onBack) {
        Text("下载", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(4.dp))
        SwitchRow("显示 R18 内容", "关闭后请求会过滤 nsfw 作品", settings.nsfw) { on ->
            if (on) showNsfwDialog = true else vm.setNsfw(false)
        }
        Spacer(Modifier.height(18.dp))
        Text("优先加载", style = MaterialTheme.typography.titleSmall)
        Text(
            "「全部」列表前 16 行先放选中的来源；混合则沿用现在的两源混排。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("mix" to "混合", "nextmoe" to "NextMoe", "vndb" to "VNDB").forEach { (value, label) ->
                FilterChip(
                    selected = settings.loadPriority == value,
                    onClick = { vm.setLoadPriority(value) },
                    label = { Text(label) },
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        SwitchRow(
            "仅加载 SearchGal",
            "开启后下载只查设置里的 SearchGal 实例，不再用内置线路补缺",
            settings.onlySearchGal,
        ) { vm.setOnlySearchGal(it) }
    }

    if (showNsfwDialog) {
        AlertDialog(
            onDismissRequest = { showNsfwDialog = false },
            title = { Text("开启 R18 内容") },
            text = {
                Text("R18 作品可能包含成人向描写，长期接触可能影响身心健康。开启后列表与详情会显示这部分内容，随时可以再关掉。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showNsfwDialog = false
                        vm.setNsfw(true)
                    },
                    enabled = nsfwCountdown <= 0,
                ) {
                    Text(if (nsfwCountdown > 0) "请稍候 ${nsfwCountdown}s" else "我已了解，开启")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNsfwDialog = false }) { Text("取消") }
            },
        )
    }
}



@Composable
fun GeneralSettingsScreen(vm: GalViewModel, onBack: () -> Unit) {
    val settings by vm.settingsState.collectAsState()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var showPathDialog by remember { mutableStateOf(false) }
    var pathInput by remember { mutableStateOf(vm.downloadDirPath()) }
    var ymId by remember(settings.ymgalClientId) { mutableStateOf(settings.ymgalClientId) }
    var searchGal by remember(settings.searchGalBaseUrl) { mutableStateOf(settings.searchGalBaseUrl) }
    SettingsPage("通用", onBack) {
        Text("界面", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(4.dp))
        SwitchRow(
            "隐藏状态栏（沉浸顶栏）",
            "默认开启，状态栏向下滑可临时呼出；关掉后顶部恢复系统状态栏",
            settings.hideStatusBar,
        ) { vm.setHideStatusBar(it) }
        Spacer(Modifier.height(18.dp))
        SwitchRow(
            "默认软件内访问",
            "开启后点下载链接直接用应用内浏览器打开，不再弹窗询问",
            settings.openInApp,
        ) { vm.setOpenInApp(it) }
        Spacer(Modifier.height(4.dp))
        SwitchRow(
            "自动检查更新",
            "每次进入应用检查一次新版本；关掉后只能手动在关于页检查",
            settings.autoCheckUpdate,
        ) { vm.setAutoCheckUpdate(it) }
        Spacer(Modifier.height(16.dp))
        Text("下载", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(4.dp))
        SwitchRow(
            "多线程分片下载",
            "默认关闭，所有下载都单线程；开启后支持 Range 的直链按多分片并发，速度更快，断点续传与暂停继续不受影响",
            settings.multiThreadDownload,
        ) { vm.setMultiThreadDownload(it) }
        SwitchRow(
            "大文件仅 Wi-Fi 提示",
            "移动流量下超过 100MB 的下载自动暂停并通知，连接 Wi-Fi 后在下载页点继续，或点「继续」选择用流量下载",
            settings.wifiGuard,
        ) { vm.setWifiGuard(it) }
        if (settings.multiThreadDownload) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("分片并发数", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "每个下载任务同时拉取的分片数量（2–16，默认 8）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    androidx.compose.material3.Slider(
                        value = settings.downloadSegments.toFloat(),
                        onValueChange = { vm.setDownloadSegments(it.toInt()) },
                        valueRange = 2f..16f,
                        steps = 13,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    )
                }
                Text(
                    settings.downloadSegments.toString() + " 片",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("下载路径", style = MaterialTheme.typography.bodyMedium)
                Text(
                    vm.downloadDirPath(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
            TextButton(onClick = { pathInput = vm.downloadDirPath(); showPathDialog = true }) { Text("修改") }
        }
        Spacer(Modifier.height(10.dp))
        SwitchRow(
            "失败后重试检测",
            "某条线路检测失败时再检测一次，达到设定次数才判定不可用",
            settings.downloadRetry,
        ) { vm.setDownloadRetry(it) }
        if (settings.downloadRetry) {
            Text(
                "重试次数",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..5).forEach { count ->
                    FilterChip(
                        selected = settings.downloadRetryCount == count,
                        onClick = { vm.setDownloadRetryCount(count) },
                        label = { Text("$count 次") },
                    )
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Text("数据源", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = ymId,
            onValueChange = { ymId = it },
            label = { Text("月幕 client_id（可空，留空用公共凭证）") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = searchGal,
            onValueChange = { searchGal = it },
            label = { Text("SearchGal 实例地址（2DFan 等资源聚合）") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        Spacer(Modifier.height(12.dp))
        Button(onClick = {
            vm.setYmgalCredentials(ymId, "")
            vm.setSearchGalBaseUrl(searchGal)
            Toast.makeText(ctx, "已保存", Toast.LENGTH_SHORT).show()
        }) { Text("保存") }
        Spacer(Modifier.height(28.dp))
    }
    if (showPathDialog) {
        AlertDialog(
            onDismissRequest = { showPathDialog = false },
            title = { Text("下载路径") },
            text = {
                Column {
                    OutlinedTextField(
                        value = pathInput,
                        onValueChange = { pathInput = it },
                        label = { Text("完整文件夹路径") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "文件夹不存在会自动创建；不可写时自动退回应用私有目录。默认 ${com.galnook.data.DownloadCenter.DEFAULT_DIR}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.setDownloadDir(pathInput)
                    pathInput = vm.downloadDirPath()
                    showPathDialog = false
                    Toast.makeText(ctx, "已保存", Toast.LENGTH_SHORT).show()
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { showPathDialog = false }) { Text("取消") } },
        )
    }
}

@Composable
fun ProxySettingsScreen(vm: GalViewModel, onBack: () -> Unit) {
    val settings by vm.settingsState.collectAsState()
    var newApiUrl by remember { mutableStateOf("") }
    SettingsPage("代理加速", onBack) {
        Text(
            "给 NextMoe 请求换线路。测速会真实请求 works?limit=1 并记录毫秒。",
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = newApiUrl,
                onValueChange = { newApiUrl = it },
                label = { Text("添加线路（https://…）") },
                modifier = Modifier.weight(1f),
                singleLine = true,
            )
            Spacer(Modifier.width(8.dp))
            Button(onClick = {
                vm.addApiCandidate(newApiUrl)
                newApiUrl = ""
            }) { Text("添加") }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { vm.testApiCandidates() }, enabled = !settings.speedTesting) {
                Text(if (settings.speedTesting) "测速中…" else "开始测速")
            }
            Spacer(Modifier.width(8.dp))
            TextButton(onClick = { vm.setApiBase("") }) { Text("恢复官方直连") }
        }
        settings.apiCandidates.forEach { base ->
            val ms = settings.speedResults[base]
            val selected = settings.apiBase.ifBlank { "" } == base
            Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            ) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(base, style = MaterialTheme.typography.labelMedium)
                        Text(
                            when {
                                ms == null -> if (selected) "当前使用 · 未测速" else "未测速"
                                ms < 0 -> "不可用（超时或被拦截）"
                                else -> (if (selected) "当前使用 · " else "") + "${ms}ms"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (ms != null && ms >= 0) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (!selected) TextButton(onClick = { vm.setApiBase(base) }) { Text("使用") }
                    IconButton(onClick = { vm.removeApiCandidate(base) }) {
                        Icon(
                            Icons.Rounded.Delete,
                            contentDescription = "删除这条线路",
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AboutSettingsScreen(vm: GalViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val update by vm.update.collectAsState()
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val info = update.info
    if (update.show) {
        AlertDialog(
            onDismissRequest = { vm.dismissUpdate() },
            title = {
                Text(
                    when {
                        update.checking -> "正在检查更新"
                        update.hasUpdate && info != null -> "发现新版本 ${info.tag}"
                        info != null -> "已是最新版本"
                        else -> "检查更新失败"
                    },
                )
            },
            text = {
                Column(
                    Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                ) {
                    when {
                        update.checking -> Text("正在读取 GitHub Release…")
                        info != null -> {
                            Text("发布时间：${info.publishedAt.take(10)}", style = MaterialTheme.typography.labelSmall)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                info.body.ifBlank { "这个版本没有写更新说明。" },
                                style = MaterialTheme.typography.bodySmall,
                            )
                            if (update.downloaded) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "安装包已交给系统下载，完成后点通知即可安装。",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        else -> Text(update.error ?: "网络不可用，稍后再试。", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                if (update.hasUpdate && info?.apkUrl != null) {
                    TextButton(
                        enabled = !update.downloading,
                        onClick = {
                            val saved = update.savedPath
                            if (saved != null && !update.installing) {
                                runCatching { vm.installApk(context, saved) }
                            } else {
                                vm.downloadUpdate(context)
                            }
                        },
                    ) {
                        Text(
                            when {
                                update.downloading -> "下载中 " + (if (update.progress >= 0) "${update.progress}%" else "…")
                                update.savedPath != null -> "安装"
                                else -> "应用内下载"
                            },
                        )
                    }
                } else if (info != null) {
                    TextButton(onClick = {
                        runCatching {
                            context.startActivity(
                                android.content.Intent(
                                    android.content.Intent.ACTION_VIEW,
                                    android.net.Uri.parse(info.pageUrl),
                                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    }) { Text("浏览器打开") }
                }
            },
            dismissButton = {
                Row {
                    if (update.hasUpdate && info != null && info.apkUrl != null) {
                        TextButton(onClick = {
                            runCatching {
                                context.startActivity(
                                    android.content.Intent(
                                        android.content.Intent.ACTION_VIEW,
                                        android.net.Uri.parse(info.pageUrl),
                                    ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }
                        }) { Text("浏览器打开") }
                    }
                    TextButton(onClick = { vm.dismissUpdate() }) { Text("关闭") }
                }
            },
        )
    }

    SettingsPage("关于", onBack) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        ) {
            Column(Modifier.padding(16.dp)) {
                Text("GalNook", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(4.dp))
                Text(
                    com.galnook.BuildConfig.VERSION_NAME + " · versionCode " + com.galnook.BuildConfig.VERSION_CODE +
                        " · 包名 " + context.packageName,
                    style = MaterialTheme.typography.labelMedium,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Galgame 作品库、攻略路线与个人游玩记录。只做信息索引与展示，不提供、不托管、不传播任何游戏本体或补丁文件。",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        val groupUrl = "https://qm.qq.com/q/MoM4mBUfeg"
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    runCatching {
                        context.startActivity(
                            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(groupUrl))
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }.onFailure {
                        Toast.makeText(context, "没有可用的浏览器", Toast.LENGTH_SHORT).show()
                    }
                },
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("GalNook 交流群", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "点击用浏览器打开，加入 QQ 群反馈问题、催更或提需求",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    runCatching {
                        context.startActivity(
                            android.content.Intent(
                                android.content.Intent.ACTION_VIEW,
                                android.net.Uri.parse("https://github.com/Xiao-youyu/GalNook.git"),
                            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }.onFailure {
                        Toast.makeText(context, "没有可用的浏览器", Toast.LENGTH_SHORT).show()
                    }
                },
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("GitHub", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "点击用浏览器打开，源码、更新日志与问题反馈都在仓库里",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = { vm.checkUpdate() },
                enabled = !update.checking,
            ) { Text(if (update.checking) "正在检查更新…" else "检查更新") }
            TextButton(onClick = {
                clipboard.setText(
                    androidx.compose.ui.text.AnnotatedString(
                        "GalNook " + com.galnook.BuildConfig.VERSION_NAME + " (" + com.galnook.BuildConfig.VERSION_CODE +
                            ")\npackage " + context.packageName + "\nminSdk 29 / targetSdk 36",
                    ),
                )
                Toast.makeText(context, "版本信息已复制", Toast.LENGTH_SHORT).show()
            }) { Text("复制版本信息") }
        }
        Spacer(Modifier.height(28.dp))
        // 底部铭句：低对比灰字，居中。
        Text(
            "時よ止まれ、お前は美しい",
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
    }
}
@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** 网盘解析：开关、网盘账号入口与站点清单。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PanParseScreen(vm: GalViewModel, onBack: () -> Unit, onManageAccounts: () -> Unit = {}) {
    val settings by vm.settingsState.collectAsState()
    SettingsPage("网盘解析", onBack) {
        // 外面 SettingsPage 已经给了一层 verticalScroll，这里不能再套一层，
        // 否则高度约束是无限大，Compose 会直接抛 IllegalStateException 崩掉。
        Column(Modifier.fillMaxWidth()) {
            Spacer(Modifier.height(8.dp))
            SwitchRow(
                "识别网盘分享链接",
                "开启后，在应用里点到受支持的网盘分享链接会弹窗询问是否解析，解析在应用内完成，列出文件后可直接下载或复制直链",
                settings.panParse,
            ) { vm.setPanParse(it) }
            Spacer(Modifier.height(18.dp))
            Text("网盘账号", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(4.dp))
            Text(
                "需要登录才能取直链的网盘，在应用内登录页登录一次即可（登录页按桌面端访问）。只保存登录后的 Cookie 与本地令牌，不保存账号密码，退出登录即清除。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.OutlinedButton(onClick = onManageAccounts) { Text("管理网盘账号") }
                Spacer(Modifier.width(10.dp))
                val loggedInCount = com.galnook.data.PanResolver.sites.count { com.galnook.data.PanAccounts.isLoggedIn(it.id) }
                Text(
                    if (loggedInCount == 0) "还没登录任何网盘" else "已登录 $loggedInCount 家",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(18.dp))
            Text("支持的站点", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            com.galnook.data.PanResolver.sites.forEach { site ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(site.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text(
                        when {
                            com.galnook.data.PanAccounts.isLoggedIn(site.id) -> "已登录"
                            site.builtIn -> "免登录可解析"
                            else -> "需要登录"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (site.builtIn) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                "说明：解析全部在应用内完成，不使用任何第三方解析接口；下载用应用内多线程分片下载器（最多 8 线程，断点续传），进度、速度和剩余时间都在「下载」页显示。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(28.dp))
        }
    }
}

/** 特别鸣谢：长方形卡片，右侧圆形头像，头像旁名字，名字下方内容。 */
@Composable
fun ThanksSettingsScreen(onBack: () -> Unit) {
    data class ThankCard(val name: String, val content: String, val avatar: String)

    val cards = listOf(
        ThankCard(
            name = "轻语幽芸",
            content = "APP 开发/设计/维护",
            avatar = "https://q.qlogo.cn/g?b=qq&nk=3782426036&s=640",
        ),
        ThankCard(
            name = "是风风呀",
            content = "APP 宣传/推广",
            avatar = "https://q.qlogo.cn/g?b=qq&nk=2311764723&s=640",
        ),
        ThankCard(
            name = "minamo",
            content = "对APP的一路支持",
            avatar = "https://q.qlogo.cn/g?b=qq&nk=2309066711&s=640",
        ),
        ThankCard(
            name = "Eden",
            content = "对APP的一路支持",
            avatar = "https://q.qlogo.cn/g?b=qq&nk=3358765252&s=640",
        ),
        ThankCard(
            name = "Dreamy MoSnow🍂",
            content = "对APP的一路支持",
            avatar = "https://q.qlogo.cn/g?b=qq&nk=3467790295&s=640",
        ),
    )
    SettingsPage("特别鸣谢", onBack) {
        cards.forEach { card ->
            androidx.compose.material3.Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
                colors = androidx.compose.material3.CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    coil3.compose.AsyncImage(
                        model = card.avatar,
                        contentDescription = card.name + "的头像",
                        modifier = Modifier
                            .size(56.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            card.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            card.content,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
