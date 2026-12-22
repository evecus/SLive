@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.slive.ui.tv

import android.view.KeyEvent
import com.slive.ui.tv.LocalTvColors

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.slive.core.SiteManager
import com.slive.data.FollowItem
import com.slive.data.SettingsStore
import com.slive.ui.follow.FollowRefreshEffects
import com.slive.ui.follow.FollowViewModel
import com.slive.ui.follow.buildPlatformTabs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * TV 首页（关注列表）：
 *  - 左侧导航栏：品牌标题 + 平台分类（带数量）+ 刷新 / 搜索 / 分类 / 链接解析 / 设置
 *  - 右侧：标题与统计 + 自适应列数的关注卡片网格
 * 导航栏上下键按显示顺序显式串联（focusProperties），不受右侧网格几何位置影响。
 */
@Composable
fun TvFollowScreen(
    onOpenRoom: (platform: String, roomId: String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenCategory: () -> Unit = {},
    viewModel: FollowViewModel = viewModel(factory = FollowViewModel.Factory(LocalContext.current)),
) {
    val context = LocalContext.current
    val follows by viewModel.sorted.collectAsState()
    val loaded by viewModel.loaded.collectAsState()
    val liveStatus by viewModel.liveStatus.collectAsState()
    val refreshing by viewModel.refreshing.collectAsState()
    FollowRefreshEffects(viewModel)

    // 以下状态用 rememberSaveable：进入播放页 / 设置页后 composable 会离开组合，
    // 返回时需要恢复分类、列表滚动位置与最后聚焦的元素
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var lastFocus by rememberSaveable { mutableStateOf<String?>(null) }  // "nav:<i>" 或 "card:<key>"
    val gridState = rememberLazyGridState()
    // 纵向换行保持同一列 (见 tvGridVerticalFocus); 切换分类时重置记录.
    val gridFocus = remember(filter) { TvGridFocus() }
    val platformOrder by remember(context) { SettingsStore.platformOrder(context) }
        .collectAsState(initial = SettingsStore.defaultPlatformOrder())
    val disabledPlatforms by remember(context) { SettingsStore.disabledPlatforms(context) }
        .collectAsState(initial = emptySet())
    val tabs = remember(follows, platformOrder, disabledPlatforms) {
        buildPlatformTabs(follows, platformOrder, disabledPlatforms)
    }
    LaunchedEffect(tabs) {
        if (filter != null && tabs.none { it.platformId == filter }) filter = null
    }

    val filtered = remember(follows, liveStatus, filter) {
        follows
            .filter { filter == null || it.platform == filter }
            .sortedByDescending { liveStatus["${it.platform}:${it.roomId}"] == true }
    }
    // 刷新开播状态后已开播的主播会排到最前。列表按 key 记忆滚动锚点，原第一张卡片被挤后时
    // 视口会跟着它走，新排到前面的卡片就滚出了屏幕，焦点也还留在原卡片上。
    // 所以：只要排序变化就强制回到顶部；
    // 此时若焦点在原来的第一张卡片上（用户还没移动过），把焦点交给新的第一张；
    // 若焦点在别的卡片上，仅当它被挤出可视区时才移到第一张。
    // 首次组合 / 从播放页返回时顺序没变，不触发，保留恢复的滚动位置与焦点。
    val keys = remember(filtered) { filtered.map { "${it.platform}:${it.roomId}" } }
    val prevKeys = remember { arrayOf(keys) }
    // 以顺序（keys）而不是 filtered 实例作为 effect 的 key：关注数据被补全头像等造成的
    // 重组不会中途取消滚动
    LaunchedEffect(keys) {
        val old = prevKeys[0]
        prevKeys[0] = keys
        if (keys == old || old.isEmpty() || keys.isEmpty()) return@LaunchedEffect
        gridState.scrollToItem(0)
        val focusedKey = lastFocus?.takeIf { it.startsWith("card:") }?.removePrefix("card:")
            ?: return@LaunchedEffect
        withFrameNanosCompat()
        val stillVisible = gridState.layoutInfo.visibleItemsInfo.any { it.key == focusedKey }
        if (focusedKey == old.first() || !stillVisible) {
            repeat(8) {
                withFrameNanosCompat()
                val ok = try {
                    gridFocus.requesters[0]?.let { it.requestFocus(); true } ?: false
                } catch (_: IllegalStateException) {
                    false
                }
                if (ok) return@LaunchedEffect
            }
        }
    }
    // 链接解析弹窗状态
    var showParseDialog by remember { mutableStateOf(false) }
    // 卡片操作弹窗（遥控器菜单键触发）：当前被操作的主播，null 表示不显示
    var actionItem by remember { mutableStateOf<FollowItem?>(null) }

    // 导航栏焦点链：平台标签... → 刷新 → 搜索 → 分类 → 链接解析 → 设置
    val navFocus = remember(tabs.size) { List(tabs.size + 5) { FocusRequester() } }
    fun navModifier(i: Int): Modifier = Modifier
        .onFocusChanged { if (it.hasFocus) lastFocus = "nav:$i" }
        .focusRequester(navFocus[i])
        .focusProperties {
            if (i > 0) up = navFocus[i - 1]
            if (i < navFocus.lastIndex) down = navFocus[i + 1]
        }
    // 返回时要恢复焦点的卡片 key（仅首次组合时读取，之后不随焦点变化，避免 FocusRequester 换绑）
    val restoreCardKey = remember { lastFocus?.takeIf { it.startsWith("card:") }?.removePrefix("card:") }
    val restoreNavIndex = remember { lastFocus?.takeIf { it.startsWith("nav:") }?.removePrefix("nav:")?.toIntOrNull() }
    val cardFocus = remember { FocusRequester() }
    var focusRestored by remember { mutableStateOf(false) }

    // 进入页面：恢复上次焦点；首次进入则 有关注 → 导航栏「全部」，否则「搜索」
    LaunchedEffect(loaded, filtered.isNotEmpty()) {
        if (!loaded || focusRestored) return@LaunchedEffect
        delay(120)
        if (filtered.isNotEmpty()) {
            if (restoreNavIndex != null) {
                focusRestored = true
                runCatching { navFocus[restoreNavIndex.coerceIn(0, navFocus.lastIndex)].requestFocus() }
                return@LaunchedEffect
            }
            val idx = restoreCardKey
                ?.let { k -> filtered.indexOfFirst { "${it.platform}:${it.roomId}" == k } }
                ?.takeIf { it >= 0 }
            if (idx == null) {
                // 首次进入（没有可恢复的卡片）：焦点落在导航栏「全部」。
                // 开播状态刷新后列表会重新排序，焦点若落在第一张卡片上会被动跟着换人，很突兀。
                focusRestored = true
                runCatching { navFocus[0].requestFocus() }
                return@LaunchedEffect
            }
            focusRestored = true
            // 目标卡片可能在屏幕外尚未组合，先滚动到位再请求焦点
            runCatching { gridState.scrollToItem(idx) }
            delay(50)
            runCatching { cardFocus.requestFocus() }
        } else if (restoreCardKey == null) {
            // 无关注时默认聚焦「搜索」（底部第 2 项，索引 tabs.size + 1）
            focusRestored = true
            runCatching { navFocus[tabs.size + 1].requestFocus() }
        }
    }

    // 目标卡片：恢复位置的卡片，找不到则第一张
    val targetCardKey = remember(filtered) {
        restoreCardKey?.takeIf { k -> filtered.any { "${it.platform}:${it.roomId}" == k } }
            ?: filtered.firstOrNull()?.let { "${it.platform}:${it.roomId}" }
    }

    TvScreenBackground {
        Row(modifier = Modifier.fillMaxSize()) {
            // ---------------- 左侧导航栏 ----------------
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(290.dp)
                    .background(Color.Black.copy(alpha = 0.22f))
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 20.dp, vertical = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(width = 6.dp, height = 34.dp)
                            .background(LocalTvColors.current.Accent, RoundedCornerShape(3.dp))
                    )
                    Spacer(Modifier.width(14.dp))
                    Text("SLive", style = TvType.Display, color = LocalTvColors.current.TextPrimary)
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        // 给聚焦放大 / 辉光留出空间 (≥ 辉光半径 14dp + 放大溢出)，避免被滚动容器裁掉
                        .padding(horizontal = 6.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    tabs.forEachIndexed { index, tab ->
                        val count = if (tab.platformId == null) follows.size
                        else follows.count { it.platform == tab.platformId }
                        TvNavItem(
                            label = tab.label,
                            selected = filter == tab.platformId,
                            count = count,
                            onClick = { filter = tab.platformId },
                            modifier = navModifier(index),
                        )
                    }
                }

                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(LocalTvColors.current.Outline)
                )
                Column(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TvNavItem(
                        label = if (refreshing) "刷新中…" else "刷新",
                        icon = Icons.Filled.Refresh,
                        onClick = { if (!refreshing) viewModel.refresh() },
                        modifier = navModifier(tabs.size),
                    )
                    TvNavItem(
                        label = "搜索",
                        icon = Icons.Filled.Search,
                        onClick = onOpenSearch,
                        modifier = navModifier(tabs.size + 1),
                    )
                    TvNavItem(
                        label = "分类",
                        icon = Icons.Filled.Apps,
                        onClick = onOpenCategory,
                        modifier = navModifier(tabs.size + 2),
                    )
                    TvNavItem(
                        label = "解析",
                        icon = Icons.Filled.Link,
                        onClick = { showParseDialog = true },
                        modifier = navModifier(tabs.size + 3),
                    )
                    TvNavItem(
                        label = "设置",
                        icon = Icons.Filled.Settings,
                        onClick = onOpenSettings,
                        modifier = navModifier(tabs.size + 4),
                    )
                }
            }

            // ---------------- 右侧内容 ----------------
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .windowInsetsPadding(WindowInsets.statusBars)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 44.dp, end = 44.dp, top = 28.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            tabs.firstOrNull { it.platformId == filter }?.label ?: "全部",
                            style = TvType.Title,
                            color = LocalTvColors.current.TextPrimary,
                        )
                    }
                    if (refreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 3.dp,
                            color = LocalTvColors.current.Accent,
                        )
                    }
                }

                if (!loaded) {
                    Box(modifier = Modifier.fillMaxSize())
                } else if (filtered.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                if (follows.isEmpty()) "还没有关注任何主播" else "该平台下没有直播间",
                                style = TvType.Heading,
                                color = LocalTvColors.current.TextPrimary,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                if (follows.isEmpty()) "点击左侧「搜索」找主播，或在「设置」里粘贴直播间链接 / 同步关注"
                                else "按遥控器左键切换其他分类",
                                style = TvType.Body,
                                color = LocalTvColors.current.TextSecondary,
                            )
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 330.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .tvGridVerticalFocus(gridState, gridFocus, filtered.size, 22.dp),
                        state = gridState,
                        contentPadding = PaddingValues(horizontal = 36.dp, vertical = 30.dp),
                        horizontalArrangement = Arrangement.spacedBy(22.dp),
                        verticalArrangement = Arrangement.spacedBy(22.dp),
                    ) {
                        itemsIndexed(filtered, key = { _, it -> "${it.platform}:${it.roomId}" }) { index, item ->
                            val key = "${item.platform}:${item.roomId}"
                            TvFollowCard(
                                item = item,
                                isLive = liveStatus["${item.platform}:${item.roomId}"] == true,
                                onClick = { onOpenRoom(item.platform, item.roomId) },
                                onMenuClick = { actionItem = item },
                                onFocusChange = { if (it) lastFocus = "card:$key" },
                                modifier = (if (key == targetCardKey) Modifier.focusRequester(cardFocus) else Modifier)
                                    .tvGridItem(gridFocus, index),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showParseDialog) {
        TvLinkParseDialog(
            onDismiss = { showParseDialog = false },
            onOpenRoom = { platform, roomId ->
                showParseDialog = false
                onOpenRoom(platform, roomId)
            },
        )
    }

    // 菜单键弹出的置顶/删除操作弹窗，初始焦点落在「置顶」按钮
    actionItem?.let { item ->
        TvFollowActionDialog(
            item = item,
            onDismiss = { actionItem = null },
            onToggleTop = {
                viewModel.toggleTop(item)
                actionItem = null
            },
            onDelete = {
                viewModel.remove(item)
                actionItem = null
            },
        )
    }
}

/** 导航栏条目：Ghost 按钮，选中态为蓝色容器，焦点态为白色实底 */
@Composable
private fun TvNavItem(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    count: Int? = null,
) {
    TvButton(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        selected = selected,
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        focusedScale = 1.04f,
    ) {
        if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(26.dp))
        Text(label, style = TvType.Heading, maxLines = 1, modifier = Modifier.weight(1f))
        if (count != null) {
            Text(
                count.toString(),
                style = TvType.Caption,
                color = LocalContentColor.current.copy(alpha = 0.6f),
            )
        }
    }
}

/** 关注卡片：头像（直播中带绿色光环）+ 主播名 + 状态/平台标签 + 直播标题 */
@Composable
private fun TvFollowCard(
    item: FollowItem,
    isLive: Boolean,
    onClick: () -> Unit,
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier,
    onFocusChange: (Boolean) -> Unit = {},
) {
    val platformName = SiteManager.byId(item.platform)?.name?.removeSuffix("直播") ?: item.platform
    TvCard(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .onPreviewKeyEvent { event ->
                // 遥控器「菜单键」替代手机长按，弹出置顶/删除操作弹窗
                if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_MENU) {
                    onMenuClick()
                    true
                } else false
            },
        onFocusChange = onFocusChange,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .border(
                        width = 3.dp,
                        color = if (isLive) LocalTvColors.current.Live else Color.Transparent,
                        shape = CircleShape,
                    )
                    .padding(5.dp)
                    .clip(CircleShape)
                    .background(LocalTvColors.current.SurfaceHigh),
            ) {
                if (item.avatar.isNotBlank()) {
                    AsyncImage(
                        model = item.avatar,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            item.userName.trim().take(1).uppercase().ifEmpty { "?" },
                            style = TvType.Heading,
                            color = LocalContentColor.current,
                        )
                    }
                }
            }
            Spacer(Modifier.width(18.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    item.userName,
                    style = TvType.Heading,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isLive) {
                        TvPill(
                            "直播中",
                            background = LocalTvColors.current.Live.copy(alpha = 0.2f),
                            color = LocalTvColors.current.Live,
                            dot = LocalTvColors.current.Live,
                        )
                    } else {
                        TvPill("未开播", color = LocalTvColors.current.TextSecondary)
                    }
                    TvPill(platformName, color = LocalTvColors.current.TextSecondary)
                }
                if (item.title.isNotEmpty()) {
                    Text(
                        item.title,
                        style = TvType.Caption,
                        color = LocalTvColors.current.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** TV 链接解析弹窗（从设置页迁移而来）：遥控器聚焦可见，粘贴分享链接 → 解析 → 打开直播间 */
@Composable
private fun TvLinkParseDialog(
    onDismiss: () -> Unit,
    onOpenRoom: (platform: String, roomId: String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var linkText by remember { mutableStateOf("") }
    var parsing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val firstFocus = remember { FocusRequester() }

    TvDialog(
        title = "解析",
        onDismiss = { if (!parsing) onDismiss() },
        initialFocus = firstFocus,
        actions = {
            TvTextButton("取消", onClick = onDismiss, enabled = !parsing)
            TvTextButton("粘贴剪贴板", enabled = !parsing, onClick = {
                val clip = context.getSystemService(android.content.ClipboardManager::class.java)
                val text = clip?.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                if (text.isNotEmpty()) linkText = text
            })
            TvButton(
                onClick = {
                    parsing = true
                    scope.launch {
                        try {
                            val parsed = SiteManager.parseUrl(linkText.trim())
                            if (parsed != null) {
                                onOpenRoom(parsed.first.id, parsed.second)
                            } else {
                                error = "无法识别链接，请检查内容"
                            }
                        } catch (e: Exception) {
                            error = "解析失败：${e.message}"
                        } finally {
                            parsing = false
                        }
                    }
                },
                enabled = linkText.isNotBlank() && !parsing,
                kind = TvButtonKind.Primary,
                modifier = Modifier.focusRequester(firstFocus),
            ) {
                if (parsing) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = Color.White)
                } else {
                    Text("解析并打开", style = TvType.Label)
                }
            }
        },
    ) {
        TvTextField(
            value = linkText,
            onValueChange = { linkText = it; error = "" },
            modifier = Modifier.fillMaxWidth(),
            placeholder = "https://live.bilibili.com/xxxxx",
            singleLine = false,
            minLines = 2,
        )
        if (error.isNotEmpty()) {
            Text(error, style = TvType.Caption, color = LocalTvColors.current.Error)
        }
    }
}

/** TV 关注卡片操作弹窗（遥控器菜单键触发）：与手机长按弹窗一致，显示主播名/平台，置顶 + 删除，初始焦点落在「置顶」 */
@Composable
private fun TvFollowActionDialog(
    item: FollowItem,
    onDismiss: () -> Unit,
    onToggleTop: () -> Unit,
    onDelete: () -> Unit,
) {
    val platformName = SiteManager.byId(item.platform)?.name?.removeSuffix("直播") ?: item.platform
    val topFocus = remember { FocusRequester() }
    TvDialog(
        title = item.userName,
        onDismiss = onDismiss,
        initialFocus = topFocus,
        actions = {
            TvButton(onClick = onDelete) {
                Text("删除", style = TvType.Label, color = LocalTvColors.current.Error)
            }
            TvButton(
                onClick = onToggleTop,
                kind = TvButtonKind.Primary,
                modifier = Modifier.focusRequester(topFocus),
            ) {
                Text(if (item.top) "取消置顶" else "置顶", style = TvType.Label)
            }
        },
    ) {
        Text(platformName, style = TvType.Body, color = LocalTvColors.current.TextSecondary)
    }
}

private suspend fun withFrameNanosCompat() { androidx.compose.runtime.withFrameNanos { } }
