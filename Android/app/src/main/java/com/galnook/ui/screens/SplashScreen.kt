package com.galnook.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

/**
 * 开屏：纯背景色 + 应用图标 + 名称，最多停留 1 秒。
 *
 * 图标通过 Drawable 画到 Bitmap 上再显示：自适应图标（adaptive-icon XML）不能直接给
 * painterResource 解码，那样会抛异常导致启动崩溃。
 */
@Composable
fun SplashScreen() {
    val context = LocalContext.current
    val logo = remember {
        runCatching {
            val drawable = ContextCompat.getDrawable(context, com.galnook.R.mipmap.ic_launcher) ?: return@runCatching null
            val size = 192
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, size, size)
            drawable.draw(canvas)
            bitmap.asImageBitmap()
        }.getOrNull()
    }
    val scale = remember { Animatable(0.94f) }
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) { alpha.animateTo(1f, tween(320, easing = FastOutSlowInEasing)) }
    LaunchedEffect(Unit) { scale.animateTo(1f, tween(520, easing = FastOutSlowInEasing)) }

    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (logo != null) {
                Image(
                    bitmap = logo,
                    contentDescription = null,
                    modifier = Modifier.size(96.dp).scale(scale.value).alpha(alpha.value),
                )
            }
            Spacer(Modifier.height(18.dp))
            Text(
                "GalNook",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.alpha(alpha.value),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                com.galnook.BuildConfig.VERSION_NAME,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.alpha(alpha.value),
            )
        }
    }
}

/**
 * 本地模式专属开屏：横屏、纯色底、应用图标 + 「本地模式」。
 * 和主应用开屏区分开，进启动器前先过这一屏。
 */
@Composable
fun LocalSplashScreen() {
    val context = LocalContext.current
    val logo = remember {
        runCatching {
            val drawable = ContextCompat.getDrawable(context, com.galnook.R.mipmap.ic_launcher) ?: return@runCatching null
            val size = 192
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, size, size)
            drawable.draw(canvas)
            bitmap.asImageBitmap()
        }.getOrNull()
    }
    val alpha = remember { Animatable(0f) }
    val scale = remember { Animatable(0.9f) }
    LaunchedEffect(Unit) { alpha.animateTo(1f, tween(360, easing = FastOutSlowInEasing)) }
    LaunchedEffect(Unit) { scale.animateTo(1f, tween(560, easing = FastOutSlowInEasing)) }
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (logo != null) {
                Image(
                    bitmap = logo,
                    contentDescription = null,
                    modifier = Modifier.size(88.dp).scale(scale.value).alpha(alpha.value),
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                "本地模式",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.alpha(alpha.value),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "本机视觉小说启动器",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.alpha(alpha.value),
            )
        }
    }
}
