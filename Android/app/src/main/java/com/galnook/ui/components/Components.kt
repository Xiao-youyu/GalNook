package com.galnook.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.galnook.core.AppError
import com.galnook.core.Source
import com.galnook.core.WorkRating
import com.galnook.core.primaryRating
import com.galnook.core.WorkSummary

@Composable
fun CoverImage(
    url: String?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    // 详情页大封面不要白色占位块，保持空白让模糊背景透出来，图片加载完再滑入。
    placeholder: Boolean = true,
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = if (placeholder) {
            modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest)
        } else {
            modifier.clip(shape)
        },
    ) {
        if (url.isNullOrBlank()) {
            if (!placeholder) return@Box
            Icon(
                imageVector = Icons.Rounded.StarBorder,
                contentDescription = null,
                modifier = Modifier.align(Alignment.Center).size(28.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            // 固定解码尺寸 + 显式 memoryCacheKey：列表卡片与详情大封面复用同一张位图，
            // 避免切换页面时因为重新解码出现「封面短暂空白」。
            val context = androidx.compose.ui.platform.LocalContext.current
            val failed = androidx.compose.runtime.remember(url) {
                androidx.compose.runtime.mutableStateOf(false)
            }
            if (failed.value) {
                Box(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.BrokenImage,
                        contentDescription = null,
                        modifier = Modifier.size(26.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            AsyncImage(
                model = coil3.request.ImageRequest.Builder(context)
                    .data(url)
                    .size(360, 480)
                    .memoryCacheKey(url)
                    .build(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                onError = { failed.value = true },
                onSuccess = { failed.value = false },
            )
        }
    }
}

/** 评分必须带来源：不同来源刻度不同，不能混着当一个分数用。 */
@Composable
fun RatingRow(ratings: List<WorkRating>, modifier: Modifier = Modifier) {
    // 一个作品只展示一个评分：NextMoe > VNDB > 其它源。
    val shown = primaryRating(ratings)
    if (shown == null) {
        Text(
            text = "暂无评分",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier,
        )
        return
    }
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(shown).forEach { r ->
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                shape = RoundedCornerShape(6.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = r.display + r.scaleLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = r.sourceLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalAnimatedVisibilityScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

/**
 * 只有「刚刚点过的那张卡」才启用共享元素。
 * 首页 ↔ 作品这些 tab 之间的切换不会设置这个 id，所以不会出现封面飞入的转场。
 */
val LocalHeroId = staticCompositionLocalOf<String?> { null }

/** Kazumi 式封面共享元素：列表卡片与详情大封面用同一个 key，点击时封面飞入详情。 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.heroCover(id: String): Modifier {
    if (LocalHeroId.current != id) return this
    val shared = LocalSharedTransitionScope.current ?: return this
    val animated = LocalAnimatedVisibilityScope.current ?: return this
    return with(shared) {
        this@heroCover.sharedElement(
            sharedContentState = rememberSharedContentState(key = "cover-$id"),
            animatedVisibilityScope = animated,
            // 320ms 的缓动，避免默认 spring 回弹造成的「回原位」抖动。
            boundsTransform = { _, _ -> tween(320) },
        )
    }
}

@Composable
fun WorkGridCard(work: WorkSummary, onClick: () -> Unit) {
    Column(modifier = Modifier.clickable(onClick = onClick)) {
        CoverImage(
            url = work.coverUrl,
            modifier = Modifier.fillMaxWidth().aspectRatio(0.75f).heroCover(work.id),
            contentDescription = work.title,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = work.titleZh ?: work.title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        RatingRow(work.ratings)
    }
}

@Composable
fun WorkWideCard(work: WorkSummary, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        onClick = onClick,
        modifier = modifier.width(148.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            CoverImage(
                url = work.coverUrl,
                modifier = Modifier.fillMaxWidth().aspectRatio(0.75f).heroCover(work.id),
                contentDescription = work.title,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = work.titleZh ?: work.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            RatingRow(work.ratings)
        }
    }
}

@Composable
fun SectionHeader(title: String, subtitle: String? = null, trailing: @Composable (() -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun SourceHint(source: Source, fallbackReason: String?) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Column(Modifier.padding(8.dp)) {
            Text("数据来源：${source.label}", style = MaterialTheme.typography.labelSmall)
            if (fallbackReason != null) {
                Text(
                    "主源不可用，已自动切换次源：" + fallbackReason.take(120),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun EmptyState(title: String, description: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Rounded.SearchOff,
            contentDescription = null,
            modifier = Modifier.size(40.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun LoadingBox(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

/** 报错弹窗：内容可复制，长按不行也有明确的复制按钮。 */
@Composable
fun ErrorDialog(error: AppError?, networkHint: Boolean = false, onDismiss: () -> Unit) {
    if (error == null) return
    val clipboard = LocalClipboardManager.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.ErrorOutline, contentDescription = null) },
        title = { Text(error.title) },
        text = {
            Column {
                Text(
                    text = error.detail,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 12,
                    overflow = TextOverflow.Ellipsis,
                )
                if (networkHint) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "如果一直失败，通常是当前网络到不了数据源：可以试试开启 VPN，或切换到其他网络（例如换个 Wi-Fi/流量）后再重试。",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                clipboard.setText(AnnotatedString(error.copyable()))
                onDismiss()
            }) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("复制错误信息")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}

@Composable
fun StarPicker(score: Double?, modifier: Modifier = Modifier, onScore: (Double) -> Unit) {
    Row(modifier = modifier) {
        for (i in 1..5) {
            val filled = (score ?: 0.0) >= i
            IconButton(onClick = { onScore(if (score == i.toDouble()) 0.0 else i.toDouble()) }) {
                Icon(
                    imageVector = if (filled) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    contentDescription = "$i 星",
                    tint = if (filled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                )
            }
        }
    }
}

@Composable
fun Divider() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant),
    )
}

@Composable
fun CountChip(text: String, color: Color = MaterialTheme.colorScheme.primaryContainer) {
    Surface(color = color, shape = RoundedCornerShape(8.dp)) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

/** 骨架块：详情页/补充区块加载时用它占位，避免一屏空白。 */
@Composable
fun SkeletonBlock(modifier: Modifier = Modifier, alpha: Float = 0.5f) {
    Box(
        modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha)),
    )
}
