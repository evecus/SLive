@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.slive.ui.tv

import com.slive.ui.tv.LocalTvColors

import androidx.compose.foundation.background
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.slive.core.CategoryRoomItem
import com.slive.core.LiveSite
import com.slive.core.LiveSubCategory
import com.slive.core.SiteManager
import com.slive.ui.category.CategoryGridItem
import com.slive.ui.category.COLLAPSE_COUNT
import com.slive.ui.category.COLLAPSE_THRESHOLD
import com.slive.ui.category.CategoryDetailViewModel
import com.slive.ui.category.CategoryViewModel
import com.slive.ui.category.buildCategoryGridItems
import com.slive.ui.category.formatOnline

/**
 * TV 分类页（移植自 simple_live 的分类页）：
 *  - 左侧导航栏：平台列表（与关注页一致的焦点链）
 *  - 右侧：大分组标题（吸顶式逐组排版）+ 子分区【文字卡片】网格（不显示分类图片）
 *  - 子分区超过 15 个时折叠，末尾出现「显示全部」卡片
 */
@Composable
fun TvCategoryScreen(
    onBack: () -> Unit,
    onOpenCategory: (platform: String, parentId: String, cateId: String, cateName: String) -> Unit,
    viewModel: CategoryViewModel = viewModel(factory = CategoryViewModel.Factory(LocalContext.current)),
) {
    val state by viewModel.state.collectAsState()
    val sites by viewModel.sites.collectAsState()

    // 折叠状态（进入详情页返回后保留）
    val expandedSaver = androidx.compose.runtime.saveable.Saver<Set<String>, List<String>>(
        save = { it.toList() },
        restore = { it.toSet() },
    )
    var expandedGroups by rememberSaveable(state.siteId, saver = expandedSaver) {
        mutableStateOf(setOf<String>())
    }

    val navFocus = remember(sites.size) { List(sites.size + 1) { FocusRequester() } }
    fun navModifier(i: Int): Modifier = Modifier
        .focusRequester(navFocus[i])
        .focusProperties {
            if (i > 0) up = navFocus[i - 1]
            if (i < navFocus.lastIndex) down = navFocus[i + 1]
        }

    // 进入页面：聚焦第一个平台（失败时退回返回按钮由系统处理）
    LaunchedEffect(sites.size) {
        kotlinx.coroutines.delay(150)
        if (sites.isNotEmpty()) {
            runCatching { navFocus[0].requestFocus() }
        }
    }

    val gridItems = remember(state.categories, state.siteId, expandedGroups) {
        buildCategoryGridItems(state.siteId, state.categories, expandedGroups)
    }
    val gridState = rememberLazyGridState()
    val gridFocus = remember(state.siteId) { TvGridFocus() }

    TvScreenBackground {
        Row(modifier = Modifier.fillMaxSize()) {
            // ---------------- 左侧平台导航 ----------------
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
                    modifier = Modifier.padding(start = 12.dp, bottom = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(width = 6.dp, height = 34.dp)
                            .background(LocalTvColors.current.Accent, RoundedCornerShape(3.dp))
                    )
                    Spacer(Modifier.width(14.dp))
                    Text("分类", style = TvType.Display, color = LocalTvColors.current.TextPrimary)
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    sites.forEachIndexed { index, site ->
                        TvButton(
                            onClick = { viewModel.setSite(site.id) },
                            modifier = navModifier(index).fillMaxWidth(),
                            selected = site.id == state.siteId,
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                            focusedScale = 1.04f,
                        ) {
                            Text(
                                site.name.removeSuffix("直播"),
                                style = TvType.Heading,
                                maxLines = 1,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                TvTextButton(
                    label = "返回",
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    onClick = onBack,
                    modifier = navModifier(sites.size),
                )
            }

            // ---------------- 右侧分组网格 ----------------
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .windowInsetsPadding(WindowInsets.statusBars),
            ) {
                when {
                    state.loading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = LocalTvColors.current.Accent)
                    }
                    state.error.isNotEmpty() -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(state.error, style = TvType.Heading, color = LocalTvColors.current.Error)
                    }
                    state.categories.isEmpty() -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("该平台暂不支持分类", style = TvType.Heading, color = LocalTvColors.current.TextSecondary)
                    }
                    else -> LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Adaptive(minSize = 170.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .tvGridVerticalFocus(gridState, gridFocus, gridItems.size, 16.dp),
                        contentPadding = PaddingValues(horizontal = 44.dp, vertical = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        gridItems.forEachIndexed { index, entry ->
                            when (entry) {
                                is CategoryGridItem.Header -> gridItem(
                                    key = entry.key,
                                    span = { GridItemSpan(maxLineSpan) },
                                ) {
                                    TvGroupHeader(entry.name)
                                }
                                is CategoryGridItem.Card -> gridItem(key = entry.key) {
                                    TvCategoryTextCard(
                                        name = entry.sub.name,
                                        modifier = Modifier.tvGridItem(gridFocus, index),
                                        onClick = { onOpenCategory(state.siteId, entry.sub.parentId, entry.sub.id, entry.sub.name) },
                                    )
                                }
                                is CategoryGridItem.More -> gridItem(key = entry.key) {
                                    TvCategoryTextCard(
                                        name = "显示全部",
                                        modifier = Modifier.tvGridItem(gridFocus, index),
                                        onClick = { expandedGroups = expandedGroups + entry.groupKey },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvGroupHeader(name: String) {
    Text(
        name,
        style = TvType.Title,
        color = LocalTvColors.current.TextPrimary,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp, bottom = 4.dp, start = 4.dp),
    )
}

/** TV 分类文字卡片：无图片，纯文字（焦点 = 白描边 + 放大 + 辉光） */
@Composable
private fun TvCategoryTextCard(
    name: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TvButton(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().height(64.dp),
        kind = TvButtonKind.Tonal,
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        focusedScale = 1.08f,
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                name,
                style = TvType.Label,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ---------------- TV 分类详情页 ----------------

/**
 * TV 分类详情页：
 *  - 分区还有子分区（抖音多级分区）→ 继续展示子分区文字卡片
 *  - 否则展示分区下的直播间封面卡片网格，滚动到底自动翻页
 */
@Composable
fun TvCategoryDetailScreen(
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
    val gridState = rememberLazyGridState()
    val gridFocus = remember(cateId) { TvGridFocus() }
    val backFocus = remember { FocusRequester() }

    // 滚动到接近底部自动加载下一页
    val shouldLoadMore by remember {
        derivedStateOf {
            val info = gridState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 4
        }
    }
    LaunchedEffect(shouldLoadMore) { if (shouldLoadMore) viewModel.loadMore() }

    val hasChildren = state.children.isNotEmpty()

    TvScreenBackground {
        Column(modifier = Modifier.fillMaxSize()) {
            TvScreenHeader(
                title = cateName,
                subtitle = siteName,
                onBack = onBack,
                backFocus = backFocus,
            )

            when {
                state.loading && !state.loaded ->
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = LocalTvColors.current.Accent)
                    }
                state.error.isNotEmpty() && state.items.isEmpty() && !hasChildren ->
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(state.error, style = TvType.Heading, color = LocalTvColors.current.Error)
                    }
                hasChildren -> {
                    // 多级分区：子分区文字卡片
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Adaptive(minSize = 170.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .tvGridVerticalFocus(gridState, gridFocus, state.children.size, 16.dp),
                        contentPadding = PaddingValues(horizontal = 44.dp, vertical = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        items(state.children, key = { it.id }) { sub ->
                            TvCategoryTextCard(
                                name = sub.name,
                                modifier = Modifier.tvGridItem(gridFocus, state.children.indexOf(sub)),
                                onClick = { onOpenCategory(platform, sub.parentId, sub.id, sub.name) },
                            )
                        }
                    }
                }
                state.items.isEmpty() && state.loaded ->
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("该分区下暂无直播间", style = TvType.Heading, color = LocalTvColors.current.TextSecondary)
                    }
                else -> LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Adaptive(minSize = 320.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .tvGridVerticalFocus(gridState, gridFocus, state.items.size, 22.dp),
                    contentPadding = PaddingValues(horizontal = 44.dp, vertical = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                    verticalArrangement = Arrangement.spacedBy(22.dp),
                ) {
                    items(state.items, key = { "${it.roomId}:${it.title}" }) { item ->
                        val index = state.items.indexOf(item)
                        TvCategoryRoomCard(
                            item = item,
                            onClick = { onOpenRoom(platform, item.roomId) },
                            modifier = Modifier.tvGridItem(gridFocus, index),
                        )
                    }
                    if (state.loading && state.items.isNotEmpty()) {
                        gridItem(key = "loading", span = { GridItemSpan(maxLineSpan) }) {
                            Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(32.dp),
                                    strokeWidth = 3.dp,
                                    color = LocalTvColors.current.Accent,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** TV 分类直播间卡片：16:9 封面（右下人气徽标）+ 标题 + 主播名 */
@Composable
private fun TvCategoryRoomCard(
    item: CategoryRoomItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TvCard(onClick = onClick, modifier = modifier.fillMaxWidth()) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(LocalTvColors.current.SurfaceHigh)
            ) {
                AsyncImage(
                    model = item.cover,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (item.online > 0) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xAA000000))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.LocalFireDepartment,
                            contentDescription = null,
                            tint = LocalTvColors.current.Warning,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(formatOnline(item.online), style = TvType.Caption, color = Color.White)
                    }
                }
            }
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(item.title, style = TvType.Label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text(
                    item.userName,
                    style = TvType.Caption,
                    color = LocalTvColors.current.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
