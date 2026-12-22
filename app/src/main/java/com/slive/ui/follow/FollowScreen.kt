package com.slive.ui.follow

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.slive.core.SiteManager
import com.slive.data.FollowItem
import com.slive.data.SettingsStore
import kotlinx.coroutines.launch
import com.slive.ui.AppLayout
import com.slive.ui.components.CenterHint
import com.slive.ui.components.LiveAvatar
import com.slive.ui.components.LiveStatusPill
import com.slive.ui.components.SliveClickCard
import com.slive.ui.components.SlivePill

/** 筛选项：platformId == null 表示「全部」 */
internal data class PlatformTab(val platformId: String?, val label: String)

/** 平台显示名："抖音直播" -> "抖音" */
internal fun platformLabel(platformId: String): String =
    SiteManager.byId(platformId)?.name?.removeSuffix("直播") ?: platformId

/**
 * 「全部」+ 当前关注里实际存在的平台。
 * 平台次序取设置页的「直播平台排序」（与搜索页一致），未知平台排在最后。
 * 停用的平台不出标签，其关注仍在「全部」里。
 */
internal fun buildPlatformTabs(
    follows: List<FollowItem>,
    platformOrder: List<String>,
    disabled: Set<String>,
): List<PlatformTab> {
    val present = follows.map { it.platform }.toSet() - disabled
    val ordered = platformOrder.filter { it in present } +
        present.filter { it !in platformOrder }.sorted()
    return listOf(PlatformTab(null, "全部")) + ordered.map { PlatformTab(it, platformLabel(it)) }
}


/** 进入关注页自动刷新 + 定时刷新（手机/平板/TV 共用） */
@Composable
internal fun FollowRefreshEffects(viewModel: FollowViewModel) {
    // 进入关注页：开关开启时才自动请求开播状态（每个 ViewModel 只做一次）
    LaunchedEffect(Unit) { viewModel.refreshOnEnter() }

    // 定时刷新：开关开启且间隔 > 0 时，仅在关注页可见（RESUMED）期间运行
    val autoRefresh by SettingsStore.followAutoRefresh(LocalContext.current).collectAsState(initial = true)
    val refreshMinutes by SettingsStore.followRefreshMinutes(LocalContext.current).collectAsState(initial = 15)
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    LaunchedEffect(autoRefresh, refreshMinutes, lifecycleOwner) {
        if (!autoRefresh || refreshMinutes <= 0) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            val interval = refreshMinutes * 60_000L
            // 回到关注页（如看完直播返回）时，按「距上次刷新已过去多久」续算，
            // 超过间隔就立刻补刷一次，而不是每次都从头重新计时
            val last = viewModel.lastRefreshAt
            if (last > 0L) {
                kotlinx.coroutines.delay((interval - (System.currentTimeMillis() - last)).coerceAtLeast(0L))
                viewModel.refresh()
            }
            while (true) {
                kotlinx.coroutines.delay(interval)
                viewModel.refresh()
            }
        }
    }
}

/**
 * 首页（关注列表）——手机 / 平板版（TV 版见 ui/tv/TvFollowScreen）。
 *  - 手机：大标题 + 统计副标题 + 圆形图标按钮；平台胶囊筛选；单列卡片列表
 *  - 平板：左侧圆角导航栏（平台分类带数量 + 刷新 / 搜索 / 分类 / 链接解析 / 设置）+ 右侧自适应列数卡片网格
 * 直播中的主播自动排在未开播之前，头像带绿色光环。
 */
@Composable
fun FollowScreen(
    layout: AppLayout,
    onOpenRoom: (platform: String, roomId: String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit = {},
    onOpenCategory: () -> Unit = {},
    viewModel: FollowViewModel = viewModel(factory = FollowViewModel.Factory(LocalContext.current)),
) {
    val follows by viewModel.sorted.collectAsState()
    val loaded by viewModel.loaded.collectAsState()
    val liveStatus by viewModel.liveStatus.collectAsState()
    val refreshing by viewModel.refreshing.collectAsState()

    FollowRefreshEffects(viewModel)

    // null = 全部，否则为平台 id
    // rememberSaveable：进入播放页等页面再返回时，保留所选平台与列表滚动位置
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val context = LocalContext.current
    val platformOrder by remember(context) { SettingsStore.platformOrder(context) }
        .collectAsState(initial = SettingsStore.defaultPlatformOrder())
    val disabledPlatforms by remember(context) { SettingsStore.disabledPlatforms(context) }
        .collectAsState(initial = emptySet())
    val tabs = remember(follows, platformOrder, disabledPlatforms) {
        buildPlatformTabs(follows, platformOrder, disabledPlatforms)
    }
    // 选中的平台已没有关注（如删除了最后一个）时回到「全部」
    LaunchedEffect(tabs) {
        if (filter != null && tabs.none { it.platformId == filter }) filter = null
    }

    // 按平台筛选；直播中的排到未开播前面（sortedByDescending 稳定，组内保持置顶/添加顺序）。
    val filtered = remember(follows, liveStatus, filter) {
        follows
            .filter { filter == null || it.platform == filter }
            .sortedByDescending { liveStatus["${it.platform}:${it.roomId}"] == true }
    }
    // 刷新开播状态后，已开播的条目会排到前面。列表按 key 记忆滚动锚点，
    // 原来的第一项被挤到后面时视口会跟着它走，新排到前面的开播条目就滚出了屏幕。
    // 所以：只要排序变化就强制回到顶部。首次组合 / 从播放页返回时顺序没变，不触发。
    val keys = remember(filtered) { filtered.map { "${it.platform}:${it.roomId}" } }
    val prevKeys = remember { arrayOf(keys) }
    // 以顺序（keys）而不是 filtered 实例作为 effect 的 key：关注数据被补全头像等造成的
    // 重组不会中途取消滚动
    LaunchedEffect(keys) {
        val old = prevKeys[0]
        prevKeys[0] = keys
        if (keys == old || old.isEmpty() || keys.isEmpty()) return@LaunchedEffect
        listState.scrollToItem(0)
        gridState.scrollToItem(0)
    }
    // 链接解析弹窗（由设置页迁移而来）
    var showParseDialog by remember { mutableStateOf(false) }
    if (showParseDialog) {
        LinkParseDialog(
            onDismiss = { showParseDialog = false },
            onOpenRoom = { platform, roomId ->
                showParseDialog = false
                onOpenRoom(platform, roomId)
            },
        )
    }

    if (layout == AppLayout.PHONE) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = { showParseDialog = true }) {
                    Icon(Icons.Filled.Link, contentDescription = "解析")
                }
                IconButton(onClick = onOpenCategory) {
                    Icon(Icons.Filled.Apps, contentDescription = "分类")
                }
                IconButton(onClick = { if (!refreshing) viewModel.refresh() }) {
                    if (refreshing) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Filled.Refresh, contentDescription = "刷新")
                    }
                }
                IconButton(onClick = onOpenSearch) {
                    Icon(Icons.Filled.Search, contentDescription = "搜索")
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Filled.Settings, contentDescription = "设置")
                }
            }

            FilterRow(tabs, filter, onSelect = { filter = it })

            FollowList(
                items = filtered,
                followsEmpty = follows.isEmpty(), loaded = loaded,
                tablet = false,
                listState = listState,
                gridState = gridState,
                liveStatus = liveStatus,
                onOpenRoom = onOpenRoom,
                onToggleTop = { viewModel.toggleTop(it) },
                onDelete = { viewModel.remove(it) },
            )
        }
    } else {
        // 平板：左侧导航栏 + 右侧网格
        Row(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(224.dp)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 12.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // 平台多时可滚动，避免把下方 刷新/搜索/分类/设置 挤出屏幕
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    tabs.forEach { tab ->
                        val count = if (tab.platformId == null) follows.size
                        else follows.count { it.platform == tab.platformId }
                        SideNavItem(
                            label = tab.label,
                            selected = filter == tab.platformId,
                            trailing = count.toString(),
                            onClick = { filter = tab.platformId },
                        )
                    }
                }

                SideNavItem(
                    label = if (refreshing) "刷新中…" else "刷新",
                    icon = Icons.Filled.Refresh,
                    onClick = { if (!refreshing) viewModel.refresh() }
                )
                SideNavItem(label = "搜索", icon = Icons.Filled.Search, onClick = onOpenSearch)
                SideNavItem(label = "分类", icon = Icons.Filled.Apps, onClick = onOpenCategory)
                SideNavItem(label = "解析", icon = Icons.Filled.Link, onClick = { showParseDialog = true })
                SideNavItem(label = "设置", icon = Icons.Filled.Settings, onClick = onOpenSettings)
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .windowInsetsPadding(WindowInsets.statusBars)
            ) {
                Column(modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 20.dp, bottom = 4.dp)) {
                    Text(
                        tabs.firstOrNull { it.platformId == filter }?.label ?: "全部",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                FollowList(
                    items = filtered,
                    followsEmpty = follows.isEmpty(), loaded = loaded,
                    tablet = true,
                    listState = listState,
                    gridState = gridState,
                    liveStatus = liveStatus,
                    onOpenRoom = onOpenRoom,
                    onToggleTop = { viewModel.toggleTop(it) },
                    onDelete = { viewModel.remove(it) },
                )
            }
        }
    }
}

/** 平板侧边导航条目：选中 = 主色容器 + 加粗；右侧可带数量 */
@Composable
private fun SideNavItem(
    label: String,
    onClick: () -> Unit,
    selected: Boolean = false,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    trailing: String? = null,
) {
    val container = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    val content = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(container)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
        }
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = content,
            modifier = Modifier.weight(1f),
            maxLines = 1
        )
        if (trailing != null) {
            Text(trailing, style = MaterialTheme.typography.labelMedium, color = content.copy(alpha = 0.7f))
        }
    }
}

@Composable
private fun FilterRow(
    tabs: List<PlatformTab>,
    current: String?,
    onSelect: (String?) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        tabs.forEach { tab ->
            val selected = current == tab.platformId
            FilterChip(
                selected = selected,
                onClick = { onSelect(tab.platformId) },
                label = { Text(tab.label) },
                shape = RoundedCornerShape(50),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = selected,
                    borderColor = MaterialTheme.colorScheme.outlineVariant,
                    selectedBorderColor = Color.Transparent,
                ),
            )
        }
    }
}

@Composable
private fun FollowList(
    items: List<FollowItem>,
    followsEmpty: Boolean,
    loaded: Boolean,
    tablet: Boolean,
    listState: LazyListState,
    gridState: LazyGridState,
    liveStatus: Map<String, Boolean>,
    onOpenRoom: (String, String) -> Unit,
    onToggleTop: (FollowItem) -> Unit,
    onDelete: (FollowItem) -> Unit,
) {
    if (!loaded) {
        Box(Modifier.fillMaxSize())
        return
    }
    if (items.isEmpty()) {
        CenterHint(
            if (followsEmpty) "暂无关注，点右上角搜索，或去设置页粘贴直播间链接添加" else "该平台下没有直播间",
            modifier = Modifier.fillMaxSize()
        )
        return
    }
    if (!tablet) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(items, key = { "${it.platform}:${it.roomId}" }) { item ->
                FollowItemCard(
                    item = item,
                    isLive = liveStatus["${item.platform}:${item.roomId}"] == true,
                    onClick = { onOpenRoom(item.platform, item.roomId) },
                    onToggleTop = { onToggleTop(item) },
                    onDelete = { onDelete(item) },
                )
            }
        }
    } else {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 320.dp),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            gridItems(items, key = { "${it.platform}:${it.roomId}" }) { item ->
                FollowItemCard(
                    item = item,
                    isLive = liveStatus["${item.platform}:${item.roomId}"] == true,
                    onClick = { onOpenRoom(item.platform, item.roomId) },
                    onToggleTop = { onToggleTop(item) },
                    onDelete = { onDelete(item) },
                )
            }
        }
    }
}

/** 关注卡片：头像（直播中绿色光环）+ 主播名 + 状态/平台标签 + 直播标题；长按弹出 置顶/删除 操作弹窗 */
@Composable
fun FollowItemCard(
    item: FollowItem,
    isLive: Boolean,
    onClick: () -> Unit,
    onToggleTop: () -> Unit,
    onDelete: () -> Unit,
) {
    val platformName = platformLabel(item.platform)
    var showActions by remember { mutableStateOf(false) }
    SliveClickCard(
        onClick = onClick,
        onLongClick = { showActions = true },
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LiveAvatar(model = item.avatar, isLive = isLive, size = 60.dp, fallbackText = item.userName)
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    item.userName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    LiveStatusPill(isLive)
                    SlivePill(platformName)
                }
                if (item.title.isNotEmpty()) {
                    Text(
                        item.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    // 长按操作弹窗：置顶 / 删除（替代卡片上原有的星标与垃圾桶图标）
    if (showActions) {
        AlertDialog(
            onDismissRequest = { showActions = false },
            title = {
                Text(
                    item.userName,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = { Text(platformName) },
            confirmButton = {
                TextButton(onClick = {
                    showActions = false
                    onToggleTop()
                }) {
                    Text(if (item.top) "取消置顶" else "置顶")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showActions = false
                    onDelete()
                }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            }
        )
    }
}

/** 链接解析弹窗（从设置页迁移而来）：粘贴分享链接 → 解析出平台/房间号 → 打开直播间 */
@Composable
internal fun LinkParseDialog(
    onDismiss: () -> Unit,
    onOpenRoom: (platform: String, roomId: String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var linkText by remember { mutableStateOf("") }
    var parsing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!parsing) onDismiss() },
        title = { Text("链接解析") },
        text = {
            Column {
                OutlinedTextField(
                    value = linkText,
                    onValueChange = { linkText = it; error = "" },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("https://live.bilibili.com/xxxxx") },
                    minLines = 2,
                    enabled = !parsing,
                )
                Spacer(Modifier.height(6.dp))
                TextButton(onClick = {
                    val clip = context.getSystemService(android.content.ClipboardManager::class.java)
                    val text = clip?.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                    if (text.isNotEmpty()) linkText = text
                }, enabled = !parsing) {
                    Text("粘贴剪贴板")
                }
                if (error.isNotEmpty()) {
                    Text(
                        error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = linkText.isNotBlank() && !parsing,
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
            ) {
                if (parsing) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text("解析并打开")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !parsing) { Text("取消") }
        },
    )
}
