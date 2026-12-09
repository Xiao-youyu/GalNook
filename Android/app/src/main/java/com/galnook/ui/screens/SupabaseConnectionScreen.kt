package com.galnook.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.galnook.data.SupabaseAuth
import com.galnook.ui.GalViewModel

/**
 * Supabase 连接设置。国内直连 supabase.co 的 TLS 握手常被运营商重置（Connection reset by peer），
 * 这里给两条真实出路，保存后立即重建客户端，旧登录态加密保存不受影响：
 * 1. 自建反代端点：填完整 Supabase 反代域名（https://…），留空直连官方；
 * 2. HTTP 代理端口：手机上有 Clash / v2rayNG 等本地代理时填 127.0.0.1 + 端口，只有 Supabase 流量走代理。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SupabaseConnectionScreen(vm: GalViewModel, onBack: () -> Unit) {
    val settings by vm.settingsState.collectAsState()
    val context = LocalContext.current
    var endpoint by remember { mutableStateOf(settings.supabaseEndpoint) }
    var proxyHost by remember { mutableStateOf(settings.supabaseProxyHost) }
    var proxyPort by remember { mutableStateOf(if (settings.supabaseProxyPort > 0) settings.supabaseProxyPort.toString() else "") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Supabase 连接", style = MaterialTheme.typography.titleLarge) },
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
            Text(
                "当前端点：" + SupabaseAuth.effectiveEndpoint().ifBlank { "（未配置 Supabase）" },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "直连被重置（SSL handshake aborted / Connection reset）时二选一：" +
                    "① 手机开代理软件，在下面填它的本地端口（如 Clash 默认 7890），只有登录请求走代理；" +
                    "② 有自己的服务器/域名时部署 Supabase 反代，把反代地址填到端点里。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))

            OutlinedTextField(
                value = endpoint,
                onValueChange = { endpoint = it.trim() },
                label = { Text("自建反代端点（可选）") },
                placeholder = { Text("https://你的反代域名") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                supportingText = { Text("留空 = 直连官方 supabase.co；填了则以它为准，需与官方项目同源反代") },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = proxyHost,
                    onValueChange = { proxyHost = it.trim() },
                    label = { Text("代理主机（可选）") },
                    placeholder = { Text("127.0.0.1") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                OutlinedTextField(
                    value = proxyPort,
                    onValueChange = { proxyPort = it.filter { c -> c.isDigit() }.take(5) },
                    label = { Text("端口") },
                    placeholder = { Text("7890") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.width(120.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "代理只作用于 Supabase 登录请求，作品数据源仍直连。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = {
                    val port = proxyPort.toIntOrNull() ?: 0
                    vm.updateSupabaseConnection(endpoint, proxyHost, port)
                    Toast.makeText(context, "已保存并重连", Toast.LENGTH_SHORT).show()
                    onBack()
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("保存") }
            Spacer(Modifier.height(24.dp))
        }
    }
}
