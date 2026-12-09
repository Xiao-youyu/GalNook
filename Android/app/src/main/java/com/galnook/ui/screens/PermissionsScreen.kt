package com.galnook.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.galnook.ui.GalViewModel

/**
 * 权限页：一项一张卡，标题、用途、当前状态、可以去哪里改，四件事对得上。
 * 状态只有三种：已允许 / 未允许 / 无需授权。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionsScreen(vm: GalViewModel, onBack: () -> Unit) {
    val profile by vm.profile.collectAsState()
    val context = LocalContext.current

    val notificationGranted = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    val appListGranted = profile.appListGranted
    val overlayGranted = Settings.canDrawOverlays(context)

    fun openAppSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun openOverlaySettings() {
        val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { vm.refreshInstalled(force = true) }

    val grantedCount = listOf(appListGranted, notificationGranted, overlayGranted).count { it }

    SettingsPage("权限", onBack) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            shape = RoundedCornerShape(20.dp),
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    "已允许 $grantedCount / 3 项",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "这些权限只在本机使用，不会上传任何数据，随时可以在系统设置里收回。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        PermissionCard(
            title = "应用列表",
            description = "读取已安装应用的名称，用来判断这部作品是不是已经装在手机上。未允许时只能看到系统应用，检测不到游戏。",
            granted = appListGranted,
            grantedDetail = if (profile.installed.isEmpty()) "已允许" else "已允许（${profile.installed.count { !it.system }} 个应用）",
            action = if (appListGranted) "去设置" else "去授权",
            onAction = ::openAppSettings,
            extra = {
                TextButton(onClick = { vm.refreshInstalled(force = true) }) {
                    Text(if (profile.scanning) "检测中…" else "重新检测")
                }
            },
        )

        Spacer(Modifier.height(12.dp))
        PermissionCard(
            title = "通知",
            description = "下载完成、攻略导入结果等提示会走系统通知。",
            granted = notificationGranted,
            action = if (notificationGranted) "去设置" else "去授权",
            onAction = {
                if (Build.VERSION.SDK_INT >= 33) {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    openAppSettings()
                }
            },
        )

        Spacer(Modifier.height(12.dp))
        PermissionCard(
            title = "显示在其他应用上层",
            description = "悬浮攻略需要它：退到桌面、切进游戏之后窗口还在，可以拖动、长按任意一角缩放。",
            granted = overlayGranted,
            action = if (overlayGranted) "去设置" else "去授权",
            onAction = ::openOverlaySettings,
        )

        Spacer(Modifier.height(12.dp))
        PermissionCard(
            title = "网络",
            description = "访问 NextMoe、VNDB、SearchGal 等数据源，安装时已授予。",
            granted = true,
            grantedDetail = "已允许",
            action = null,
            onAction = {},
        )

        Spacer(Modifier.height(12.dp))
        PermissionCard(
            title = "下载目录",
            description = "文件保存在应用专属目录，不需要额外授权，卸载应用时一起删除。",
            granted = null,
            action = null,
            onAction = {},
        )
        Spacer(Modifier.height(24.dp))
    }
}

/** 一条权限：标题与用途在左，状态徽章在右上，底部一个动作按钮。granted 为 null 表示不需要授权。 */
@Composable
private fun PermissionCard(
    title: String,
    description: String,
    granted: Boolean?,
    grantedDetail: String = "已允许",
    action: String?,
    onAction: () -> Unit,
    extra: (@Composable () -> Unit)? = null,
) {
    val badgeColor = when (granted) {
        true -> MaterialTheme.colorScheme.primaryContainer
        false -> MaterialTheme.colorScheme.errorContainer
        null -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val badgeTextColor = when (granted) {
        true -> MaterialTheme.colorScheme.onPrimaryContainer
        false -> MaterialTheme.colorScheme.onErrorContainer
        null -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                Surface(color = badgeColor, shape = RoundedCornerShape(50)) {
                    Text(
                        text = when (granted) {
                            true -> grantedDetail
                            false -> "未允许"
                            null -> "无需授权"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeTextColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (action != null || extra != null) {
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    extra?.invoke()
                    if (action != null) {
                        TextButton(onClick = onAction) { Text(action) }
                    }
                }
            }
        }
    }
}
