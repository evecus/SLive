package com.slive.ui.category

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.item as gridItem
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.slive.core.CategoryRoomItem
import com.slive.core.LiveCategory
import com.slive.core.LiveSite
import com.slive.core.LiveSubCategory
import com.slive.core.SiteManager
import com.slive.ui.AppLayout
import com.slive.ui.components.CenterHint
import com.slive.ui.components.sliveCardBorder
import com.slive.ui.components.sliveCardColors
import com.slive.ui.theme.HotOrange

/**
 * 分类页（手机 / 平板版，TV 版见 ui/tv/TvCategoryScreen），移植自 simple_live 的分类页：
 *  - 顶部平台标签（手机=横滚胶囊，平板=左侧导航栏）
 *  - 大分组标题（网游/单机/…）+ 子分区【文字卡片】网格（不显示分类图片）
 *  - 子分区超过 15 个时折叠，末尾出现「显示全部」卡片（与 simple_live 一致）
 */
@Composable
fun CategoryScreen(
    layout: AppLayout,
    onBack: () -> Unit,
    onOpenCategory: (platform: String, parentId: String, cateId: String, cateName: String) -> Unit,
    viewModel: CategoryViewModel = viewModel(factory = CategoryViewModel.Factory(LocalContext.current)),
) {
    val state by viewModel.state.collectAsState()
    val sites by viewModel.sites.collectAsState()
    val tablet = layout != AppLayout.PHONE

    if (!tablet) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 顶栏：返回 + 平台胶囊
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(start = 4.dp, end = 16.dp, top = 6.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                }
                PlatformChips(
                    sites = sites,
                    current = state.siteId,
                    onSelect = { viewModel.setSite(it) },
                    modifier = Modifier.weight(1f),
                )
            }
            CategoryBody(
                state = state,
                gridMinSize = 96.dp,
                onOpenCategory = { siteId, sub ->
                    onOpenCategory(siteId, sub.parentId, sub.id, sub.name)
                },
            )
        }
    } else {
        // 平板：左侧平台导航 + 右侧分组网格
        Row(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(224.dp)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 12.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                    Text("分类", style = MaterialTheme.typography.headlineSmall)
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    sites.forEach { site ->
                        CategoryNavItem(
                            label = site.name.removeSuffix("直播"),
                            selected = site.id == state.siteId,
                            onClick = { viewModel.setSite(site.id) },
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .windowInsetsPadding(WindowInsets.statusBars),
            ) {
                PlatformChips(
                    sites = sites,
                    current = state.siteId,
                    onSelect = { viewModel.setSite(it) },
                    modifier = Modifier.fillMaxWidth(),
                )
                CategoryBody(
                    state = state,
                    gridMinSize = 110.dp,
                    onOpenCategory = { siteId, sub ->
                        onOpenCategory(siteId, sub.parentId, sub.id, sub.name)
                    },
                )
            }
        }
    }
}

/** 平台胶囊行 */
@Composable
private fun PlatformChips(
    sites: List<LiveSite>,
    current: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        sites.forEach { site ->
            val selected = site.id == current
            FilterChip(
                selected = selected,
                onClick = { onSelect(site.id) },
                label = { Text(site.name.removeSuffix("直播")) },
                shape = RoundedCornerShape(50),
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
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

/** 平板左侧导航条目 */
@Composable
private fun CategoryNavItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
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
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = content,
            maxLines = 1,
        )
    }
}

// ---------------- 分类主体 ----------------

/** 网格数据项：分组标题 / 子分区卡片 / 显示全部 */
internal sealed class CategoryGridItem {
    data class Header(val key: String, val name: String) : CategoryGridItem()
    data class Card(val key: String, val sub: LiveSubCategory) : CategoryGridItem()
    data class More(val key: String, val groupKey: String) : CategoryGridItem()
}

/** 每组显示前 15 个 + 显示全部（折叠阈值与 simple_live 一致：<19 个默认全显） */
internal const val COLLAPSE_COUNT = 15
internal const val COLLAPSE_THRESHOLD = 19

internal fun buildCategoryGridItems(
    siteId: String,
    categories: List<LiveCategory>,
    expandedGroups: Set<String>,
): List<CategoryGridItem> {
    val items = mutableListOf<CategoryGridItem>()
    categories.forEach { group ->
        val groupKey = "$siteId:${group.id}"
        items.add(CategoryGridItem.Header(key = "$groupKey:header", name = group.name))
        val collapsed = group.children.size >= COLLAPSE_THRESHOLD && groupKey !in expandedGroups
        val children = if (collapsed) group.children.take(COLLAPSE_COUNT) else group.children
        children.forEach { sub ->
            items.add(CategoryGridItem.Card(key = "$groupKey:card:${sub.id}", sub = sub))
        }
        if (collapsed) items.add(CategoryGridItem.More(key = "$groupKey:more", groupKey = groupKey))
    }
    return items
}

@Composable
internal fun CategoryBody(
    state: CategoryViewModel.UiState,
    gridMinSize: Dp,
    onOpenCategory: (String, LiveSubCategory) -> Unit,
) {
    if (state.loading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
    if (state.error.isNotEmpty()) {
        CenterHint(state.error, Modifier.fillMaxSize(), isError = true)
        return
    }
    if (state.categories.isEmpty()) {
        CenterHint("该平台暂不支持分类", Modifier.fillMaxSize())
        return
    }

    // 折叠状态：groupKey = "siteId:groupId"，退出页面返回后保留
    val expandedSaver = Saver<MutableSet<String>, List<String>>(
        save = { it.toList() },
        restore = { it.toMutableSet() },
    )
    var expandedGroups by rememberSaveable(state.siteId, saver = expandedSaver) {
        mutableStateOf(mutableSetOf<String>())
    }

    val gridItems = remember(state.categories, state.siteId, expandedGroups) {
        buildCategoryGridItems(state.siteId, state.categories, expandedGroups)
    }
    val gridState = rememberLazyGridState()

    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = gridMinSize),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        gridItems.forEach { entry ->
            when (entry) {
                is CategoryGridItem.Header -> gridItem(
                    key = entry.key,
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    Text(
                        entry.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp, bottom = 2.dp, start = 4.dp),
                    )
                }
                is CategoryGridItem.Card -> gridItem(key = entry.key) {
                    CategoryTextCard(
                        name = entry.sub.name,
                        onClick = { onOpenCategory(state.siteId, entry.sub) },
                    )
                }
                is CategoryGridItem.More -> gridItem(key = entry.key) {
                    CategoryTextCard(
                        name = "显示全部",
                        onClick = { expandedGroups = expandedGroups + entry.groupKey },
                    )
                }
            }
        }
    }
}

/** 分类文字卡片：无图片，纯文字居中（本需求：不显示分类图片，做文字卡片） */
@Composable
internal fun CategoryTextCard(
    name: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ---------------- 分类详情页 ----------------

/**
 * 分类详情页（手机 / 平板版）：
 *  - 分区还有子分区（抖音多级分区）→ 继续展示子分区文字卡片
 *  - 否则展示分区下的直播间封面卡片网格，滚动到底自动翻页
 */
@Composable
fun CategoryDetailScreen(
    layout: AppLayout,
    platform: String,
    parentId: String,
    cateId: String,
    cateName: String,
    onBack: () -> Unit,
    onOpenCategory: (platform: String, parentId: String, cateId: String, cateName: String) -> Unit,
    onOpenRoom: (platform: String, roomId: String) -> Unit,
    viewModel: CategoryDetailViewModel = viewModel(
        factory = CategoryDetailViewModel.Factory(LocalContext.current, platform, cateId, cateName, parentId),
        key = "$platform:$cateId",
    ),
) {
    val state by viewModel.state.collectAsState()
    val siteName = SiteManager.byId(platform)?.name?.removeSuffix("直播") ?: platform

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(start = 4.dp, end = 16.dp, top = 6.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    cateName,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    siteName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        }

        if (state.children.isNotEmpty()) {
            // 多级分区：子分区文字卡片
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = if (layout == AppLayout.PHONE) 96.dp else 110.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(state.children, key = { it.id }) { sub ->
                    CategoryTextCard(name = sub.name, onClick = {
                        onOpenCategory(platform, sub.parentId, sub.id, sub.name)
                    })
                }
            }
        } else {
            CategoryRoomGrid(
                state = state,
                tablet = layout != AppLayout.PHONE,
                onLoadMore = { viewModel.loadMore() },
                onOpenRoom = onOpenRoom,
            )
        }
    }
}

@Composable
private fun CategoryRoomGrid(
    state: CategoryDetailViewModel.UiState,
    tablet: Boolean,
    onLoadMore: () -> Unit,
    onOpenRoom: (String, String) -> Unit,
) {
    val gridState = rememberLazyGridState()
    // 滚动到接近底部自动加载下一页
    val shouldLoadMore by remember {
        derivedStateOf {
            val info = gridState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 4
        }
    }
    LaunchedEffect(shouldLoadMore) { if (shouldLoadMore) onLoadMore() }

    when {
        state.loading && state.items.isEmpty() && !state.loaded -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        state.error.isNotEmpty() && state.items.isEmpty() -> {
            CenterHint(state.error, Modifier.fillMaxSize(), isError = true)
        }
        state.loaded && state.items.isEmpty() -> {
            CenterHint("该分区下暂无直播间", Modifier.fillMaxSize())
        }
        else -> LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Adaptive(minSize = if (tablet) 220.dp else 150.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(state.items, key = { "${it.roomId}:${it.title}" }) { item ->
                CategoryRoomCard(item = item, onClick = { onOpenRoom(item.roomId) })
            }
            if (state.loading && state.items.isNotEmpty()) {
                gridItem(key = "loading", span = { GridItemSpan(maxLineSpan) }) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    }
                }
            }
        }
    }
}

/** 分类直播间卡片：16:9 封面（右下人气徽标）+ 标题 + 主播名（与搜索页房间卡片一致） */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun CategoryRoomCard(item: CategoryRoomItem, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        colors = sliveCardColors(),
        border = sliveCardBorder(),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column {
            Box {
                AsyncImage(
                    model = item.cover,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
                if (item.online > 0) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0x99000000))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.LocalFireDepartment,
                            contentDescription = null,
                            tint = HotOrange,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(2.dp))
                        Text(
                            formatOnline(item.online),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                        )
                    }
                }
            }
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                Text(
                    item.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    item.userName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

/** 人气格式化：>=1万 显示 "x.x万" */
internal fun formatOnline(online: Long): String = when {
    online >= 10000 -> String.format("%.1f万", online / 10000f)
    else -> online.toString()
}
