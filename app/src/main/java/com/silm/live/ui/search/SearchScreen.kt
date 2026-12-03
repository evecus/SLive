package com.silm.live.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.silm.live.core.SearchAnchorItem
import com.silm.live.core.SearchRoomItem
import com.silm.live.core.SiteManager
import com.silm.live.ui.AppLayout
import com.silm.live.ui.components.CenterHint
import com.silm.live.ui.components.LiveAvatar
import com.silm.live.ui.components.LiveStatusPill
import com.silm.live.ui.components.SilmClickCard
import com.silm.live.ui.theme.HotOrange

/**
 * 搜索页（手机 / 平板版，TV 版见 ui/tv/TvSearchScreen）：
 *  顶部：返回 + 圆角搜索框（带搜索图标与清除按钮）
 *  下方：搜索类型（房间 / 主播）胶囊 + 平台胶囊（同一行横向滚动）
 *  结果：房间 = 封面卡片网格；主播 = 头像卡片；滚到底自动翻页
 */
@Composable
fun SearchScreen(
    layout: AppLayout,
    onBack: () -> Unit,
    onOpenRoom: (platform: String, roomId: String) -> Unit,
    viewModel: SearchViewModel = viewModel(factory = SearchViewModel.Factory(LocalContext.current)),
) {
    val state by viewModel.state.collectAsState()
    val sites by viewModel.sites.collectAsState()
    val keyboard = LocalSoftwareKeyboardController.current

    var keywordInput by remember { mutableStateOf("") }

    val doSearchAction = {
        keyboard?.hide()
        viewModel.doSearch(keywordInput)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // 顶部搜索栏
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(start = 4.dp, end = 16.dp, top = 6.dp, bottom = 4.dp)
                .imePadding(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
            }
            OutlinedTextField(
                value = keywordInput,
                onValueChange = { keywordInput = it },
                modifier = Modifier.weight(1f),
                placeholder = {
                    Text("搜点什么吧", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.outline)
                },
                leadingIcon = {
                    Icon(Icons.Filled.Search, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
                },
                trailingIcon = {
                    if (keywordInput.isNotEmpty()) {
                        IconButton(onClick = { keywordInput = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "清除", tint = MaterialTheme.colorScheme.outline)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { doSearchAction() }),
                textStyle = MaterialTheme.typography.bodyLarge,
            )
        }

        // 类型 + 平台：一行胶囊
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(0 to "房间", 1 to "主播").forEach { (type, label) ->
                SilmChip(label, selected = state.searchType == type, strong = true) { viewModel.setSearchType(type) }
            }
            Box(
                Modifier
                    .padding(horizontal = 4.dp)
                    .size(width = 1.dp, height = 20.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )
            sites.forEach { site ->
                SilmChip(site.name.removeSuffix("直播"), selected = site.id == state.siteId) {
                    viewModel.setSite(site.id)
                }
            }
        }

        SearchResultArea(
            state = state,
            tablet = layout != AppLayout.PHONE,
            onLoadMore = { viewModel.loadMore() },
            onOpenRoom = onOpenRoom,
        )
    }
}

/** 胶囊选项：strong = 选中时用主色实底（类型），否则用浅主色容器（平台） */
@Composable
private fun SilmChip(label: String, selected: Boolean, strong: Boolean = false, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        shape = RoundedCornerShape(50),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            selectedContainerColor = if (strong) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = if (strong) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = MaterialTheme.colorScheme.outlineVariant,
            selectedBorderColor = Color.Transparent,
        ),
    )
}

@Composable
private fun SearchResultArea(
    state: SearchViewModel.UiState,
    tablet: Boolean,
    onLoadMore: () -> Unit,
    onOpenRoom: (String, String) -> Unit,
) {
    val gridState = rememberLazyGridState()
    val site = SiteManager.byId(state.siteId)

    // 滚动到接近底部时自动加载下一页
    val shouldLoadMore by remember {
        derivedStateOf {
            val info = gridState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 4
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) onLoadMore()
    }

    if (state.loading && resultCount(state) == 0) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val error = state.error
    if (error.isNotEmpty() && resultCount(state) == 0) {
        CenterHint(error, Modifier.fillMaxSize(), isError = true)
        return
    }
    if (state.searched && resultCount(state) == 0) {
        CenterHint(if (site == null) "平台不存在" else "没有找到相关内容", Modifier.fillMaxSize())
        return
    }
    if (!state.searched) {
        CenterHint("输入关键词开始搜索", Modifier.fillMaxSize())
        return
    }

    val isRoom = state.searchType == 0
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = if (isRoom) (if (tablet) 220.dp else 150.dp) else (if (tablet) 300.dp else 280.dp)),
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (isRoom) {
            items(state.roomItems, key = { "${state.siteId}:${it.roomId}:${it.title}" }) { item ->
                RoomResultCard(item = item, onClick = { onOpenRoom(state.siteId, item.roomId) })
            }
        } else {
            items(state.anchorItems, key = { "${state.siteId}:${it.roomId}:${it.userName}" }) { item ->
                AnchorResultCard(item = item, onClick = { onOpenRoom(state.siteId, item.roomId) })
            }
        }
        if (state.loading && resultCount(state) > 0) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                }
            }
        }
    }
}

private fun resultCount(state: SearchViewModel.UiState): Int =
    if (state.searchType == 0) state.roomItems.size else state.anchorItems.size

/** 房间卡片：16:9 封面（右下人气徽标）+ 标题 + 主播名 */
@Composable
private fun RoomResultCard(item: SearchRoomItem, onClick: () -> Unit) {
    SilmClickCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Box {
            AsyncImage(
                model = item.cover,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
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
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(2.dp))
                    Text(
                        formatOnline(item.online),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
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
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

/** 主播卡片：头像（直播中绿色光环）+ 昵称 + 状态标签 */
@Composable
private fun AnchorResultCard(item: SearchAnchorItem, onClick: () -> Unit) {
    SilmClickCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LiveAvatar(model = item.avatar, isLive = item.liveStatus, size = 56.dp)
            Spacer(Modifier.width(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    item.userName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                LiveStatusPill(item.liveStatus)
            }
        }
    }
}

/** 人气格式化：>=1万 显示 "x.x万" */
private fun formatOnline(online: Long): String = when {
    online >= 10000 -> String.format("%.1f万", online / 10000f)
    else -> online.toString()
}
