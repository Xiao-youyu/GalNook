package com.galnook.ui.screens

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.galnook.core.RouteNode
import com.galnook.ui.GalViewModel
import com.galnook.ui.components.CoverImage
import com.galnook.ui.components.EmptyState
import com.galnook.ui.components.ErrorDialog
import com.galnook.ui.components.LoadingBox

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoutesScreen(vm: GalViewModel, workId: String?, onBack: (() -> Unit)? = null) {
    val state by vm.routes.collectAsState()
    var showAdd by remember { mutableStateOf(false) }
    // 悬浮攻略：真正的系统悬浮窗，需要「显示在其他应用上层」权限。
    val context = androidx.compose.ui.platform.LocalContext.current
    var showOverlayTip by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<com.galnook.core.Route?>(null) }
    // 从「我的 → 攻略」进来时 workId 为 null，先展示所有已导入路线；点某条再落到那部作品。
    var localWork by remember { mutableStateOf(workId) }

    androidx.compose.runtime.LaunchedEffect(workId) {
        localWork = workId
        if (workId != null) {
            if (state.workId != workId) vm.openRoutes(workId)
        } else {
            vm.loadAllRoutes()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("攻略", style = MaterialTheme.typography.titleMedium)
                        if (localWork != null && state.workTitle.isNotBlank()) {
                            Text(
                                state.workTitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                },
                navigationIcon = {
                    // 从 tab 进来是根页面，不显示返回；从作品详情进来才给返回。
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.Rounded.ArrowBack, contentDescription = "返回")
                        }
                    }
                },
                actions = {
                    if (localWork != null && state.selectedRoute != null) {
                        IconButton(onClick = {
                            if (android.provider.Settings.canDrawOverlays(context)) {
                                val body = buildString {
                                    appendLine(state.selectedRoute?.title.orEmpty())
                                    appendLine()
                                    // 悬浮窗只渲染有效节点：标题为空或是字符串 "null" 的直接跳过。
                                    state.nodes
                                        .filter { it.label.isNotBlank() && !it.label.equals("null", ignoreCase = true) }
                                        .sortedBy { it.orderIndex }
                                        .forEach { node ->
                                            appendLine("#${node.orderIndex + 1} ${node.label}")
                                            if (node.condition.isNotBlank() && !node.condition.equals("null", ignoreCase = true)) {
                                                appendLine("   条件：${node.condition}")
                                            }
                                        }
                                }
                                val intent = android.content.Intent(
                                    context,
                                    com.galnook.service.RouteOverlayService::class.java,
                                ).putExtra(
                                    com.galnook.service.RouteOverlayService.EXTRA_TITLE,
                                    state.workTitle.ifBlank { "攻略" },
                                ).putExtra(com.galnook.service.RouteOverlayService.EXTRA_BODY, body)
                                androidx.core.content.ContextCompat.startForegroundService(context, intent)
                            } else {
                                showOverlayTip = true
                            }
                        }) {
                            Icon(Icons.Rounded.Layers, contentDescription = "悬浮查看")
                        }
                    }
                    // 旧版本导入的攻略是按旧规则排的，给一个手动重排入口。
                    val routeForReimport = state.selectedRoute?.takeIf { it.walkthroughId != null }
                    if (routeForReimport != null) {
                        IconButton(
                            onClick = { vm.reimportRoute(routeForReimport) },
                            enabled = !state.importing,
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "重新导入这条攻略")
                        }
                    }
                    IconButton(onClick = { showAdd = true }, enabled = localWork != null && state.selectedRoute != null) {
                        Icon(Icons.Rounded.Add, contentDescription = "新增节点")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            when {
                state.loading -> LoadingBox()
                localWork == null -> {
                    if (state.allRoutes.isEmpty()) {
                        EmptyState(
                            "还没有攻略",
                            "在作品详情页的「攻略」里点「导入为我的路线」，导入成功后就会出现在这里。",
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(state.allRoutes, key = { it.first.id }) { (route, workTitle) ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .combinedClickable(
                                            onClick = {
                                                localWork = route.workId
                                                vm.openRoutes(route.workId)
                                            },
                                            onLongClick = { pendingDelete = route },
                                        ),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                    shape = RoundedCornerShape(16.dp),
                                ) {
                                    Column(Modifier.padding(14.dp)) {
                                        Text(
                                            workTitle,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            route.title,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            "来源 ${route.source} · ${route.characterName.ifBlank { "未标注角色" }}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                else -> {
                    if (state.routes.isEmpty()) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            EmptyState(
                                "这部作品还没有路线",
                                when {
                                    state.walkthroughR18Only ->
                                        "NextMoe 有这部作品的攻略，但它属于 R18 内容，已按当前设置过滤。需要的话去「我的 → 显示 R18 内容」打开后再进来。"
                                    state.walkthroughError != null ->
                                        "请求 NextMoe 攻略接口失败：${state.walkthroughError}。这不是「没有攻略」，是没取到，可以重试。"
                                    else ->
                                        "NextMoe 接口正常返回，但这部作品确实没有收录 walkthrough。可以自己建一条空路线，再往里加结局与条件。"
                                },
                            )
                            if (state.walkthroughError != null) {
                                Button(onClick = { localWork?.let { vm.openRoutes(it) } }) { Text("重试") }
                            }
                        }
                    } else {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(state.routes, key = { it.id }) { route ->
                                val selected = state.selectedRoute?.id == route.id
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (selected) MaterialTheme.colorScheme.secondaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.combinedClickable(
                                        onClick = { vm.selectRoute(route) },
                                        onLongClick = { pendingDelete = route },
                                    ),
                                ) {
                                    Text(
                                        route.title + if (route.source == "nextmoe") " · NM" else "",
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    )
                                }
                            }
                        }
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(
                                state.nodes
                                    .filter { it.label.isNotBlank() && !it.label.equals("null", ignoreCase = true) }
                                    .sortedBy { it.orderIndex },
                                key = { it.id },
                            ) { node ->
                                NodeCard(node) { vm.deleteNode(node) }
                            }
                            item {
                                Card(
                                    onClick = { showAdd = true },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null)
                                        Spacer(Modifier.width(8.dp))
                                        Text("添加结局 / 选项 / 注意事项", style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (showOverlayTip) {
        AlertDialog(
            onDismissRequest = { showOverlayTip = false },
            title = { Text("需要悬浮窗权限") },
            text = {
                Text(
                    "开启后，攻略会以系统悬浮窗显示：退到桌面、切进游戏之后仍然存在，拖动移动、长按任意一角缩放。\n" +
                        "在系统设置里找到「显示在其他应用上层」，允许 GalNook 即可。",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showOverlayTip = false
                    val intent = android.content.Intent(
                        android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        android.net.Uri.parse("package:${context.packageName}"),
                    ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(intent) }
                }) { Text("去授权") }
            },
            dismissButton = { TextButton(onClick = { showOverlayTip = false }) { Text("取消") } },
        )
    }
    pendingDelete?.let { route ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除这条攻略？") },
            text = {
                Text(
                    "「${route.title}」以及它的 ${state.nodes.count { it.routeId == route.id }} 个节点会被一起删除，无法恢复。",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteRoute(route)
                    pendingDelete = null
                }) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("取消") } },
        )
    }
    if (showAdd) {
        AddNodeDialog(
            onDismiss = { showAdd = false },
            onConfirm = { label, kind, condition, notes ->
                vm.addNode(label, kind, condition, notes)
                showAdd = false
            },
        )
    }
    ErrorDialog(state.error) { localWork?.let { vm.openRoutes(it) } }
}

@Composable
private fun NodeCard(node: RouteNode, onDelete: () -> Unit) {
    // 段落头：一条支线的入口（从哪个存档开始、带什么条件），视觉上要跟步骤区分开。
    if (node.kind == "segment") {
        Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(width = 3.dp, height = 16.dp)
                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    node.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.Delete, contentDescription = "删除", modifier = Modifier.size(16.dp))
                }
            }
            if (node.condition.isNotBlank()) {
                Text(
                    "条件：${node.condition}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 11.dp, top = 2.dp),
                )
            }
        }
        return
    }
    val container = when (node.kind) {
        "ending" -> MaterialTheme.colorScheme.primaryContainer
        "choice" -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = container),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (node.kind == "ending") "END" else "#${node.orderIndex + 1}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(8.dp))
                Text(node.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                Text(
                    when (node.kind) {
                        "ending" -> "结局"
                        "choice" -> "选项"
                        else -> "注意"
                    },
                    style = MaterialTheme.typography.labelSmall,
                )
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.Delete, contentDescription = "删除", modifier = Modifier.size(18.dp))
                }
            }
            if (node.condition.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text("条件：${node.condition}", style = MaterialTheme.typography.bodySmall)
            }
            if (node.alternatives.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text("其它选项：" + node.alternatives.joinToString(" / "), style = MaterialTheme.typography.bodySmall)
            }
            if (node.notes.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text("备注：${node.notes}", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun AddNodeDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, String) -> Unit,
) {
    var label by remember { mutableStateOf("") }
    var condition by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("ending") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新增路线节点") },
        text = {
            Column {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("节点名称（如 结局 A）") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("ending" to "结局", "choice" to "选项", "note" to "注意").forEach { (k, l) ->
                        FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(l) })
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = condition,
                    onValueChange = { condition = it },
                    label = { Text("达成条件") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("注意事项 / 推荐顺序") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(label, kind, condition, notes) }, enabled = label.isNotBlank()) {
                Text("保存")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
