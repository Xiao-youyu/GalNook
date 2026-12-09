package com.galnook

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.runtime.CompositionLocalProvider
import com.galnook.ui.components.LocalAnimatedVisibilityScope
import com.galnook.ui.components.LocalSharedTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import com.galnook.data.GalDatabase
import com.galnook.data.GalRepository
import com.galnook.data.SettingsStore
import com.galnook.ui.GalViewModel
import com.galnook.ui.screens.DetailScreen
import com.galnook.ui.screens.HomeScreen
import com.galnook.ui.screens.ProfileScreen
import com.galnook.ui.screens.TagWorksScreen
import com.galnook.ui.screens.RoutesScreen
import com.galnook.ui.screens.WorksScreen
import com.galnook.ui.theme.GalNookTheme

class GalNookApp : Application() {
    lateinit var repository: GalRepository
        private set
    lateinit var settings: SettingsStore
        private set

    override fun onCreate() {
        super.onCreate()
        com.galnook.data.PanAccounts.init(this)
        com.galnook.data.CrashHandler.install(this)
        settings = SettingsStore(this)
        com.galnook.data.SupabaseAuth.init(this, settings)
        val db = GalDatabase(this)
        repository = GalRepository(db)
        SingletonImageLoader.setSafe { context ->
            ImageLoader.Builder(context)
                .components { add(OkHttpNetworkFetcherFactory()) }
                .crossfade(true)
                // Coil3 默认不开磁盘缓存：封面、画廊、表情包每次冷启动都重新下载，
                // 是「应用打开后图慢慢刷出来」的主要原因。给它一个 256MB 的磁盘缓存。
                .diskCache {
                    coil3.disk.DiskCache.Builder()
                        .directory(com.galnook.util.PathUtil.path(context.cacheDir.resolve("image_cache").absolutePath))
                        .maxSizeBytes(256L * 1024 * 1024)
                        .build()
                }
                .build()
        }
    }
}

private data class Tab(val route: String, val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

private val tabs = listOf(
    Tab("home", "首页", Icons.Rounded.Home),
    Tab("works", "作品", Icons.Rounded.Search),
    Tab("routes", "攻略", Icons.Rounded.Route),
    Tab("profile", "我的", Icons.Rounded.Person),
)

private const val DISCLAIMER = """GalNook 免责声明与使用协议

一、服务性质
本应用是面向 Galgame 的信息索引与个人记录工具，仅提供作品元数据（标题、会社、发售日、标签、角色、简介、评分、攻略文本）的检索与展示，不存储、不托管、不传播任何游戏本体、破解补丁或汉化补丁文件。

二、数据来源与准确性
作品数据来自 NextMoe、VNDB、月幕（Ymgal）、CnGal、SearchGal 等第三方公开接口，版权归各自权利人所有。第三方数据可能延迟、缺失、机翻或错误，本应用不对其完整性、准确性、时效性作任何明示或默示担保。

三、第三方链接
应用内的下载、商店、词条等链接均指向第三方站点。您与第三方之间的访问、下载、支付等行为仅受该第三方条款约束，本应用不参与、不担保、不承担由此产生的任何责任。

四、合法使用
您承诺仅在所在国家或地区法律允许的范围内使用本应用，不利用本应用从事侵犯著作权、传播违法信息或其他违反法律法规的行为。因您自身行为导致的一切法律后果由您自行承担。

五、年龄与内容分级
本应用默认过滤成人内容。开启后可能展示成人向、性描写或暴力题材的作品信息，可能影响身心健康。未满 18 周岁者不得开启；已满 18 周岁者应自行判断并承担后果。

六、责任限制
在适用法律允许的最大范围内，本应用及其开发者不对因使用或无法使用本应用而导致的任何直接、间接、附带、特殊或惩罚性损害承担赔偿责任，包括但不限于数据丢失、设备损坏、利润损失。

七、协议变更与接受
继续使用即视为您已阅读、理解并同意本声明全部条款。若不同意，请点击「拒绝并退出」停止使用并卸载本应用。
"""

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        com.galnook.data.PushServer.init(applicationContext)
        setContent {
            // 正版校验闸门：包名/签名不对时只弹提示窗，不渲染任何业务界面。
            val gateContext = androidx.compose.ui.platform.LocalContext.current
            val genuine = remember { com.galnook.GenuineGuard.isGenuine(gateContext) }
            if (!genuine) {
                AlertDialog(
                    onDismissRequest = { },
                    title = { Text("非正版提醒") },
                    text = { Text("此版本为非正版APP，请前往GitHub下载正版APP") },
                    confirmButton = {
                        TextButton(onClick = {
                            runCatching {
                                val intent = android.content.Intent(
                                    android.content.Intent.ACTION_VIEW,
                                    android.net.Uri.parse("https://github.com/Xiao-youyu/GalNook"),
                                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                gateContext.startActivity(intent)
                            }
                        }) { Text("前往") }
                    },
                    dismissButton = {
                        TextButton(onClick = {
                            (gateContext as? android.app.Activity)?.finishAffinity()
                        }) { Text("关闭") }
                    },
                )
                return@setContent
            }
            val app = application as GalNookApp
            val vm: GalViewModel = viewModel(
                factory = GalViewModel.Factory(
                    app.repository,
                    app.settings,
                    com.galnook.data.InstalledApps(app),
                    com.galnook.data.DownloadCenter(app),
                    com.galnook.data.LocalCache(app),
                ),
            )
            val settings by vm.settingsState.collectAsState()
            // 自动申请「存储」权限：Android 12 及以下写公共 Download 目录需要；13+ 不需要但申请也无害。
            androidx.compose.runtime.LaunchedEffect(Unit) {
                if (android.os.Build.VERSION.SDK_INT <= 32) {
                    val perm = android.Manifest.permission.WRITE_EXTERNAL_STORAGE
                    if (checkSelfPermission(perm) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                        runCatching {
                            androidx.core.app.ActivityCompat.requestPermissions(this@MainActivity, arrayOf(perm), 1001)
                        }
                    }
                }
            }
            var accepted by remember { mutableStateOf(app.settings.disclaimerAccepted) }
            // 上次崩溃的堆栈：下次进入时弹窗给用户看，支持复制，方便直接反馈问题。
            var crashText by remember { mutableStateOf(com.galnook.data.CrashHandler.take(applicationContext)) }
            val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
            val crash = crashText
            if (crash != null) {
                AlertDialog(
                    onDismissRequest = { crashText = null },
                    title = { Text("上次运行出错了") },
                    text = {
                        Column(
                            Modifier
                                .heightIn(max = 360.dp)
                                .verticalScroll(rememberScrollState()),
                        ) {
                            Text(
                                "应用上次闪退了。下面是系统记录的报错信息，复制后可以直接反馈。",
                                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                crash.take(4000),
                                style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            clipboard.setText(androidx.compose.ui.text.AnnotatedString(crash))
                            crashText = null
                        }) { Text("复制报错信息") }
                    },
                    dismissButton = { TextButton(onClick = { crashText = null }) { Text("关闭") } },
                )
            }
            if (!accepted) {
                val context = androidx.compose.ui.platform.LocalContext.current
                AlertDialog(
                    onDismissRequest = { },
                    title = { Text("免责声明与使用协议") },
                    text = {
                        androidx.compose.foundation.layout.Column(
                            Modifier.height(360.dp).verticalScroll(rememberScrollState()),
                        ) {
                            Text(DISCLAIMER, style = MaterialTheme.typography.bodySmall)
                        }
                    },
                    confirmButton = {
                        Button(onClick = {
                            vm.acceptDisclaimer()
                            accepted = true
                        }) { Text("同意并继续") }
                    },
                    dismissButton = {
                        TextButton(onClick = {
                            (context as? android.app.Activity)?.finishAffinity()
                        }) { Text("拒绝并退出") }
                    },
                )
            }
            var splashVisible by remember { mutableStateOf(true) }
            androidx.compose.runtime.LaunchedEffect(Unit) {
                kotlinx.coroutines.delay(1_100)
                splashVisible = false
            }
            GalNookTheme(
                paletteIndex = settings.paletteIndex,
                darkTheme = when (settings.darkMode) {
                    "light" -> false
                    "dark" -> true
                    else -> androidx.compose.foundation.isSystemInDarkTheme()
                },
                dynamicColor = settings.dynamicColor,
            ) {
                Box(Modifier.fillMaxSize()) {
                    GalNookRoot(vm)
                    com.galnook.ui.screens.ShareClipboardHost(vm)
                    androidx.compose.animation.AnimatedVisibility(
                        visible = splashVisible,
                        enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200)),
                        exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(420)),
                    ) {
                        com.galnook.ui.screens.SplashScreen()
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun GalNookRoot(vm: GalViewModel) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    // 每次进入应用自动检查一次更新：没更新不打扰，有更新才弹窗。
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (vm.settingsState.value.autoCheckUpdate) vm.checkUpdate(silent = true)
    }

    // 沉浸式顶栏：默认全屏，状态栏从顶部下滑可临时呼出；设置里可以关掉沉浸。
    val settingsState by vm.settingsState.collectAsState()
    val localView = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(settingsState.hideStatusBar) {
        val window = (localView.context as? android.app.Activity)?.window ?: return@LaunchedEffect
        val controller = androidx.core.view.WindowCompat.getInsetsController(window, localView)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        if (settingsState.hideStatusBar) {
            controller.hide(androidx.core.view.WindowInsetsCompat.Type.statusBars())
            controller.systemBarsBehavior =
                androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            controller.show(androidx.core.view.WindowInsetsCompat.Type.statusBars())
        }
    }
    val showBottomBar = currentRoute in tabs.map { it.route }
    // Kazumi 式封面 Hero 过渡：列表卡片与详情大封面共用一个 sharedElement key。
    SharedTransitionLayout {
    CompositionLocalProvider(LocalSharedTransitionScope provides this) {
    Box(Modifier.fillMaxSize()) {
        if (wide && showBottomBar) {
            androidx.compose.foundation.layout.Row(Modifier.fillMaxSize()) {
                NavigationRail {
                    tabs.forEach { tab ->
                        NavigationRailItem(
                            selected = currentRoute == tab.route,
                            onClick = { navController.navigate(tab.route) { launchSingleTop = true } },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                        )
                    }
                }
                AppNavHost(navController, vm, Modifier.weight(1f))
            }
        } else {
            Scaffold(
                // 只有四个一级 tab 才显示底部栏；作品详情、设置、攻略详情都是二级页面，一律不显示。
                bottomBar = {
                    if (showBottomBar) {
                        NavigationBar {
                            tabs.forEach { tab ->
                                NavigationBarItem(
                                    selected = currentRoute == tab.route,
                                    onClick = {
                                        navController.navigate(tab.route) {
                                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label) },
                                )
                            }
                        }
                    }
                },
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
            ) { padding ->
                AppNavHost(navController, vm, Modifier.padding(padding))
            }
        }
    }
    }
    }
}

@Composable
private fun AppNavHost(navController: NavHostController, vm: GalViewModel, modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    // 只有点了具体的作品才记录 id，其它导航（切 tab）一律清空，避免误触发封面转场。
    var heroId by remember { mutableStateOf<String?>(null) }
    // 网盘分享链接：走应用内解析结果页，那里能列文件、能下载。
    var panUrl by remember { mutableStateOf<String?>(null) }
    // 应用内浏览器（WebView）：网盘登录态只有应用自己的 Cookie 存储读得到，所以外链走这里。
    var browserUrl by remember { mutableStateOf<String?>(null) }
    // 进第三方资源站前先提醒一次。
    var pendingThirdParty by remember { mutableStateOf<String?>(null) }
    val backStackEntry by navController.currentBackStackEntryAsState()
    LaunchedEffect(backStackEntry?.destination?.route) {
        if (backStackEntry?.destination?.route?.startsWith("detail") != true) heroId = null
    }
    // 四个一级 tab 之间不做转场：切 tab 时内容和封面直接落位，不会出现飞行中错位或复用旧快照。
    val noEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = { EnterTransition.None }
    val noExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = { ExitTransition.None }
    CompositionLocalProvider(com.galnook.ui.components.LocalHeroId provides heroId) {
    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {
    NavHost(
        navController = navController,
        startDestination = "home",
        modifier = modifier.fillMaxSize(),
        // 进入详情类页面时的转场：右侧轻推 + 淡入，返回时反向，避免生硬切换。
        enterTransition = { slideInHorizontally(tween(280)) { it / 8 } + fadeIn(tween(220)) },
        exitTransition = { fadeOut(tween(160)) },
        popEnterTransition = { fadeIn(tween(220)) },
        popExitTransition = { slideOutHorizontally(tween(260)) { it / 8 } + fadeOut(tween(200)) },
    ) {
        composable(
            route = "home",
            enterTransition = noEnter,
            exitTransition = noExit,
            popEnterTransition = noEnter,
            popExitTransition = noExit,
        ) {
            CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                HomeScreen(
                    vm = vm,
                    onOpenWork = { id ->
                        heroId = id
                        navController.navigate("detail/$id")
                    },
                    onOpenDownloads = { navController.navigate("downloads") },
                )
            }
        }
        composable(
            route = "works",
            enterTransition = noEnter,
            exitTransition = noExit,
            popEnterTransition = noEnter,
            popExitTransition = noExit,
        ) {
            CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                WorksScreen(
                    vm = vm,
                    onOpenWork = { id ->
                        heroId = id
                        navController.navigate("detail/$id")
                    },
                    onOpenContentSettings = { navController.navigate("settings/content") },
                    onOpenTag = { tagId, tagName ->
                        navController.navigate("tag/$tagId/" + java.net.URLEncoder.encode(tagName, "UTF-8"))
                    },
                )
            }
        }
        composable(
            route = "routes",
            enterTransition = noEnter,
            exitTransition = noExit,
            popEnterTransition = noEnter,
            popExitTransition = noExit,
        ) {
            RoutesScreen(vm, workId = null)
        }
        composable(
            route = "profile",
            enterTransition = noEnter,
            exitTransition = noExit,
            popEnterTransition = noEnter,
            popExitTransition = noExit,
        ) {
            ProfileScreen(
                vm = vm,
                onOpenWork = { id ->
                    navController.navigate("detail/$id") { launchSingleTop = true }
                },
                onOpenSettings = { navController.navigate("settings") },
                onOpenAuth = { navController.navigate("auth") },
                onOpenUserCenter = { navController.navigate("usercenter") },
            )
        }
        composable("usercenter") {
            com.galnook.ui.screens.UserCenterScreen(
                vm = vm,
                onBack = { navController.popBackStack() },
                onSignedOut = {
                    vm.refreshProfile()
                    navController.popBackStack()
                },
                onOpenFiles = { navController.navigate("usercenter/files") },
                onOpenUpload = { navController.navigate("usercenter/upload") },
                onOpenDownload = { navController.navigate("usercenter/download") },
            )
        }
        composable("usercenter/files") {
            com.galnook.ui.screens.MyFilesScreen(
                vm = vm,
                onBack = { navController.popBackStack() },
            )
        }
        composable("usercenter/upload") {
            com.galnook.ui.screens.UploadScreen(
                vm = vm,
                onBack = { navController.popBackStack() },
            )
        }
        composable("usercenter/download") {
            com.galnook.ui.screens.RedeemScreen(
                vm = vm,
                onBack = { navController.popBackStack() },
            )
        }
        composable("settings") {
            com.galnook.ui.screens.SettingsScreen(
                vm = vm,
                onBack = { navController.popBackStack() },
                onOpen = { route -> navController.navigate(route) },
            )
        }
        composable("auth") {
            com.galnook.ui.screens.AuthScreen(vm = vm, onBack = { navController.popBackStack() })
        }
        composable("settings/appearance") {
            com.galnook.ui.screens.AppearanceSettingsScreen(vm) { navController.popBackStack() }
        }
        composable("settings/content") {
            com.galnook.ui.screens.ContentSettingsScreen(vm) { navController.popBackStack() }
        }
        
        composable("settings/general") {
            com.galnook.ui.screens.GeneralSettingsScreen(vm) { navController.popBackStack() }
        }
        composable("settings/pan") {
            com.galnook.ui.screens.PanParseScreen(vm, onBack = { navController.popBackStack() }) {
                navController.navigate("settings/pan/accounts")
            }
        }
        composable("settings/pan/accounts") {
            com.galnook.ui.screens.PanAccountsScreen(onBack = { navController.popBackStack() }) { siteId ->
                navController.navigate("settings/pan/login/$siteId")
            }
        }
        composable("settings/pan/login/{siteId}") { entry ->
            val siteId = entry.arguments?.getString("siteId").orEmpty()
            val site = com.galnook.data.PanResolver.sites.firstOrNull { it.id == siteId }
            val loginUrl = com.galnook.data.PanAccounts.loginUrls[siteId]
            if (site != null && loginUrl != null) {
                com.galnook.ui.screens.PanLoginScreen(
                    siteId = siteId,
                    siteName = site.name,
                    url = loginUrl,
                    onBack = { navController.popBackStack() },
                    onSaved = { },
                )
            } else {
                LaunchedEffect(Unit) { navController.popBackStack() }
            }
        }
        composable("settings/permissions") {
            com.galnook.ui.screens.PermissionsScreen(vm) { navController.popBackStack() }
        }
        composable("settings/about") {
            com.galnook.ui.screens.AboutSettingsScreen(vm) { navController.popBackStack() }
        }
        composable("settings/thanks") {
            com.galnook.ui.screens.ThanksSettingsScreen(onBack = { navController.popBackStack() })
        }

        composable("downloads") {
            com.galnook.ui.screens.DownloadsScreen(vm) { navController.popBackStack() }
        }
        composable("detail/{id}") { entry ->
            val id = entry.arguments?.getString("id") ?: return@composable
            CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
            DetailScreen(
                vm = vm,
                workId = id,
                onBack = { navController.popBackStack() },
                onOpenRoutes = { workId -> navController.navigate("routes/$workId") },
                onOpenTag = { tagId, tagName ->
                    navController.navigate("tag/$tagId/" + java.net.URLEncoder.encode(tagName, "UTF-8"))
                },
                onOpenBrowser = { url ->
                    // 网盘链接直接进应用内浏览器并弹解析；其它外链先提醒再进。
                    val panOn = runCatching { vm.settingsState.value.panParse }.getOrDefault(false)
                    if (panOn && com.galnook.data.PanResolver.match(url) != null) {
                        browserUrl = url
                    } else {
                        pendingThirdParty = url
                    }
                },
                onOpenWork = { other ->
                    heroId = other
                    navController.navigate("detail/$other") { launchSingleTop = true }
                },
            )
            }
        }
        composable("tag/{tagId}/{tagName}") { entry ->
            val tagId = entry.arguments?.getString("tagId").orEmpty()
            val tagName = entry.arguments?.getString("tagName").orEmpty()
            TagWorksScreen(
                vm = vm,
                tagId = tagId,
                tagName = tagName,
                onBack = { navController.popBackStack() },
                onOpenWork = { id ->
                    heroId = id
                    navController.navigate("detail/$id")
                },
            )
        }
        composable("routes/{workId}") { entry ->
            val workId = entry.arguments?.getString("workId")
            RoutesScreen(vm, workId = workId, onBack = { navController.popBackStack() })
        }
    }
        // 应用内浏览器：整屏盖在导航之上，返回即关闭。
        val browser = browserUrl
        if (browser != null) {
            val panSettings by vm.settingsState.collectAsState()
            com.galnook.ui.screens.BrowserScreen(
                url = browser,
                onBack = { browserUrl = null },
                onDownload = { fileUrl, name, referer, cookie -> vm.enqueueDownload(name, fileUrl, referer, cookie) },
                onResolvePan = { pan ->
                    browserUrl = null
                    panUrl = pan
                },
                panEnabled = panSettings.panParse,
            )
        }
        val thirdParty = pendingThirdParty
        if (thirdParty != null) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { pendingThirdParty = null },
                title = { Text("第三方资源站") },
                text = {
                    Text(
                        "即将进入第三方资源站，请自行寻找下载区域；应用只做索引，不托管、不传播任何文件。",
                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                    )
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = {
                        pendingThirdParty = null
                        browserUrl = thirdParty
                    }) { Text("继续访问") }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(onClick = { pendingThirdParty = null }) { Text("取消") }
                },
            )
        }
        // 网盘分享链接：解析结果整屏盖在导航之上，返回即关闭。
        val pan = panUrl
        if (pan != null) {
            com.galnook.ui.screens.PanResolveScreen(
                vm = vm,
                url = pan,
                onClose = { panUrl = null },
                onManageAccounts = {
                    panUrl = null
                    navController.navigate("settings/pan/accounts")
                },
            )
        }
        // 检测到新版本就在当前页面直接提示；已是最新时只给「关闭」。
        val globalUpdate by vm.update.collectAsState()
        com.galnook.ui.screens.GlobalUpdateDialog(vm = vm, state = globalUpdate)
    }
    }
}
