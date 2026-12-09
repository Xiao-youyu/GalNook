package com.galnook.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import com.galnook.data.SupabaseAuth
import com.galnook.ui.GalViewModel
import kotlinx.coroutines.launch

/**
 * 登录 / 注册页。数据源 Supabase Auth（邮箱 + 密码）。
 * 兼容 Confirm email 开与关：注册后拿到会话直接回主界面；没拿到就提示去邮箱点验证链接。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthScreen(vm: GalViewModel, onBack: () -> Unit) {
    var isLogin by remember { mutableStateOf(true) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var nickname by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var pendingEmail by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    // 注册后若直接拿到会话（Confirm email 关闭时），自动视为登录成功并返回。
    // 读 revision：设置里改了端点/代理重建客户端后，这里跟着切到新状态流。
    val authRevision = SupabaseAuth.revision
    val status = remember(authRevision) { SupabaseAuth.statusFlow }
    if (status != null) {
        val st by status.collectAsState()
        LaunchedEffect(st) {
            if (st is io.github.jan.supabase.auth.status.SessionStatus.Authenticated) {
                Toast.makeText(context, "登录成功", Toast.LENGTH_SHORT).show()
                onBack()
            }
        }
    }

    fun friendlyError(e: Throwable): String {
        val raw = e.message ?: e::class.java.simpleName
        return when {
            raw.contains("Invalid login credentials") -> "邮箱或密码不正确，再试一次"
            raw.contains("User already registered") -> "这个邮箱已经注册过，切回「登录」直接登录"
            raw.contains("Email not confirmed") -> "邮箱还没验证：去收件箱点 Supabase 发来的验证链接，再回来登录"
            raw.contains("Password should be at least") -> "密码太短了，至少 6 位"
            raw.contains("email_address_invalid") || raw.contains("invalid") && raw.contains("email") -> "邮箱格式不被接受，换个常用邮箱"
            raw.contains("Connection reset") || raw.contains("SSL handshake") ->
                "连接被重置：当前网络访问不了 Supabase（国内直连常被墙）。开 VPN 后重试；GalNook 会自动在线路间切换重试"
            raw.contains("Unable to resolve") || raw.contains("imeout") ->
                "连不上 Supabase：DNS 解析失败或超时。检查网络后重试，必要时开 VPN；GalNook 会自动在线路间切换重试"
            raw.contains("every 60 seconds") || raw.contains("Too many") -> "操作太频繁，等一分钟再试"
            else -> raw
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isLogin) "登录" else "注册", style = MaterialTheme.typography.titleLarge) },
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(4.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = isLogin,
                    onClick = { isLogin = true; notice = null; errorText = null },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                ) { Text("登录") }
                SegmentedButton(
                    selected = !isLogin,
                    onClick = { isLogin = false; notice = null; errorText = null },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                ) { Text("注册") }
            }

            OutlinedTextField(
                value = email,
                onValueChange = { email = it.trim() },
                label = { Text("邮箱") },
                singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("密码") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                supportingText = { Text(if (isLogin) "登录已有账号" else "至少 6 位，建议字母数字混合") },
                modifier = Modifier.fillMaxWidth(),
            )
            if (!isLogin) {
                OutlinedTextField(
                    value = nickname,
                    onValueChange = { nickname = it.take(24) },
                    label = { Text("昵称（可选）") },
                    singleLine = true,
                    supportingText = { Text("最多 24 个字，留空则展示邮箱") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (errorText != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    SelectionContainer {
                        Text(
                            errorText!!,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            }
            if (notice != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        notice!!,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            Button(
                onClick = {
                    if (!email.contains("@") || password.length < 6) return@Button
                    busy = true; errorText = null; notice = null
                    scope.launch {
                        try {
                            if (isLogin) {
                                SupabaseAuth.signIn(email, password)
                                // 登录成功由 sessionStatus 流触发返回
                            } else {
                                val result = SupabaseAuth.signUp(email, password, nickname)
                                if (result == null) {
                                    // Confirm email 关闭：注册即登录，sessionStatus 已触发返回
                                } else {
                                    // Confirm email 开启：需要邮箱验证
                                    pendingEmail = email
                                    notice = "注册成功！请去邮箱点 Supabase 发来的验证链接（注意垃圾箱），验证后回来点「登录」。"
                                    isLogin = true
                                }
                            }
                        } catch (e: Throwable) {
                            errorText = friendlyError(e)
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = !busy && email.contains("@") && password.length >= 6,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.size(8.dp))
                }
                Text(if (isLogin) "登录" else "创建账号")
            }

            if (pendingEmail != null) {
                OutlinedButton(
                    onClick = {
                        busy = true
                        scope.launch {
                            try {
                                SupabaseAuth.resendConfirmation(pendingEmail!!)
                                notice = "验证邮件已重发，注意垃圾箱。"
                            } catch (e: Throwable) {
                                errorText = friendlyError(e)
                            } finally { busy = false }
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("没收到？重发验证邮件") }
            }

            Text(
                "账号数据保存在 Supabase（新加坡节点）；登录状态加密存在本机，卸载应用后需要重新登录。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}
