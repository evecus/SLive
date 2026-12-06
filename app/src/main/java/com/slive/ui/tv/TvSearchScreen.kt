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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items as rowItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.slive.core.SearchAnchorItem
import com.slive.core.SearchRoomItem
import com.slive.ui.search.SearchViewModel

/**
 * TV 搜索页：
 *  顶部：返回 + 搜索类型（房间 / 主播 两个单选胶囊）+ 输入框 + 搜索按钮
 *  中部：平台胶囊行（可横向滚动）
 *  结果：房间 = 16:9 封面卡片网格；主播 = 头像卡片网格；滚到底自动翻页
 */
@Composable
fun TvSearchScreen(
    onBack: () -> Unit,
    onOpenRoom: (platform: String, roomId: String) -> Unit,
    viewModel: SearchViewModel = viewModel(factory = SearchViewModel.Factory(LocalContext.current)),
) {
    val state by viewModel.state.collectAsState()
    val sites by viewModel.sites.collectAsState()
    val keyboard = LocalSoftwareKeyboardController.current
    var keyword by remember { mutableStateOf("") }
    val inputFocus = remember { FocusRequester() }

    val doSearch = {
        keyboard?.hide()
        viewModel.doSearch(keyword)
    }

    // 进入页面直接聚焦输入框（确认键唤出输入法）
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(150)
        runCatching { inputFocus.requestFocus() }
    }

    TvScreenBackground {
        Column(modifier = Modifier.fillMaxSize()) {
            // ---------- 顶栏 ----------
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(start = 48.dp, end = 48.dp, top = 20.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                TvIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    onClick = onBack,
                    kind = TvButtonKind.Tonal,
                )
                TvChip("房间", selected = state.searchType == 0, onClick = { viewModel.setSearchType(0) })
                TvChip("主播", selected = state.searchType == 1, onClick = { viewModel.setSearchType(1) })
                TvTextField(
                    value = keyword,
                    onValueChange = { keyword = it },
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(inputFocus),
                    placeholder = "搜点什么吧",
                    leadingIcon = Icons.Filled.Search,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { doSearch() }),
                )
                TvTextButton(
                    label = "搜索",
                    icon = Icons.Filled.Search,
                    kind = TvButtonKind.Primary,
                    onClick = { doSearch() },
                )
            }

            // ---------- 平台标签 ----------
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 48.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                rowItems(sites, key = { it.id }) { site ->
                    TvChip(
                        label = site.name.removeSuffix("直播"),
                        selected = site.id == state.siteId,
                        onClick = { viewModel.setSite(site.id) },
                    )
                }
            }

            TvSearchResults(state = state, onLoadMore = { viewModel.loadMore() }, onOpenRoom = onOpenRoom)
        }
    }
}

@Composable
private fun TvSearchResults(
    state: SearchViewModel.UiState,
    onLoadMore: () -> Unit,
    onOpenRoom: (String, String) -> Unit,
) {
    val gridState = rememberLazyGridState()
    val count = if (state.searchType == 0) state.roomItems.size else state.anchorItems.size

    val shouldLoadMore by remember {
        derivedStateOf {
            val info = gridState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 4
        }
    }
    LaunchedEffect(shouldLoadMore) { if (shouldLoadMore) onLoadMore() }

    when {
        state.loading && count == 0 -> TvCenterMessage { CircularProgressIndicator(color = LocalTvColors.current.Accent) }
        state.error.isNotEmpty() && count == 0 ->
            TvCenterMessage { Text(state.error, style = TvType.Heading, color = LocalTvColors.current.Error) }
        !state.searched ->
            TvCenterMessage {
                Text("输入关键词开始搜索", style = TvType.Heading, color = LocalTvColors.current.TextPrimary)
                Spacer(Modifier.height(6.dp))
                Text("在输入框按确认键唤出输入法", style = TvType.Body, color = LocalTvColors.current.TextSecondary)
            }
        count == 0 ->
            TvCenterMessage { Text("没有找到相关内容", style = TvType.Heading, color = LocalTvColors.current.TextSecondary) }
        else -> LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Adaptive(minSize = if (state.searchType == 0) 300.dp else 330.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 44.dp, vertical = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(22.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            if (state.searchType == 0) {
                items(state.roomItems, key = { "${state.siteId}:${it.roomId}:${it.title}" }) { item ->
                    TvRoomCard(item) { onOpenRoom(state.siteId, item.roomId) }
                }
            } else {
                items(state.anchorItems, key = { "${state.siteId}:${it.roomId}:${it.userName}" }) { item ->
                    TvAnchorCard(item) { onOpenRoom(state.siteId, item.roomId) }
                }
            }
            if (state.loading && count > 0) {
                item(span = { GridItemSpan(maxLineSpan) }) {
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

@Composable
private fun TvCenterMessage(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, content = content)
    }
}

/** 房间卡片：16:9 封面（右下角人气徽标）+ 标题 + 主播名 */
@Composable
private fun TvRoomCard(item: SearchRoomItem, onClick: () -> Unit) {
    TvCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column {
            Box(modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(LocalTvColors.current.SurfaceHigh)) {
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

/** 主播卡片：头像 + 昵称 + 直播状态 */
@Composable
private fun TvAnchorCard(item: SearchAnchorItem, onClick: () -> Unit) {
    TvCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsyncImage(
                model = item.avatar,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(LocalTvColors.current.SurfaceHigh),
            )
            Spacer(Modifier.width(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(item.userName, style = TvType.Heading, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (item.liveStatus) {
                    TvPill(
                        "直播中",
                        background = LocalTvColors.current.Live.copy(alpha = 0.2f),
                        color = LocalTvColors.current.Live,
                        dot = LocalTvColors.current.Live,
                    )
                } else {
                    TvPill("未开播", color = LocalTvColors.current.TextSecondary)
                }
            }
        }
    }
}

private fun formatOnline(online: Long): String = when {
    online >= 10000 -> String.format("%.1f万", online / 10000f)
    else -> online.toString()
}
