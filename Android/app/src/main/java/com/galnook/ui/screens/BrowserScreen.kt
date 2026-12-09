package com.galnook.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.galnook.data.PanSite

/**
 * 页面里动态视口单位（dvh/svh/lvh）的兜底：老 WebView 不认这些单位，
 * 整条 height 声明会被丢掉，贴底弹层就跑出屏幕。
 */
private const val DVH_FALLBACK_JS = """(function(){
  try {
    if (window.CSS && CSS.supports && CSS.supports('height', '1dvh')) { return; }
    var apply = function(){
      var nodes = document.querySelectorAll('style');
      var css = '';
      for (var i = 0; i < nodes.length; i++) { css += nodes[i].textContent || ''; }
      if (css.indexOf("dvh") < 0 && css.indexOf("svh") < 0 && css.indexOf("lvh") < 0) { return; }
      var fixed = css.replace(/(\d+(?:\.\d+)?)(dvh|svh|lvh)/g, function(m, n){ return n + 'vh'; });
      var style = document.getElementById('galnook-vh-fallback');
      if (!style) {
        style = document.createElement('style');
        style.id = 'galnook-vh-fallback';
        document.head.appendChild(style);
      }
      style.textContent = fixed;
    };
    apply();
    var n = 0;
    var timer = setInterval(function(){ apply(); if (++n >= 12) { clearInterval(timer); } }, 1000);
    if (window.MutationObserver && document.head) {
      var mo = new MutationObserver(function(){ apply(); });
      mo.observe(document.head, { childList: true, subtree: true });
      setTimeout(function(){ mo.disconnect(); }, 15000);
    }
  } catch (e) { }
})();"""

/**
 * Tailwind v4 把 -translate-x/y 编译成 CSS 的 translate 独立属性（Chrome 104+）。
 * 老 WebView 丢掉声明后，弹层停在 top:50%/left:50%，看上去就是「偏到屏幕下方、底部溢出」。
 * 只修真的溢出的那个节点，正常弹层一点不动。
 */
private const val TRANSFORM_FALLBACK_JS = """(function(){
  try {
    if (window.CSS && CSS.supports && CSS.supports('translate', '1px')) { return; }
    if (window.__galnookTransformHooked) { return; }
    window.__galnookTransformHooked = true;
    var fix = function(){
      var list = document.querySelectorAll('[role="dialog"],[role="alertdialog"]');
      for (var i = 0; i < list.length; i++) {
        var el = list[i];
        var r = el.getBoundingClientRect();
        if (r.height < 80) { continue; }
        if (r.bottom <= window.innerHeight + 4 && r.top >= 0) { continue; }
        el.style.setProperty('transform', 'translate(-50%,-50%)', 'important');
        el.style.setProperty('top', '50%', 'important');
        el.style.setProperty('left', '50%', 'important');
        el.style.setProperty('max-height', '86vh', 'important');
        el.style.setProperty('overflow-y', 'auto', 'important');
      }
    };
    fix();
    var n = 0;
    var timer = setInterval(function(){ fix(); if (++n >= 10) { clearInterval(timer); } }, 800);
    if (window.MutationObserver && document.body) {
      var mo = new MutationObserver(function(){ fix(); });
      mo.observe(document.body, { childList: true, subtree: true });
      setTimeout(function(){ mo.disconnect(); }, 12000);
    }
  } catch (e) { }
})();"""

/** 网盘页面一律按桌面端访问：手机版登录页经常缺功能，桌面版才是完整页面（参考 YunX 的 WebView 登录）。 */
private const val DESKTOP_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

private fun isPanUrl(url: String): Boolean =
    com.galnook.data.PanResolver.match(url) != null ||
        com.galnook.data.PanAccounts.loginUrls.values.any { url.startsWith(it) }

private fun applyDesktop(view: WebView) {
    view.settings.userAgentString = DESKTOP_UA
    view.settings.useWideViewPort = true
    view.settings.loadWithOverviewMode = true
    view.settings.setSupportZoom(true)
    view.settings.builtInZoomControls = true
    view.settings.displayZoomControls = false
}

/** 数一下正文去空白后的长度，判断是不是整页空白。 */
private const val BLANK_CHECK_JS = """"(function(){
  try { return (document.body && document.body.innerText || '').replace(/\s/g, '').length; }
  catch (e) { return -1; }
})()""""

/**
 * 应用内浏览器。整屏盖在导航之上，返回即关闭。
 *
 * 用 WebView 而不是系统浏览器，是因为网盘解析要拿登录态：只有应用自己的 Cookie 存储
 * 才能被解析逻辑读到。站点渲染差异靠 dvh / transform 两段兜底 + 桌面版开关解决。
 */
@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(
    url: String,
    onBack: () -> Unit,
    onDownload: (String, String, String, String) -> Unit,
    onResolvePan: (String) -> Unit = {},
    panEnabled: Boolean = true,
) {
    val context = LocalContext.current
    var webView by remember { mutableStateOf<WebView?>(null) }
    var title by remember { mutableStateOf("") }
    var currentUrl by remember { mutableStateOf(url) }
    var progress by remember { mutableStateOf(0) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var blankPage by remember { mutableStateOf(false) }
    var panPrompt by remember { mutableStateOf<PanSite?>(null) }
    var panLoading by remember { mutableStateOf(false) }

    // 从资源列表直接点网盘分享链接时，页面还没开始导航，shouldOverrideUrlLoading 不会触发；
    // 这里在打开前就判一次，直接弹解析。
    LaunchedEffect(url) {
        if (!panEnabled) return@LaunchedEffect
        com.galnook.data.PanResolver.match(url)?.let { panPrompt = it }
    }


    BackHandler {
        val wv = webView
        if (wv != null && wv.canGoBack()) wv.goBack() else onBack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        title.ifBlank { currentUrl.removePrefix("https://").removePrefix("http://") },
                        maxLines = 1,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = {
                        val wv = webView
                        if (wv != null && wv.canGoBack()) wv.goBack() else onBack()
                    }) { Icon(Icons.Rounded.ArrowBack, contentDescription = "返回") }
                },
                actions = {
                    IconButton(onClick = { webView?.reload() }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "刷新")
                    }
                    IconButton(onClick = { com.galnook.core.InAppBrowser.open(context, currentUrl) }) {
                        Icon(Icons.Rounded.OpenInBrowser, contentDescription = "用系统浏览器打开")
                    }
                    IconButton(onClick = onBack) {
                        Icon(Icons.Rounded.Close, contentDescription = "关闭")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            Column(Modifier.fillMaxSize()) {
                if (progress in 1..99) {
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.javaScriptCanOpenWindowsAutomatically = true
                            settings.setSupportMultipleWindows(true)
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                            settings.mediaPlaybackRequiresUserGesture = false
                            settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            setDownloadListener { downloadUrl, _, contentDisposition, mimetype, _ ->
                                val name = android.webkit.URLUtil.guessFileName(downloadUrl, contentDisposition, mimetype)
                                // 直链防盗链通常校验 Referer 和会话 Cookie，一样都不能少：
                                // Referer 取当前页面地址，Cookie 取 CookieManager 里目标域名的会话。
                                val referer = url.orEmpty()
                                val siteCookie = android.webkit.CookieManager.getInstance().getCookie(downloadUrl).orEmpty()
                                onDownload(downloadUrl, name, referer, siteCookie)
                                Toast.makeText(context, "已加入下载：$name", Toast.LENGTH_SHORT).show()
                            }
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    progress = newProgress
                                }

                                // window.open / target=_blank：新建窗口的 URL 接回当前视图加载，
                                // 资源站点的「下载」按钮大量用这种方式，不接住就点了没反应。
                                override fun onCreateWindow(
                                    view: WebView?,
                                    isDialog: Boolean,
                                    isUserGesture: Boolean,
                                    resultMsg: android.os.Message?,
                                ): Boolean {
                                    val main = view ?: return false
                                    val msg = resultMsg ?: return false
                                    val transport = msg.obj as? WebView.WebViewTransport ?: return false
                                    val temp = WebView(main.context)
                                    temp.webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(
                                            v: WebView?,
                                            request: WebResourceRequest?,
                                        ): Boolean {
                                            val target = request?.url?.toString() ?: return false
                                            if (!target.startsWith("http://") && !target.startsWith("https://")) return false
                                            val site = if (panEnabled) com.galnook.data.PanResolver.match(target) else null
                                            if (site != null) {
                                                currentUrl = target
                                                panPrompt = site
                                                return true
                                            }
                                            if (isPanUrl(target)) applyDesktop(main)
                                            main.loadUrl(target)
                                            return true
                                        }
                                    }
                                    transport.webView = temp
                                    msg.sendToTarget()
                                    return true
                                }

                                // alert / confirm：不实现的话页面 JS 弹窗会被吞掉，看起来像点了没反应。
                                override fun onJsAlert(
                                    view: WebView?,
                                    url: String?,
                                    message: String?,
                                    result: android.webkit.JsResult?,
                                ): Boolean {
                                    android.app.AlertDialog.Builder(context)
                                        .setMessage(message.orEmpty())
                                        .setPositiveButton("确定") { _, _ -> result?.confirm() }
                                        .setOnCancelListener { result?.cancel() }
                                        .show()
                                    return true
                                }

                                override fun onJsConfirm(
                                    view: WebView?,
                                    url: String?,
                                    message: String?,
                                    result: android.webkit.JsResult?,
                                ): Boolean {
                                    android.app.AlertDialog.Builder(context)
                                        .setMessage(message.orEmpty())
                                        .setPositiveButton("确定") { _, _ -> result?.confirm() }
                                        .setNegativeButton("取消") { _, _ -> result?.cancel() }
                                        .setOnCancelListener { result?.cancel() }
                                        .show()
                                    return true
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?,
                                ) {
                                    super.onReceivedError(view, request, error)
                                    if (request?.isForMainFrame == true) {
                                        loadError = "加载失败：${error?.description ?: "网络错误"}"
                                    }
                                }

                                override fun onReceivedHttpError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    response: WebResourceResponse?,
                                ) {
                                    super.onReceivedHttpError(view, request, response)
                                    if (request?.isForMainFrame == true) {
                                        loadError = "站点返回 HTTP ${response?.statusCode ?: 0}，可能需要切换网络或稍后重试。"
                                    }
                                }

                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    super.onPageStarted(view, url, favicon)
                                    if (url != null) currentUrl = url
                                    loadError = null
                                    blankPage = false
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    view?.title?.takeIf { it.isNotBlank() }?.let { title = it }
                                    view?.evaluateJavascript(DVH_FALLBACK_JS, null)
                                    view?.evaluateJavascript(TRANSFORM_FALLBACK_JS, null)
                                    view?.evaluateJavascript(BLANK_CHECK_JS) { value ->
                                        val length = value?.trim()?.trim('"')?.toIntOrNull() ?: -1
                                        blankPage = length in 0..4
                                    }
                                }

                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): Boolean {
                                    val target = request?.url?.toString() ?: return false
                                    if (!target.startsWith("http://") && !target.startsWith("https://")) return false
                                    val site = if (panEnabled) com.galnook.data.PanResolver.match(target) else null
                                    if (site != null) {
                                        currentUrl = target
                                        panPrompt = site
                                        return true
                                    }
                                    // 网盘域名按桌面端访问，登录页才是完整版。
                                    if (isPanUrl(target)) applyDesktop(view ?: return false)
                                    return false
                                }
                            }
                            if (isPanUrl(url)) applyDesktop(this)
                            loadUrl(url)
                            webView = this
                        }
                    },
                    update = { webView = it },
                )
            }
            val error = loadError
            if (error != null) {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(12.dp).align(Alignment.TopCenter),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(error, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { loadError = null; webView?.reload() }) { Text("重试") }
                            TextButton(onClick = { com.galnook.core.InAppBrowser.open(context, currentUrl) }) {
                                Text("用浏览器打开")
                            }
                            TextButton(onClick = { loadError = null }) { Text("知道了") }
                        }
                    }
                }
            } else if (blankPage) {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(12.dp).align(Alignment.TopCenter),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text("这一页几乎是空白", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "有的网盘整页空白 = 系统 WebView 太旧，单页应用跑不起来；蓝奏云这类传统页面照常显示下载页。",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { blankPage = false; webView?.reload() }) { Text("重试") }
                            TextButton(onClick = { com.galnook.core.InAppBrowser.open(context, currentUrl) }) {
                                Text("用浏览器打开")
                            }
                            TextButton(onClick = { blankPage = false }) { Text("知道了") }
                        }
                    }
                }
            }
        }
    }

    val prompt = panPrompt
    if (prompt != null) {
        AlertDialog(
            onDismissRequest = { panPrompt = null },
            title = { Text("解析网盘分享") },
            text = {
                Column {
                    Text(
                        "识别到${prompt.name}分享链接，可以在应用内直接解析出直链，不用打开网盘网页版。" +
                            "需要登录的网盘先在「设置 → 网盘解析 → 管理网盘账号」里登录一次。",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (panLoading) {
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("正在解析…", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !panLoading,
                    onClick = {
                        val target = currentUrl
                        panLoading = true
                        panPrompt = null
                        onResolvePan(target)
                    },
                ) { Text("去解析") }
            },
            dismissButton = {
                TextButton(onClick = {
                    panPrompt = null
                    webView?.loadUrl(currentUrl)
                }) { Text("用浏览器打开") }
            },
        )
    }
}
