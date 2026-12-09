package com.galnook.ui.screens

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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.galnook.core.Tag
import com.galnook.ui.GalViewModel
import com.galnook.ui.WorksFilter
import com.galnook.ui.components.EmptyState
import com.galnook.ui.components.ErrorDialog
import com.galnook.ui.components.LoadingBox
import com.galnook.ui.components.WorkGridCard
import kotlinx.coroutines.delay

private val sortOptions = listOf(
    "all" to "全部",
    "popularity" to "热度",
    "rating_nextmoe" to "NextMoe 评分",
    "rating_vndb" to "VNDB 评分",
    "rating_erogamescape" to "批评空间评分",
)

private val langOptions = listOf("ja" to "日语", "zh-Hans" to "简中", "zh-Hant" to "繁中", "en" to "英语", "ko" to "韩语")
private val platformOptions = listOf("win" to "Windows", "and" to "Android", "ios" to "iOS", "psv" to "PS Vita", "ps4" to "PS4", "swi" to "Switch")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorksScreen(
    vm: GalViewModel,
    onOpenWork: (String) -> Unit,
    onOpenContentSettings: () -> Unit = {},
    onOpenTag: (String, String) -> Unit = { _, _ -> },
) {
    val state by vm.works.collectAsState()
    val settings by vm.settingsState.collectAsState()
    var r18Prompt by remember { mutableStateOf<String?>(null) }
    var r18Asked by remember { mutableStateOf("") }
    var showFilter by remember { mutableStateOf(false) }
    // 搜索对象：作品标题，或会社 / 发行商 / 开发商（NextMoe 跨实体搜索）。
    var searchMode by remember { mutableStateOf("work") }
    val companySearch by vm.companySearch.collectAsState()
    val tagSearch by vm.tagSearch.collectAsState()
    val gridState = rememberLazyGridState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // 会社/标签模式：输入变化 500ms 后自动搜（NextMoe 搜索走应用密钥，60 次/分足够）。
    LaunchedEffect(searchMode, state.query) {
        if ((searchMode == "company" || searchMode == "tag") && state.query.isNotBlank()) {
            kotlinx.coroutines.delay(500)
            if (searchMode == "company") vm.searchCompanies(state.query) else vm.searchTags(state.query)
        }
        if ((searchMode == "company" || searchMode == "tag") && state.query.isBlank()) {
            if (searchMode == "company") vm.searchCompanies("") else vm.searchTags("")
        }
    }

    LaunchedEffect(Unit) {
        vm.loadFilterVocabulary()
        // 之前这里判断 !state.loading，但 loading 初始就是 true，首屏会永远卡在加载。
        vm.ensureWorksLoaded()
    }

    // 滚到底部自动续页（对应规格里的“下滑最底：加载更多”）
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collect { last ->
                val current = vm.works.value
                if (current.cursor != null && !current.loadingMore && !current.loading && current.items.isNotEmpty()) {
                    if (last >= current.items.size - 6) vm.loadMoreWorks()
                }
            }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("作品", style = MaterialTheme.typography.titleLarge) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = { text ->
                        vm.setQuery(text)
                        // 这部作品本身是 R18 且没开 R18 显示时问一句，只问一次。
                        if (!settings.nsfw && text.length >= 2 && text != r18Asked && looksR18(text)) {
                            r18Asked = text
                            r18Prompt = text
                        } else if (!settings.nsfw && text.length >= 2 && text != r18Asked) {
                            vm.probeR18(text) { hit ->
                                if (hit) {
                                    r18Asked = text
                                    r18Prompt = text
                                }
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("搜索作品标题") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = { vm.setQuery(""); vm.reloadWorks() }) {
                                Icon(Icons.Rounded.Close, contentDescription = "清空")
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        when (searchMode) {
                            "company" -> vm.searchCompanies(state.query)
                            "tag" -> vm.searchTags(state.query)
                            else -> vm.reloadWorks()
                        }
                    }),
                )
                IconButton(onClick = { showFilter = true }) {
                    Box {
                        Icon(Icons.Rounded.FilterList, contentDescription = "筛选")
                        if (state.filter.activeCount > 0) {
                            Text(
                                text = state.filter.activeCount.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
            if (state.query.isNotBlank() || state.filter.companyId != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = searchMode == "work",
                        onClick = { searchMode = "work" },
                        label = { Text("作品", style = MaterialTheme.typography.labelMedium) },
                    )
                    FilterChip(
                        selected = searchMode == "company",
                        onClick = { searchMode = "company" },
                        label = { Text("会社 / 发行商", style = MaterialTheme.typography.labelMedium) },
                    )
                    FilterChip(
                        selected = searchMode == "tag",
                        onClick = { searchMode = "tag" },
                        label = { Text("标签", style = MaterialTheme.typography.labelMedium) },
                    )
                    if (state.filter.companyId != null) {
                        FilterChip(
                            selected = true,
                            onClick = { vm.clearCompanyFilter() },
                            label = { Text("会社：${state.filter.companyName ?: "已选"}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = "清除会社筛选", modifier = Modifier.size(16.dp)) },
                        )
                    }
                }
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(sortOptions.size) { i ->
                    val (key, label) = sortOptions[i]
                    FilterChip(
                        selected = state.sort == key,
                        onClick = { vm.setSort(key) },
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ),
                    )
                }
            }
            if (searchMode == "tag") {
                when {
                    tagSearch.loading -> LoadingBox()
                    tagSearch.hits.isEmpty() -> EmptyState(
                        tagSearch.error ?: "输入标签名开始搜索",
                        "如「猎奇」「姐系」「纯爱」「拔作」；点标签即可查看含该标签的全部作品。",
                    )
                    else -> LazyColumn(Modifier.fillMaxSize()) {
                        items(tagSearch.hits, key = { it.id }) { hit ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenTag(hit.id, hit.name) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        hit.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    if (hit.isSexual) {
                                        Text(
                                            "R18 标签",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                                Icon(
                                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHigh)
                        }
                    }
                }
            } else if (searchMode == "company" && state.filter.companyId == null) {
                when {
                    companySearch.loading -> LoadingBox()
                    companySearch.hits.isEmpty() -> EmptyState(
                        companySearch.error ?: "输入会社名开始搜索",
                        "支持会社 / 发行商 / 开发商名，如「柚子社」「Key」；点会社即可查看它的作品。",
                    )
                    else -> LazyColumn(Modifier.fillMaxSize()) {
                        items(companySearch.hits, key = { it.id }) { hit ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { vm.openCompany(hit.id, hit.name) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        hit.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    hit.latin?.let {
                                        Text(
                                            it,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Icon(
                                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHigh)
                        }
                    }
                }
            } else when {
                state.loading -> LoadingBox()
                state.items.isEmpty() -> EmptyState("没有匹配的作品", "换个关键词，或清掉筛选条件再试。")
                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    state = gridState,
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(state.items, key = { it.id }) { work ->
                        WorkGridCard(work = work) { onOpenWork(work.id) }
                    }
                    item {
                        Box(Modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.Center) {
                            Text(
                                when {
                                    state.loadingMore -> "正在加载后面 8 行…"
                                    state.cursor == null && state.items.size > 8 -> "已经到底了，共 ${state.items.size} 部"
                                    else -> ""
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showFilter) {
        ModalBottomSheet(onDismissRequest = { showFilter = false }, sheetState = sheetState) {
            FilterSheet(
                current = state.filter,
                tags = state.tags,
                onApply = {
                    showFilter = false
                    vm.applyFilter(it)
                },
                onReset = {
                    showFilter = false
                    vm.applyFilter(WorksFilter())
                },
            )
        }
    }
    val prompt = r18Prompt
    if (prompt != null) {
        AlertDialog(
            onDismissRequest = { r18Prompt = null },
            title = { Text("检测到 R18 关键词") },
            text = { Text("「$prompt」是 R18 作品，当前未开启 R18 显示，相关内容会被过滤。要到「内容」页开启吗？") },
            confirmButton = {
                TextButton(onClick = {
                    r18Prompt = null
                    onOpenContentSettings()
                }) { Text("去内容页开启") }
            },
            dismissButton = {
                TextButton(onClick = { r18Prompt = null }) { Text("暂不开启") }
            },
        )
    }
    ErrorDialog(state.error, networkHint = true) { vm.reloadWorks() }
}

/** 常见 R18 关键词（中英日都算），命中就提示开启 R18 显示。 */
private fun looksR18(text: String): Boolean {
    val t = text.lowercase()
    val words = listOf(
        "r18", "18禁", "成人", "里番", "エロ", "えっち", "凌辱", "调教", "調教", "痴汉", "痴漢",
        "触手", "觸手", "寝取", "ntr", "中出", "痴女", "露出", "兽", "獸", "孕", "近亲", "近親",
        "淫", "肉", "萝莉", "蘿莉", "少女", "强制", "強制", "异种", "異種",
    )
    return words.any { t.contains(it) }
}

@Composable
private fun FilterSheet(
    current: WorksFilter,
    tags: List<Tag>,
    onApply: (WorksFilter) -> Unit,
    onReset: () -> Unit,
) {
    var filter by remember { mutableStateOf(current) }
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        // 「重置 / 应用筛选」固定在标题右侧，不用滑到底部才能点。
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("筛选", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = onReset) { Text("重置") }
            TextButton(onClick = { onApply(filter) }) { Text("应用筛选") }
        }
        Spacer(Modifier.height(8.dp))
        Text("语言 / 汉化", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        ChipWrap(langOptions, filter.olang) { filter = filter.copy(olang = it) }
        Spacer(Modifier.height(16.dp))
        Text("平台", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        ChipWrap(platformOptions, filter.platform) { filter = filter.copy(platform = it) }
        Spacer(Modifier.height(16.dp))
        Text("年份", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        val years = listOf(2026, 2025, 2024, 2023, 2022, 2021, 2020)
        ChipWrap(years.map { it.toString() to "$it" }, filter.year?.toString()) {
            filter = filter.copy(year = it?.toInt())
        }
        Spacer(Modifier.height(16.dp))
        Text("评分下限", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        ChipWrap(listOf("8.0", "7.0", "6.0").map { it to "≥ $it" }, filter.minScore?.toString()) {
            filter = filter.copy(minScore = it?.toDouble())
        }
        Spacer(Modifier.height(16.dp))
        Text("标签", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        if (tags.isEmpty()) {
            Text("标签还在加载…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            ChipWrap(tags.take(30).map { it.id to it.name }, filter.tagId) { id ->
                filter = filter.copy(
                    tagId = id,
                    tagName = tags.firstOrNull { it.id == id }?.name,
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ChipWrap(options: List<Pair<String, String>>, selected: String?, onSelect: (String?) -> Unit) {
    // 用 FlowRow 的替代：固定三列网格，避免依赖实验性 API。
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (value, label) ->
                    FilterChip(
                        selected = selected == value,
                        onClick = { onSelect(if (selected == value) null else value) },
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        modifier = Modifier.size(width = 104.dp, height = 40.dp),
                    )
                }
            }
        }
    }
}
