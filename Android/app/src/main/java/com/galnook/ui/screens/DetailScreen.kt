package com.galnook.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.Checkbox
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarHalf
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.galnook.core.PlayState
import com.galnook.core.Relation
import com.galnook.ui.GalViewModel
import com.galnook.ui.components.CoverImage
import com.galnook.ui.components.heroCover
import com.galnook.ui.components.EmptyState
import com.galnook.ui.components.ErrorDialog
import com.galnook.ui.components.LoadingBox
import com.galnook.ui.components.SkeletonBlock

private val detailTabs = listOf("概览", "画廊", "角色", "关联", "攻略")

@Composable
@kotlin.OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
fun DetailScreen(
    vm: GalViewModel,
    workId: String,
    onBack: () -> Unit,
    onOpenRoutes: (String) -> Unit,
    onOpenTag: (String, String) -> Unit,
    onOpenBrowser: (String) -> Unit,
    onOpenWork: (String) -> Unit,
) {
    val state by vm.detail.collectAsState()
    val settings by vm.settingsState.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    var tab by remember { mutableStateOf(0) }
    var markMenu by remember { mutableStateOf(false) }
    var translatedIntro by remember { mutableStateOf<Int?>(null) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    // 局域网推送：右上角「推送」按钮 → 弹窗展示局域网网页地址。
    var pushDialog by remember { mutableStateOf(false) }
    val pushClipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    // 点下载链接先问一句：应用内打开还是浏览器打开；设置里开了「默认软件内访问」就直接应用内开。
    var pendingOpenUrl by remember { mutableStateOf<String?>(null) }
    val requestOpen: (String) -> Unit = { url ->
        if (settings.openInApp) onOpenBrowser(url) else pendingOpenUrl = url
    }
    // SearchGal 站点列表：默认折叠，点站点名最右侧的箭头展开/收起。
    val expandedPlatforms = remember { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }
    var introExpanded by remember { mutableStateOf(false) }
    // 点角色头像/名字进入角色信息页（全屏 overlay，不改路由）。
    var characterDetail by remember { mutableStateOf<com.galnook.core.Character?>(null) }

    LaunchedEffect(workId) { vm.openDetail(workId) }

    val detail = state.detail
    Scaffold(
        floatingActionButton = {
            val installed = state.installedGame
            if (detail != null && installed != null) {
                // 本机已经装了这部作品：下载按钮变成「打开」，直接拉起游戏。
                ExtendedFloatingActionButton(
                    onClick = {
                        if (!vm.openInstalled(installed.packageName)) {
                            android.widget.Toast.makeText(context, "打不开「${installed.label}」，可能已被卸载", android.widget.Toast.LENGTH_LONG).show()
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("打开")
                }
            } else if (detail != null) {
                ExtendedFloatingActionButton(
                    onClick = {
                        vm.ensureResources()
                        // 之前测过就用缓存结果直接展示；没测过才自动开始测。
                        if (!settings.onlySearchGal && state.speedResults.isEmpty() && state.downloads.isNotEmpty()) vm.speedTestDownloads()
                        showSpeedDialog = true
                    },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("下载")
                }
            }
        },
    ) { padding ->
        if (detail == null) {
            if (state.error != null) {
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("没拿到这部作品的数据", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "可能是网络或数据源暂时不可用，可以重试一次。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(12.dp))
                        FilledTonalButton(onClick = { vm.openDetail(workId) }) { Text("重试") }
                    }
                }
            } else {
                Column(Modifier.fillMaxSize().padding(padding)) { LoadingBox() }
            }
            return@Scaffold
        }

        Box(Modifier.fillMaxSize().padding(padding)) {
            // 背景：封面放大 + 高斯模糊（Android 12+ 真模糊，低版本自动降级为纯遮罩）。
            CoverImage(
                url = detail.bannerUrl ?: detail.summary.coverUrl,
                modifier = Modifier.fillMaxSize().blur(18.dp),
                contentDescription = null,
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                                MaterialTheme.colorScheme.surface,
                            ),
                        ),
                    ),
            )

            LazyColumn(Modifier.fillMaxSize()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.Rounded.ArrowBack, contentDescription = "返回")
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { pushDialog = true }) {
                            Icon(Icons.Rounded.Send, contentDescription = "推送")
                        }
                    }
                }
                item {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        Text(
                            detail.summary.titleZh ?: detail.summary.title,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (detail.summary.titleZh != null && detail.summary.titleZh != detail.summary.title) {
                            Text(
                                detail.summary.title,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                item {
                    // 封面 150dp 宽、0.7 比例 ≈ 214dp 高；右列用同一高度 + SpaceBetween，
                    // 让「标记」正贴封面下边缘，视觉上标签按钮最下边和封面最下边对齐。
                    val coverHeight = 214.dp
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Surface(shape = RoundedCornerShape(20.dp), shadowElevation = 10.dp) {
                            CoverImage(
                                url = detail.summary.coverUrl,
                                modifier = Modifier
                                    .width(150.dp)
                                    .height(coverHeight)
                                    .clip(RoundedCornerShape(20.dp))
                                    .heroCover(detail.summary.id),
                                contentDescription = detail.summary.titleZh ?: detail.summary.title,
                                placeholder = false,
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(
                            Modifier.weight(1f).height(coverHeight),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                MetaColumn("发布时间", detail.summary.releaseDate ?: "未知")
                                Spacer(Modifier.height(12.dp))
                                Column {
                                    Text(
                                        "评分",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        val rating = detail.summary.bestRating
                                        Text(
                                            rating?.let { "${it.score.toInt()}${it.scaleLabel}" } ?: "暂无评分",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        if (rating != null) {
                                            Spacer(Modifier.width(6.dp))
                                            // 五颗星：满分 10 每 2 分一颗，满分 5 每 1 分一颗。
                                            val stars = (rating.score / rating.scale * 5.0).coerceIn(0.0, 5.0)
                                            (1..5).forEach { index ->
                                                Icon(
                                                    imageVector = when {
                                                        stars >= index -> Icons.Rounded.Star
                                                        stars >= index - 0.5 -> Icons.Rounded.StarHalf
                                                        else -> Icons.Rounded.StarBorder
                                                    },
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(15.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            Column {
                                detail.contentRating?.let {
                                    Text(
                                        "分级：$it",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Box {
                                    // 保留大圆角胶囊按钮，但只显示当前状态（不再带「标记：」前缀）。
                                    FilledTonalButton(onClick = { markMenu = true }) {
                                        Text(state.record.state.label)
                                    }
                                    DropdownMenu(expanded = markMenu, onDismissRequest = { markMenu = false }) {
                                        PlayState.entries.forEach { ps ->
                                            DropdownMenuItem(
                                                text = { Text(ps.label) },
                                                onClick = {
                                                    vm.setState(workId, ps)
                                                    markMenu = false
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                item {
                    TabRow(selectedTabIndex = tab) {
                        detailTabs.forEachIndexed { index, label ->
                            Tab(selected = tab == index, onClick = { tab = index }, text = { Text(label) })
                        }
                    }
                }

                val pendingSections = state.supplementLoading &&
                    detail.intros.isEmpty() && detail.characters.isEmpty() && detail.relations.isEmpty()
                if (pendingSections && detailTabs[tab] != "攻略") {
                    item { Column(Modifier.padding(16.dp)) { SkeletonLines(5) } }
                } else when (detailTabs[tab]) {
                    "概览" -> {
                        item {
                            // 参考 Kazumi 的 info 页：先「简介」标题 + 正文（超过 7 行折叠），再「标签」+ 标签墙。
                            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                                Text("简介", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(8.dp))
                                val intro = detail.intro
                                if (intro.isNullOrBlank()) {
                                    Text(
                                        "这部作品暂时没有简介。",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                } else {
                                    Text(
                                        intro,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = if (introExpanded) Int.MAX_VALUE else 7,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val zh = detail.intros.firstOrNull { it.lang == "zh-Hans" }
                                    if (zh?.isMachine == true) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            "机器翻译 · 来源 ${zh.source ?: "NextMoe"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (intro.length > 140) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                            TextButton(onClick = { introExpanded = !introExpanded }) {
                                                Text(if (introExpanded) "加载更少" else "加载更多")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (detail.tags.isNotEmpty()) {
                            item {
                                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                                    Text("标签", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    Spacer(Modifier.height(8.dp))
                                    TagWall(detail.tags, onTag = onOpenTag)
                                }
                            }
                        }
                        detail.seriesName?.let { series ->
                            item {
                                Text(
                                    "系列：$series",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                    "画廊" -> item {
                        // 作品截图/CG：NextMoe /v2/catalog/works/{id}/screenshots，Getchu 优先、VNDB 其次，一行两张。
                        var shots by remember(workId) { mutableStateOf<List<com.galnook.data.NextMoeClient.WorkScreenshot>>(emptyList()) }
                        var shotsCursor by remember(workId) { mutableStateOf<String?>(null) }
                        var shotsLoading by remember(workId) { mutableStateOf(true) }
                        var shotsError by remember(workId) { mutableStateOf<String?>(null) }
                        var shotsBusy by remember(workId) { mutableStateOf(false) }
                        var firstTick by remember(workId) { mutableStateOf(0) }
                        var moreTick by remember(workId) { mutableStateOf(0) }
                        var shotViewer by remember(workId) { mutableStateOf<com.galnook.data.NextMoeClient.WorkScreenshot?>(null) }
                        var shotMsg by remember(workId) { mutableStateOf<String?>(null) }

                        LaunchedEffect(workId, firstTick) {
                            shotsLoading = true
                            vm.loadScreenshots(workId, settings.nsfw) { list, cur, err ->
                                shots = list
                                shotsCursor = cur
                                shotsError = err
                                shotsLoading = false
                            }
                        }
                        LaunchedEffect(moreTick) {
                            if (moreTick == 0) return@LaunchedEffect
                            val cur = shotsCursor ?: return@LaunchedEffect
                            shotsBusy = true
                            vm.loadMoreScreenshots(workId, settings.nsfw, cur) { list, next, err ->
                                if (err == null) {
                                    shots = shots + list
                                    shotsCursor = next
                                } else {
                                    shotsError = err
                                }
                                shotsBusy = false
                            }
                        }
                        when {
                            shotsLoading -> {
                                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                                    androidx.compose.material3.CircularProgressIndicator(
                                        modifier = Modifier.size(26.dp),
                                        strokeWidth = 2.5.dp,
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        "正在加载作品截图（NextMoe）…",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            shotsError != null && shots.isEmpty() -> {
                                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                                    Text(
                                        "截图加载失败：" + shotsError.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    TextButton(onClick = { firstTick++ }) { Text("重试") }
                                }
                            }
                            shots.isEmpty() -> {
                                EmptyState("暂无截图", "NextMoe 没有收录这部作品的 CG 截图。")
                            }
                            else -> {
                                Column(Modifier.padding(16.dp)) {
                                    Text(
                                        "共 " + shots.size + " 张 · 点开查看，可保存到相册",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    shots.chunked(2).forEach { rowItems ->
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            rowItems.forEach { shot ->
                                                Box(
                                                    Modifier
                                                        .weight(1f)
                                                        .clip(RoundedCornerShape(14.dp)),
                                                ) {
                                                    CoverImage(
                                                        url = shot.url,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .aspectRatio(16f / 9f),
                                                        contentDescription = "作品截图",
                                                    )
                                                    Box(
                                                        Modifier
                                                            .matchParentSize()
                                                            .clickable { shotViewer = shot; shotMsg = null },
                                                    )
                                                }
                                            }
                                            if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                                        }
                                        Spacer(Modifier.height(10.dp))
                                    }
                                    if (shotsCursor != null) {
                                        TextButton(
                                            onClick = { if (!shotsBusy) moreTick++ },
                                            enabled = !shotsBusy,
                                        ) {
                                            if (shotsBusy) {
                                                androidx.compose.material3.CircularProgressIndicator(
                                                    modifier = Modifier.size(14.dp),
                                                    strokeWidth = 2.dp,
                                                )
                                                Spacer(Modifier.width(8.dp))
                                            }
                                            Text(if (shotsBusy) "加载中…" else "加载更多")
                                        }
                                    }
                                    Text(
                                        "截图来自 Getchu · VNDB · DLsite（经 NextMoe·未萌 API）。",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        // 全屏查看：点大图外区域关闭；可保存到相册（Pictures/GalNook）或复制链接。
                        shotViewer?.let { shot ->
                            androidx.compose.ui.window.Dialog(
                                onDismissRequest = { shotViewer = null },
                                properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
                            ) {
                                androidx.compose.material3.Surface(
                                    modifier = Modifier.fillMaxSize(),
                                    color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.92f),
                                ) {
                                    Column(
                                        Modifier.fillMaxSize().padding(20.dp),
                                        verticalArrangement = Arrangement.Center,
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Box(Modifier.weight(1f, fill = true), contentAlignment = Alignment.Center) {
                                            coil3.compose.AsyncImage(
                                                model = shot.url,
                                                contentDescription = "截图原图",
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                                            )
                                        }
                                        shotMsg?.let { msg ->
                                            Spacer(Modifier.height(8.dp))
                                            Text(msg, style = MaterialTheme.typography.labelMedium, color = androidx.compose.ui.graphics.Color.White)
                                        }
                                        Spacer(Modifier.height(12.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            TextButton(onClick = {
                                                val msg = com.galnook.data.GallerySaver.save(context, shot.url)
                                                shotMsg = msg ?: "已保存到相册 Pictures/GalNook"
                                            }) { Text("保存到相册", color = androidx.compose.ui.graphics.Color.White) }
                                            TextButton(onClick = {
                                                pushClipboard.setText(androidx.compose.ui.text.AnnotatedString(shot.url))
                                                shotMsg = "链接已复制"
                                            }) { Text("复制链接", color = androidx.compose.ui.graphics.Color.White) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    "角色" -> item {
                        if (detail.characters.isEmpty()) {
                            EmptyState("暂无角色", "NextMoe 没有返回这部作品的角色列表。")
                        } else {
                            // 参考 Kazumi 的角色区：头像 + 名字的网格，而不是一行横滑。
                            Column(Modifier.padding(16.dp)) {
                                Text(
                                    "角色 · ${detail.characters.size}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(Modifier.height(12.dp))
                                detail.characters.chunked(3).forEach { row ->
                                    Row(
                                        Modifier.fillMaxWidth().padding(bottom = 14.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        row.forEach { ch ->
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clickable { characterDetail = ch },
                                            ) {
                                                CoverImage(
                                                    url = ch.imageUrl,
                                                    modifier = Modifier
                                                        .size(84.dp)
                                                        .clip(RoundedCornerShape(18.dp))
                                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                                    contentDescription = ch.name,
                                                )
                                                Spacer(Modifier.height(6.dp))
                                                Text(
                                                    ch.name,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                                )
                                            }
                                        }
                                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                                    }
                                }
                            }
                        }
                    }
                    "关联" -> item {
                        val relations = detail.relations.distinctBy { it.workId }
                        if (relations.isEmpty()) {
                            EmptyState("暂无关联作品", "NextMoe 没有收录这部作品的关联条目。")
                        } else {
                            Column(Modifier.padding(16.dp)) {
                                relationGroups(relations).forEach { (label, list) ->
                                    Text(
                                        "$label · ${list.size}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
                                    )
                                    list.chunked(2).forEach { pair ->
                                        Row(
                                            Modifier.fillMaxWidth().padding(bottom = 12.dp),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            pair.forEach { rel ->
                                                Card(
                                                    modifier = Modifier.weight(1f).clickable { onOpenWork(rel.workId) },
                                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                                    shape = RoundedCornerShape(16.dp),
                                                ) {
                                                    CoverImage(
                                                        url = rel.coverUrl,
                                                        modifier = Modifier.fillMaxWidth().aspectRatio(0.72f),
                                                        contentDescription = rel.title,
                                                    )
                                                    Column(Modifier.padding(8.dp)) {
                                                        Text(
                                                            rel.title,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                        if (rel.phrase.isNotBlank()) {
                                                            Text(
                                                                rel.phrase,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    "攻略" -> item {
                        Column(Modifier.padding(16.dp)) {
                            if (state.walkthroughLoading) {
                                SkeletonLines(4)
                            } else if (state.walkthroughError != null) {
                                Text("攻略接口没有返回数据，可以重试一次。", style = MaterialTheme.typography.bodySmall)
                                Spacer(Modifier.height(6.dp))
                                TextButton(onClick = { vm.loadWalkthroughs(workId) }) { Text("重试") }
                            } else if (state.walkthroughs.isEmpty()) {
                                EmptyState("暂无攻略", "NextMoe 这部作品没有收录 walkthrough。")
                            } else {
                                // 角色选择界面：点某个角色看这条线路，导入后到底部「攻略」里按角色查看。
                                Text(
                                    "选择角色：点进去看这条角色线的结局与选项，导入后离线可看。",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(8.dp))
                                val roleRows = state.walkthroughs
                                    .flatMap { wt -> wt.characters.map { wt to it } }
                                    .distinctBy { it.second.name }
                                roleRows.forEach { (wt, ch) ->
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp)
                                            .clickable { vm.previewWalkthrough(wt, ch.key) },
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                        shape = RoundedCornerShape(18.dp),
                                    ) {
                                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) {
                                                Text(ch.name, style = MaterialTheme.typography.titleSmall)
                                                Text(
                                                    "${wt.source.ifBlank { "NextMoe" }} · 结局 ${wt.endingCount} · 选项段 ${wt.segmentCount}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            TextButton(
                                                onClick = { vm.importSelected(workId, wt, setOf(ch.key)) },
                                                enabled = !state.routeImporting,
                                            ) { Text("导入") }
                                            Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                                        }
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(
                                        onClick = {
                                            state.walkthroughs.firstOrNull()?.let { vm.importSelected(workId, it, emptySet()) }
                                        },
                                        enabled = !state.routeImporting,
                                    ) { Text(if (state.routeImporting) "导入中…" else "全部导入") }
                                    TextButton(onClick = { onOpenRoutes(workId) }) { Text("打开攻略") }
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(80.dp)) }
            }
        }
    }

    val importMessage = state.routeImportMessage
    if (importMessage != null) {
        AlertDialog(
            onDismissRequest = { vm.clearImportMessage() },
            title = { Text(if (importMessage.startsWith("导入失败")) "导入失败" else "导入完成") },
            text = { Text(importMessage) },
            confirmButton = { TextButton(onClick = { vm.clearImportMessage() }) { Text("好") } },
        )
    }
    val openUrl = pendingOpenUrl
    if (openUrl != null) {
        AlertDialog(
            onDismissRequest = { pendingOpenUrl = null },
            title = { Text("打开下载链接") },
            text = { Text("用浏览器打开，还是在应用内打开？\n应用内打开会留在 GalNook 里，需要登录的站点也能直接操作。") },
            confirmButton = {
                TextButton(onClick = {
                    pendingOpenUrl = null
                    onOpenBrowser(openUrl)
                }) { Text("应用内打开") }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingOpenUrl = null
                    openExternal(context, openUrl)
                }) { Text("浏览器打开") }
            },
        )
    }
    if (showSpeedDialog) {
        AlertDialog(
            onDismissRequest = { showSpeedDialog = false },
            title = { Text("下载与免登录直链") },
            text = {
                // 用 LazyColumn：展开某个站点时只组合可见的几十行，避免一次铺开几百条链接导致崩溃。
                androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    if (!settings.onlySearchGal && state.speedTesting) {
                        item { Text("正在给可用链接测速…", style = MaterialTheme.typography.bodySmall) }
                    }
                    if (!settings.onlySearchGal && !state.speedTesting && state.speedResults.isNotEmpty()) {
                        val fastest = state.speedResults.filter { it.second >= 0 }.minByOrNull { it.second }
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "上次测速：${agoText(state.speedAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { vm.speedTestDownloads() }) { Text("重新测速") }
                            }
                            Text(
                                fastest?.let { "最快：${it.first.substringBefore("|")}（${it.second} ms）" }
                                    ?: "全部链接都不可用",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Spacer(Modifier.height(6.dp))
                        }
                        items(state.speedResults, key = { it.first }) { pair ->
                            val label = pair.first
                            val ms = pair.second
                            val name = label.substringBefore("|")
                            val url = label.substringAfter("|")
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showSpeedDialog = false
                                        requestOpen(url)
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        name,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = if (fastest?.first == label) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        hostOf(url),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    if (ms < 0) "不可用" else "$ms ms",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = when {
                                        ms < 0 -> MaterialTheme.colorScheme.error
                                        fastest?.first == label -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                                // 直链本身不是游戏本体，只负责打开页面，由用户在站内找下载入口。
                                TextButton(
                                    onClick = {
                                        showSpeedDialog = false
                                        requestOpen(url)
                                    },
                                ) { Text("打开") }
                            }
                        }
                    }
                    if (state.resourcesLoading && state.resources.isEmpty()) {
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                androidx.compose.material3.CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    "正在从 SearchGal 聚合免登录直链（首次查询约 15–30 秒）…",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                    if (state.resources.isEmpty() && !state.resourcesLoading && state.speedResults.isEmpty()) {
                        item {
                            Text(
                                "这部作品暂无免登录直链资源。可以下载「生肉硬盘版」再配一份汉化补丁。",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            TextButton(onClick = { vm.retryResources() }) { Text("重试") }
                        }
                    }
                    if (state.resources.isNotEmpty()) {
                        item {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "共 ${state.resources.sumOf { it.items.size }} 条免登录直链 · ${state.resources.size} 个资源站" +
                                    if (state.resourcesLoading) "（仍在查询，站点陆续加入…）" else "",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    // 「可能含 APK 的资源站」按普通站点行显示（未展开就是站名 + 条数），排在最前面。
                    // 稻荷Gal / 紫缘Gal / Galgamex / 真红小站 / 鲲Galgame，有哪几家列哪几家，没有就不显示这一段。
                    val apkStations = state.resources.filter { it.platform.mayContainApk() }
                    val otherStations = state.resources.filterNot { it.platform.mayContainApk() }
                    val workTitle = detail?.summary?.titleZh ?: detail?.summary?.title.orEmpty()
                    if (apkStations.isNotEmpty()) {
                        item(key = "apk-header") {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                "可能含有 APK 的资源站",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    (apkStations + otherStations).forEachIndexed { index, src ->
                        // 可能含有 APK 的站点列完、后面还有其它站点时，用一条灰色分隔线隔开，方便区分。
                        if (index == apkStations.size && apkStations.isNotEmpty() && otherStations.isNotEmpty()) {
                            item(key = "apk-divider") {
                                Spacer(Modifier.height(10.dp))
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                )
                                Text(
                                    "其他资源站",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        val expanded = expandedPlatforms[src.platform] == true
                        item(key = "h-${src.platform}") {
                            Spacer(Modifier.height(12.dp))
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { expandedPlatforms[src.platform] = !expanded }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    src.platform,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    "${src.items.size} 条",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = if (expanded) "折叠" else "展开",
                                )
                            }
                        }
                        if (expanded) {
                            items(
                                sortForDownload(src.items, workTitle).take(40),
                                key = { "i-${src.platform}-${it.url}" },
                            ) { res ->
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            showSpeedDialog = false
                                            requestOpen(res.url)
                                        }
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            res.name.ifBlank { "未命名资源" },
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            hostOf(res.url),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            showSpeedDialog = false
                                            requestOpen(res.url)
                                        },
                                    ) { Text("打开") }
                                }
                            }
                            if (src.items.size > 40) {
                                item(key = "m-${src.platform}") {
                                    Text(
                                        "只显示前 40 条，共 ${src.items.size} 条；折叠后可切换其它站点。",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                val fastest = state.speedResults.filter { it.second >= 0 }.minByOrNull { it.second }
                if (fastest != null) {
                    TextButton(onClick = {
                        showSpeedDialog = false
                        requestOpen(fastest.first.substringAfter("|"))
                    }) { Text("打开最快链接") }
                } else if (state.speedResults.isEmpty() && !settings.onlySearchGal) {
                    // 「仅加载 SearchGal」开启时不显示站内直达的测速入口。
                    TextButton(onClick = { vm.speedTestDownloads() }, enabled = !state.speedTesting) {
                        Text("开始测速")
                    }
                }
                TextButton(onClick = { vm.retryResources() }) { Text("重试") }
            },
            dismissButton = { TextButton(onClick = { showSpeedDialog = false }) { Text("关闭") } },
        )
    }
    val installed = state.installedGame
    if (state.installedPrompt && installed != null && detail != null) {
        AlertDialog(
            onDismissRequest = { vm.dismissInstalled(installed.packageName) },
            title = { Text("检测到本机已安装") },
            text = {
                Text(
                    "手机上找到「${installed.label}」，和这部作品有 ${(installed.score * 100).toInt()}% 相似。" +
                        "如果就是这部，确认后详情页的「下载」会变成「打开」；确认结果会一直保存，不再重复询问。",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.confirmInstalled(installed.packageName, detail.summary.titleZh ?: detail.summary.title)
                }) { Text("是这部") }
            },
            dismissButton = {
                TextButton(onClick = { vm.dismissInstalled(installed.packageName) }) { Text("不是") }
            },
        )
    }

    val preview = state.preview
    val previewWt = state.previewWalkthrough
    if (previewWt != null) {
        var selected by remember(previewWt.id, state.previewCharacter) {
            mutableStateOf(state.previewCharacter?.let { setOf(it) } ?: emptySet<String>())
        }
        AlertDialog(
            onDismissRequest = { vm.closePreview() },
            title = { Text("预览角色线路") },
            text = {
                Column(
                    Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                ) {
                    if (state.previewLoading) {
                        SkeletonLines(4)
                    } else if (preview == null) {
                        Text("攻略加载失败，关掉重试一次。", style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text(
                            "结局 ${preview.summary.endingCount} · 选项段 ${preview.summary.segmentCount} · 勾选要导入的角色",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        preview.summary.characters
                            .filter { state.previewCharacter == null || it.key == state.previewCharacter }
                            .forEach { ch ->
                            val sections = preview.sections.filter { ch.key in it.characterKeys }
                            val count = preview.segments.count { seg -> sections.any { it.key == seg.sectionKey } }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = ch.key in selected,
                                    onCheckedChange = { on ->
                                        selected = if (on) selected + ch.key else selected - ch.key
                                    },
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(ch.name, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "$count 个选项段",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            sections.forEach { section ->
                                Text(
                                    "· ${section.title}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 48.dp),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        previewWt?.let { vm.importSelected(workId, it, selected) }
                    },
                    enabled = preview != null && !state.routeImporting,
                ) { Text(if (selected.isEmpty()) "全部导入" else "导入选中 ${selected.size} 条") }
            },
            dismissButton = { TextButton(onClick = { vm.closePreview() }) { Text("取消") } },
        )
    }

    // 详情页打不开（例如数据源 404）时，关闭弹窗要回到上一页，不能停在空白页。
    // 角色信息页：全屏显示，返回回到详情。
    val character = characterDetail
    if (character != null) {
        CharacterDetailPage(
            vm = vm,
            character = character,
            workTitle = detail?.summary?.titleZh ?: detail?.summary?.title.orEmpty(),
            onBack = { characterDetail = null },
        )
    }

    ErrorDialog(state.error) {
        if (state.detail == null) onBack() else vm.openDetail(workId)
    }
    // 已连接到推送页的设备：弹窗打开时每 2 秒刷新一次。
    var pushDevices by remember { mutableStateOf(vm.pushDevices()) }
    LaunchedEffect(pushDialog) {
        if (pushDialog) {
            // 地址弹出来服务就得在监听：推送现在只在点设备时发生，不能等 push() 才启动。
            vm.pushEnsureStarted()
        }
        while (pushDialog) {
            pushDevices = vm.pushDevices()
            kotlinx.coroutines.delay(2000)
        }
    }
    if (pushDialog) {
AlertDialog(
            onDismissRequest = { pushDialog = false },
            title = { Text("推送") },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    Text("局域网地址", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    SelectionContainer {
                        Column {
                            val addrs = vm.pushAddresses()
                            if (addrs.isEmpty()) {
                                Text(
                                    "没有找到局域网地址，检查一下 Wi-Fi 是否连接",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            addrs.forEachIndexed { i, ip ->
                                Text(
                                    "http://$ip:8787",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (i == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        if (pushDevices.isEmpty()) "已连接设备" else "已连接设备 · ${pushDevices.size}",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Spacer(Modifier.height(4.dp))
                    if (pushDevices.isEmpty()) {
                        Text(
                            "还没有设备打开这个地址；设备打开后会出现在这里，点它右侧的「推送」把当前作品发过去。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    pushDevices.forEach { d ->
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                d.name,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = {
                                    vm.pushToDevice(d.did) { ok ->
                                        android.widget.Toast.makeText(
                                            context,
                                            if (ok) "已推送到 ${d.name}" else "推送失败：作品信息还没加载完",
                                            android.widget.Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                },
                            ) { Text("推送") }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "已推送 ${vm.pushCount()} 部作品到推送页",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "手机和访问设备要连同一个 Wi-Fi；推送只在应用运行期间共享，停止共享或退出应用后地址失效。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val addrs = vm.pushAddresses()
                    if (addrs.isNotEmpty()) {
                        pushClipboard.setText(androidx.compose.ui.text.AnnotatedString("http://${addrs.first()}:8787"))
                        android.widget.Toast.makeText(context, "地址已复制", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }) { Text("复制地址") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        vm.pushStop()
                        pushDialog = false
                    }) { Text("停止共享") }
                    TextButton(onClick = { pushDialog = false }) { Text("关闭") }
                }
            },
        )
    }
}

@Composable
private fun SkeletonLines(count: Int) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        0.3f,
        0.8f,
        infiniteRepeatable(tween(900), repeatMode = RepeatMode.Reverse),
        label = "alpha",
    )
    Column {
        repeat(count) {
            SkeletonBlock(Modifier.fillMaxWidth().height(14.dp), alpha)
            Spacer(Modifier.height(10.dp))
        }
    }
}

private fun agoText(at: Long): String {
    if (at <= 0) return "还没测过"
    val minutes = (System.currentTimeMillis() - at) / 60_000
    return when {
        minutes < 1 -> "刚刚"
        minutes < 60 -> "$minutes 分钟前"
        minutes < 60 * 24 -> "${minutes / 60} 小时前"
        else -> "${minutes / (60 * 24)} 天前"
    }
}

private fun hostOf(url: String): String =
    runCatching { java.net.URI(url).host }.getOrNull() ?: url.take(40)

/** 标签墙：每行三个，超过 13 个折叠成「更多 +」（对齐 Kazumi 的标签区）。 */
@Composable
private fun TagWall(tags: List<com.galnook.core.Tag>, onTag: (String, String) -> Unit = { _, _ -> }) {
    var expanded by remember { mutableStateOf(false) }
    val shown = if (expanded || tags.size <= 13) tags else tags.take(12)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        shown.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { tag ->
                    AssistChip(
                        onClick = { onTag(tag.id, tag.name) },
                        label = { Text(tag.name, style = MaterialTheme.typography.labelMedium) },
                    )
                }
            }
        }
        if (!expanded && tags.size > 13) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AssistChip(
                    onClick = { expanded = true },
                    label = { Text("更多 +", style = MaterialTheme.typography.labelMedium) },
                )
            }
        }
    }
}

/** 关联类型分组顺序：前作/续作/改编（动画化）/FD/外传/同世界观/不同演绎/角色出演，其余归到「其它」。 */
private fun relationGroups(relations: List<Relation>): List<Pair<String, List<Relation>>> {
    val order = listOf(
        "sequel_of" to "续作",
        "adaptation_of" to "动画化 / 改编",
        "fandisc_of" to "FD（Fan Disc）",
        "side_story_of" to "外传",
        "same_setting" to "同世界观",
        "alternative_version" to "不同演绎",
        "shares_character" to "角色出演",
    )
    val out = order.map { (type, label) -> label to relations.filter { it.relationType == type } }
    val known = order.map { it.first }.toSet()
    val other = relations.filter { it.relationType !in known }
    return (out + ("其它关联" to other)).filter { it.second.isNotEmpty() }
}

@Composable
private fun MetaColumn(label: String, value: String) {
    Column {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(2.dp))
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

/** 用系统浏览器打开链接；没有浏览器时给一句提示。 */
private fun openExternal(context: android.content.Context, url: String) {
    val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
        .onFailure {
            android.widget.Toast.makeText(context, "没有可用的浏览器", android.widget.Toast.LENGTH_SHORT).show()
        }
}


/** 这几家站点的资源里经常带安装包，单独提出来提示。 */
private val apkPlatformKeywords = listOf("稻荷", "紫缘", "Galgamex", "真红", "鲲", "TouchGal")

private fun String.mayContainApk(): Boolean = apkPlatformKeywords.any { contains(it, ignoreCase = true) }

private fun isApkName(name: String): Boolean = name.contains("apk", ignoreCase = true)

/** 只留字母数字做标题比较，避免标点、空格、简繁差异影响「是不是这部作品」的判断。 */
private fun normalizeTitle(text: String): String = text.filter { it.isLetterOrDigit() }.lowercase()

/**
 * 展开资源站后的顺序，按用户要求分四档：
 * 符合作品的 APK → 符合作品的压缩包 → 可能符合该游戏的 APK → 可能符合该游戏的压缩包，
 * 同一档里保持站点原本给出的先后，不打乱。
 */
private fun sortForDownload(
    items: List<com.galnook.core.ResourceItem>,
    workTitle: String,
): List<com.galnook.core.ResourceItem> {
    if (items.size < 2) return items
    val key = normalizeTitle(workTitle)
    fun matchRank(name: String): Int {
        if (key.isEmpty()) return 0
        return if (normalizeTitle(name).contains(key)) 0 else 1
    }
    return items.sortedWith(
        compareBy({ matchRank(it.name) }, { if (isApkName(it.name)) 0 else 1 }),
    )
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun CharacterDetailPage(
    vm: GalViewModel,
    character: com.galnook.core.Character,
    workTitle: String,
    onBack: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    // 角色页是全屏 overlay：内容不能再顶进状态栏；「隐藏状态栏」开着时进页就把状态栏收起来。
    val charView = androidx.compose.ui.platform.LocalView.current
    val charSettings by vm.settingsState.collectAsState()
    LaunchedEffect(Unit) {
        val window = (charView.context as? android.app.Activity)?.window ?: return@LaunchedEffect
        val controller = androidx.core.view.WindowCompat.getInsetsController(window, charView)
        if (charSettings.hideStatusBar) {
            controller.hide(androidx.core.view.WindowInsetsCompat.Type.statusBars())
            controller.systemBarsBehavior =
                androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }
    // 表情包：鲲 Galgame 表情包站（经 NextMoe /v2/sticker 面），按 catalog 角色 id 索引。
    var stickers by remember(character.id) { mutableStateOf<List<com.galnook.data.NextMoeClient.Sticker>>(emptyList()) }
    var stickersLoading by remember(character.id) { mutableStateOf(true) }
    var viewer by remember { mutableStateOf<com.galnook.data.NextMoeClient.Sticker?>(null) }
    var viewerMsg by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(character.id) {
        vm.loadStickers(character.id) { list ->
            stickers = list
            stickersLoading = false
        }
    }
    androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "返回")
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        character.name.ifBlank { "角色" },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        ("所属 " + workTitle).ifBlank { "所属作品" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Column(
                Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(16.dp),
            ) {
                // 头部：立绘在左，名字与 CV 在右（vc74 样式）。
                Row(verticalAlignment = Alignment.Top) {
                    CoverImage(
                        url = character.bustUrl ?: character.imageUrl,
                        modifier = Modifier
                            .width(128.dp)
                            .height(180.dp),
                        contentDescription = character.name,
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            character.name.ifBlank { "未命名角色" },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (character.cvs.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            androidx.compose.foundation.layout.FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                character.cvs.forEach { cv ->
                                    androidx.compose.material3.Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(999.dp),
                                    ) {
                                        Text(
                                            "CV · " + cv,
                                            style = MaterialTheme.typography.labelMedium,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                androidx.compose.material3.Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text("角色简介", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(6.dp))
                        SelectionContainer {
                            Text(
                                character.intro?.takeIf { it.isNotBlank() } ?: "NextMoe 没有提供这个角色的简介文本。",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
                // 表情包区
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("表情包", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        when {
                            stickersLoading -> "加载中"
                            stickers.isEmpty() -> ""
                            else -> "${'$'}{stickers.size} 张 · 点开可保存到相册"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(10.dp))
                when {
                    stickersLoading -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "正在从鲲 Galgame 表情包站查询…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    stickers.isEmpty() -> {
                        Text(
                            "这个角色还没有收录表情包。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    else -> {
                        stickers.chunked(3).forEach { rowItems ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                rowItems.forEach { st ->
                                    Box(Modifier.weight(1f)) {
                                        CoverImage(
                                            url = st.thumbUrl,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1f),
                                            contentDescription = "表情包",
                                        )
                                        Box(
                                            Modifier
                                                .matchParentSize()
                                                .clickable { viewer = st; viewerMsg = null },
                                        )
                                    }
                                }
                                repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "表情包来自鲲 Galgame 表情包站（经 NextMoe·未萌 API 索引）。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
    // 原图查看：点大图外区域关闭；可保存到相册（Pictures/GalNook）或复制链接。
    viewer?.let { st ->
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { viewer = null },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        ) {
            androidx.compose.material3.Surface(
                modifier = Modifier.fillMaxSize(),
                color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.92f),
            ) {
                Column(
                    Modifier.fillMaxSize().padding(20.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.weight(1f, fill = true), contentAlignment = Alignment.Center) {
                        coil3.compose.AsyncImage(
                            model = st.url,
                            contentDescription = "表情包原图",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                        )
                    }
                    viewerMsg?.let { msg ->
                        Spacer(Modifier.height(8.dp))
                        Text(msg, style = MaterialTheme.typography.labelMedium, color = androidx.compose.ui.graphics.Color.White)
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            val msg = com.galnook.data.GallerySaver.save(context, st.url)
                            viewerMsg = msg ?: "已保存到相册 Pictures/GalNook"
                        }) { Text("保存到相册", color = androidx.compose.ui.graphics.Color.White) }
                        TextButton(onClick = {
                            clipboard.setText(androidx.compose.ui.text.AnnotatedString(st.url))
                            viewerMsg = "图片链接已复制"
                        }) { Text("复制链接", color = androidx.compose.ui.graphics.Color.White) }
                        TextButton(onClick = { viewer = null }) { Text("关闭", color = androidx.compose.ui.graphics.Color.White) }
                    }
                }
            }
        }
    }
}