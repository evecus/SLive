package com.slive.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.activity.compose.BackHandler
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import android.net.Uri
import com.slive.core.SiteManager
import com.slive.data.SettingsStore
import com.slive.ui.account.AccountScreen
import com.slive.ui.category.CategoryDetailScreen
import com.slive.ui.category.CategoryScreen
import com.slive.ui.follow.FollowScreen
import com.slive.ui.player.PlayerScreen
import com.slive.ui.search.SearchScreen
import com.slive.ui.settings.SettingsScreen
import com.slive.ui.sync.SyncScreen
import com.slive.ui.theme.SliveTheme
import com.slive.ui.tv.TvAccountScreen
import com.slive.ui.tv.TvCategoryDetailScreen
import com.slive.ui.tv.TvCategoryScreen
import com.slive.ui.tv.TvFollowScreen
import com.slive.ui.tv.TvSearchScreen
import com.slive.ui.tv.TvSettingsScreen
import com.slive.ui.tv.TvSyncScreen
import com.slive.ui.tv.TvTheme

/**
 * 应用外壳：
 *  - 无导航栏。首页 = 关注列表（右上角设置图标）→ 设置页（独立页面）
 *  - 手机/平板/电视三种布局由显示模式决定（设置页可切换，自动按设备判定）
 */
@Composable
fun SliveApp(initialLink: String? = null) {
    val context = LocalContext.current
    val modeName by SettingsStore.displayMode(context).collectAsState(initial = DisplayMode.AUTO.name)
    val layout = resolveAppLayout(context, DisplayMode.fromName(modeName))

    // 三端统一读取持久化的主题模式（跟随系统 / 浅色 / 深色）
    SliveTheme {
        val navController = rememberNavController()

        // 启动时把持久化的账号 Cookie 灌入内存缓存
        LaunchedEffect(Unit) {
            SettingsStore.primeAccountCookies(context)
        }

        // 处理外部分享链接
        LaunchedEffect(initialLink) {
            if (!initialLink.isNullOrBlank()) {
                SiteManager.parseUrl(initialLink)?.let { (site, roomId) ->
                    navController.navigate("player/${site.id}/$roomId")
                }
            }
        }

        val isTv = layout == AppLayout.TV
        val appBody: @Composable () -> Unit = {
        Scaffold(modifier = Modifier.fillMaxSize()) { padding ->
            NavHost(
                navController = navController,
                startDestination = "follow",
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = padding.calculateBottomPadding())
            ) {
                composable("follow") {
                    // 首页(关注页)返回键: 2 秒内连按两次才退出, 第一次只提示.
                    // 先注册 => 优先级最低, 页内自己的 BackHandler 启用时先由它们消费.
                    var lastBackAt by remember { mutableStateOf(0L) }
                    BackHandler {
                        val now = android.os.SystemClock.elapsedRealtime()
                        if (now - lastBackAt < 2000L) {
                            var ctx: android.content.Context? = context
                            while (ctx is android.content.ContextWrapper && ctx !is android.app.Activity) {
                                ctx = ctx.baseContext
                            }
                            (ctx as? android.app.Activity)?.finishAndRemoveTask()
                        } else {
                            lastBackAt = now
                            android.widget.Toast.makeText(context, "再按一次返回键退出APP", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                    if (isTv) TvFollowScreen(
                        onOpenRoom = { platform, roomId ->
                            navController.navigate("player/$platform/${Uri.encode(roomId)}")
                        },
                        onOpenSettings = { navController.navigate("settings") },
                        onOpenSearch = { navController.navigate("search") },
                        onOpenCategory = { navController.navigate("category") },
                    ) else FollowScreen(
                        layout = layout,
                        onOpenRoom = { platform, roomId ->
                            navController.navigate("player/$platform/${Uri.encode(roomId)}")
                        },
                        onOpenSettings = { navController.navigate("settings") },
                        onOpenSearch = { navController.navigate("search") },
                        onOpenCategory = { navController.navigate("category") },
                    )
                }
                composable("category") {
                    if (isTv) TvCategoryScreen(
                        onBack = { navController.popBackStack() },
                        onOpenCategory = { platform, parentId, cateId, name ->
                            navController.navigate(
                                "categoryDetail/$platform/${Uri.encode(parentId)}/${Uri.encode(cateId)}/${Uri.encode(name)}"
                            )
                        },
                    ) else CategoryScreen(
                        layout = layout,
                        onBack = { navController.popBackStack() },
                        onOpenCategory = { platform, parentId, cateId, name ->
                            navController.navigate(
                                "categoryDetail/$platform/${Uri.encode(parentId)}/${Uri.encode(cateId)}/${Uri.encode(name)}"
                            )
                        },
                    )
                }
                composable(
                    "categoryDetail/{platform}/{parentId}/{cateId}/{cateName}",
                ) { entry ->
                    val platform = entry.arguments?.getString("platform") ?: ""
                    val parentId = entry.arguments?.getString("parentId") ?: ""
                    val cateId = entry.arguments?.getString("cateId") ?: ""
                    val cateName = entry.arguments?.getString("cateName") ?: ""
                    val openCategory: (String, String, String, String) -> Unit =
                        { p, pid, cid, name ->
                            navController.navigate(
                                "categoryDetail/$p/${Uri.encode(pid)}/${Uri.encode(cid)}/${Uri.encode(name)}"
                            )
                        }
                    if (isTv) TvCategoryDetailScreen(
                        platform = platform,
                        parentId = parentId,
                        cateId = cateId,
                        cateName = cateName,
                        onBack = { navController.popBackStack() },
                        onOpenCategory = openCategory,
                        onOpenRoom = { p, roomId ->
                            navController.navigate("player/$p/${Uri.encode(roomId)}")
                        },
                    ) else CategoryDetailScreen(
                        layout = layout,
                        platform = platform,
                        parentId = parentId,
                        cateId = cateId,
                        cateName = cateName,
                        onBack = { navController.popBackStack() },
                        onOpenCategory = openCategory,
                        onOpenRoom = { p, roomId ->
                            navController.navigate("player/$p/${Uri.encode(roomId)}")
                        },
                    )
                }
                composable("search") {
                    if (isTv) TvSearchScreen(
                        onBack = { navController.popBackStack() },
                        onOpenRoom = { platform, roomId ->
                            navController.navigate("player/$platform/${Uri.encode(roomId)}")
                        },
                    ) else SearchScreen(
                        layout = layout,
                        onBack = { navController.popBackStack() },
                        onOpenRoom = { platform, roomId ->
                            navController.navigate("player/$platform/${Uri.encode(roomId)}")
                        },
                    )
                }
                composable("settings") {
                    if (isTv) TvSettingsScreen(
                        onBack = { navController.popBackStack() },
                        onOpenSync = { navController.navigate("sync") },
                        onOpenAccount = { navController.navigate("account") },
                        onOpenRoom = { platform, roomId ->
                            navController.navigate("player/$platform/${Uri.encode(roomId)}")
                        },
                    ) else SettingsScreen(
                        layout = layout,
                        onBack = { navController.popBackStack() },
                        onOpenSync = { navController.navigate("sync") },
                        onOpenAccount = { navController.navigate("account") },
                        onOpenRoom = { platform, roomId ->
                            navController.navigate("player/$platform/$roomId")
                        },
                    )
                }
                composable("account") {
                    if (isTv) TvAccountScreen(
                        onBack = { navController.popBackStack() },
                    ) else AccountScreen(
                        layout = layout,
                        onBack = { navController.popBackStack() },
                    )
                }
                composable("sync") {
                    if (isTv) TvSyncScreen(
                        onBack = { navController.popBackStack() },
                    ) else SyncScreen(
                        layout = layout,
                        onBack = { navController.popBackStack() },
                    )
                }
                composable(
                    "player/{platform}/{roomId}",
                    // SurfaceView 不参与 Compose 转场动画，退出时若带动画会在转场期间残留画面，
                    // 所以播放页进出都不做转场，销毁即时发生
                    enterTransition = { EnterTransition.None },
                    exitTransition = { ExitTransition.None },
                    popEnterTransition = { EnterTransition.None },
                    popExitTransition = { ExitTransition.None },
                ) { entry ->
                    val platform = entry.arguments?.getString("platform") ?: ""
                    val roomId = entry.arguments?.getString("roomId") ?: ""
                    PlayerScreen(
                        platform = platform,
                        roomId = roomId,
                        layout = layout,
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }
        }
        // TV 端界面基于 Compose for TV (tv-material)，需要 TV 的 MaterialTheme
        if (isTv) TvTheme { appBody() } else appBody()
    }
}
