package com.galnook.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.galnook.data.PanAccounts
import com.galnook.data.PanResolver

/**
 * 网盘账号：在这里登录各网盘网页版，登录后 Cookie 存在本机，解析分享链接时直接用这份登录态。
 * 不做账号密码表单，也不把任何凭证发到第三方——就是各网盘自己的登录页。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PanAccountsScreen(
    onBack: () -> Unit,
    onLogin: (String) -> Unit,
) {
    var version by remember { mutableIntStateOf(0) }
    // 退出登录后改这个值就会重组整页，状态立刻刷新（读一次即可触发）。
    @Suppress("UNUSED_VARIABLE")
    val refreshKey = version
    SettingsPage("网盘账号", onBack) {
        Column(Modifier.fillMaxWidth()) {
            Spacer(Modifier.height(6.dp))
            Text(
                "登录后，应用内浏览器打开该网盘的分享页就能直接解析出直链，不需要外部解析接口。" +
                    "Cookie 只保存在本机，退出登录会一并清掉。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            PanResolver.sites.forEach { site ->
                val canLogin = PanAccounts.loginUrls.containsKey(site.id)
                val loggedIn = PanAccounts.isLoggedIn(site.id)
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            site.name,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            when {
                                loggedIn -> "已登录"
                                site.builtIn -> "免登录可解析"
                                canLogin -> "未登录"
                                else -> "暂未内置解析"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (loggedIn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (canLogin) {
                        if (loggedIn) {
                            TextButton(onClick = {
                                PanAccounts.clear(site.id)
                                PanAccounts.clearWebViewCookie(site.id)
                                version++
                            }) { Text("退出") }
                        } else {
                            TextButton(onClick = { onLogin(site.id) }) { Text("登录") }
                        }
                    } else {
                        Text(
                            if (site.builtIn) "内置" else "—",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "点「登录」会用系统默认浏览器（Chrome）打开该网盘的登录页，页面渲染和手机上浏览器完全一致。" +
                    "注意：浏览器里的登录态属于浏览器，应用自己读不到，所以免登录就能列的分享（蓝奏云、夸克/UC 公开分享）" +
                    "照常解析，115、百度、123 这类必须先登录的分享目前会提示「需要登录」。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * 网盘网页版登录页：在应用内的 WebView 里登录，点「保存登录状态」把 Cookie 取出来存好。
 *
 * 为什么不用系统浏览器：Chrome 的登录态属于 Chrome 自己的 Cookie 存储，应用读不到，
 * 所以在浏览器里登录完回来，解析仍然会提示「需要登录」。只有应用自己的 WebView
 * 才能把登录态读出来交给网盘接口用。
 */
@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PanLoginScreen(
    siteId: String,
    siteName: String,
    url: String,
    onBack: () -> Unit,
    onSaved: (Boolean) -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var progress by remember { mutableStateOf(0) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var saving by remember { mutableStateOf(false) }

    fun saveSession() {
        val wv = webView
        if (wv == null || saving) return
        saving = true
        if (siteId == "pan123") {
            wv.evaluateJavascript("(function(){try{return localStorage.getItem('authorToken')||''}catch(e){return ''}})()") { raw ->
                val token = raw?.trim()?.trim('"').orEmpty()
                if (token.isNotEmpty()) {
                    com.galnook.data.PanAccounts.saveToken(siteId, token)
                }
                val cookie = com.galnook.data.PanAccounts.readCookieFromWebView(siteId)
                if (cookie.isNotBlank()) com.galnook.data.PanAccounts.save(siteId, cookie)
                saving = false
                val ok = token.isNotEmpty() || cookie.isNotBlank()
                Toast.makeText(
                    context,
                    if (ok) "登录状态已保存" else "还没读到登录状态，先在页面里完成登录",
                    Toast.LENGTH_SHORT,
                ).show()
                onSaved(ok)
                if (ok) onBack()
            }
        } else {
            val cookie = com.galnook.data.PanAccounts.readCookieFromWebView(siteId)
            saving = false
            if (cookie.isBlank()) {
                Toast.makeText(context, "还没读到登录状态，先在页面里完成登录", Toast.LENGTH_SHORT).show()
            } else {
                com.galnook.data.PanAccounts.save(siteId, cookie)
                Toast.makeText(context, "登录状态已保存", Toast.LENGTH_SHORT).show()
                onSaved(true)
                onBack()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("登录$siteName", maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, contentDescription = "返回") }
                },
                actions = {
                    TextButton(onClick = { saveSession() }, enabled = !saving) {
                        Text(if (saving) "保存中…" else "保存登录状态")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (progress in 1..99) {
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            androidx.compose.ui.viewinterop.AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        // 网盘登录页按桌面端访问（参考 YunX）：手机版页面经常登录不完整。
                        settings.userAgentString =
                            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true
                        settings.setSupportZoom(true)
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        webViewClient = WebViewClient()
                        webChromeClient = object : android.webkit.WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                progress = newProgress
                            }
                        }
                        loadUrl(url)
                        webView = this
                    }
                },
                update = { webView = it },
            )
        }
    }
}
