package com.galnook.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.galnook.core.WorkSummary
import com.galnook.ui.GalViewModel
import com.galnook.ui.components.CoverImage
import com.galnook.ui.components.heroCover
import com.galnook.ui.components.EmptyState
import com.galnook.ui.components.ErrorDialog
import com.galnook.ui.components.LoadingBox
import com.galnook.ui.components.RatingRow
import com.galnook.ui.components.SectionHeader
import com.galnook.ui.components.SourceHint
import com.galnook.ui.components.WorkWideCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: GalViewModel, onOpenWork: (String) -> Unit, onOpenDownloads: () -> Unit) {
    val state by vm.home.collectAsState()
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.primary,
                                            MaterialTheme.colorScheme.tertiary,
                                        ),
                                    ),
                                ),
                        )
                        Spacer(Modifier.size(10.dp))
                        Column {
                            Text("GalNook", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Galgame 作品库",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onOpenDownloads) {
                        Icon(Icons.Rounded.Download, contentDescription = "下载")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            SourceHint(state.source, state.fallbackReason)
            if (state.loading && state.recommendations.isEmpty()) {
                LoadingBox()
            }
            if (state.recommendations.isNotEmpty()) {
                SectionHeader("编辑推荐", "来自 NextMoe 多源对齐目录")
                RecommendationPager(state.recommendations.take(6), onOpenWork)
            }
            if (state.recent.isNotEmpty()) {
                SectionHeader("最近游玩", "在网络里看过的作品")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(state.recent, key = { it.id }) { work ->
                        WorkWideCard(work = work, onClick = { onOpenWork(work.id) })
                    }
                }
            }
            if (state.weekly.isNotEmpty()) {
                SectionHeader("本周热门", "按 NextMoe 站内评分排序")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(state.weekly, key = { it.id }) { work ->
                        WorkWideCard(work = work, onClick = { onOpenWork(work.id) })
                    }
                }
            }
            if (state.highest.isNotEmpty()) {
                SectionHeader("高分作品", "按 VNDB 评分排序 · 刻度 100 分制")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(state.highest, key = { it.id }) { work ->
                        WorkWideCard(work = work, onClick = { onOpenWork(work.id) })
                    }
                }
            }
            if (!state.loading && state.recommendations.isEmpty() && state.error == null) {
                EmptyState("没有拿到数据", "下拉刷新或到「作品」页搜索；如果网络不可用，请检查连接。")
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    ErrorDialog(state.error, networkHint = true) { vm.refreshHome() }
}

@Composable
private fun RecommendationPager(items: List<WorkSummary>, onOpenWork: (String) -> Unit) {
    if (items.isEmpty()) return
    val pagerState = rememberPagerState(pageCount = { items.size })
    Column {
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 16.dp),
            pageSpacing = 12.dp,
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            val work = items[page]
            Card(
                onClick = { onOpenWork(work.id) },
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
                Row(modifier = Modifier.padding(12.dp)) {
                    CoverImage(
                        url = work.coverUrl,
                        modifier = Modifier.size(width = 96.dp, height = 128.dp).heroCover(work.id),
                        contentDescription = work.title,
                    )
                    Spacer(Modifier.size(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(12.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("编辑推荐", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = work.titleZh ?: work.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = listOfNotNull(work.company, work.releaseDate).joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                        )
                        Spacer(Modifier.height(8.dp))
                        RatingRow(work.ratings)
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            repeat(items.size) { i ->
                Box(
                    modifier = Modifier
                        .padding(horizontal = 3.dp)
                        .size(if (i == pagerState.currentPage) 8.dp else 6.dp)
                        .clip(CircleShape)
                        .background(
                            if (i == pagerState.currentPage) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant,
                        ),
                )
            }
        }
    }
}
