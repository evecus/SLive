@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.slive.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Text
import com.slive.ui.tv.TvButton
import com.slive.ui.tv.TvButtonKind
import com.slive.ui.tv.TvChip
import com.slive.ui.tv.LocalTvColors
import com.slive.ui.tv.TvColors
import com.slive.ui.tv.TvPaletteDark
import com.slive.ui.tv.withAccent
import com.slive.ui.theme.LocalAccentColor
import com.slive.ui.theme.tint
import com.slive.ui.tv.TvPill
import com.slive.ui.tv.TvType

/** TV 弹幕字号档位 (sp → 名称)，5 档，与 TV 设置页一致；手机端档位独立 */
private val DANMAKU_SIZES = listOf(18 to "小", 23 to "标准", 28 to "大", 33 to "特大", 38 to "超大")

/** 弹幕屏占比档位 (%)，与设置页一致 */
private val DANMAKU_AREAS = listOf(10, 25, 50, 75, 100)

private val PanelBg = Color(0xEB0F1420)

/** 底部按钮序号 */
private const val B_QUALITY = 0
private const val B_LINE = 1
private const val B_ASPECT = 2
private const val B_DECODE = 3
private const val B_DANMAKU = 4
private const val B_SIZE = 5
private const val B_AREA = 6
private const val B_REFRESH = 7
private const val B_FOLLOW = 8
private const val B_COUNT = 9

private class MenuSpec(
    val title: String,
    val options: List<Pair<Any, String>>,
    val selected: Any?,
    val onSelect: (Any) -> Unit,
)

/**
 * TV 全屏播放控制层：
 *  - 顶部渐变：标题 / 主播 · 平台 / 在线人数
 *  - 底部：圆角深色控制条，每个按钮「图标 + 名称 + 当前值」，聚焦为白色实底放大；
 *    带选项的按钮点击后在控制条上方展开一排选项胶囊（不再使用下拉菜单窗口，遥控器焦点不会丢）
 *
 * 显示/隐藏由上层控制（下键/菜单键/确认键唤出，3s 无操作自动隐藏）：
 *  - 任意按钮点击 → [onInteract] 重置计时
 *  - 选项面板展开期间 → [onMenuOpenChange] 通知上层暂停自动隐藏；返回键先收起面板
 */
@Composable
fun TvPlayerControls(
    title: String,
    subtitle: String,
    online: String?,
    qualities: List<String>,
    selectedQuality: String?,
    onSelectQuality: (String) -> Unit,
    lineCount: Int,
    lineIndex: Int,
    onSelectLine: (Int) -> Unit,
    aspect: VideoAspect,
    onSelectAspect: (VideoAspect) -> Unit,
    decodeMode: String,
    onToggleDecode: () -> Unit,
    danmakuEnabled: Boolean,
    onToggleDanmaku: () -> Unit,
    danmakuTextSp: Int,
    onSelectTextSp: (Int) -> Unit,
    danmakuArea: Int,
    onSelectArea: (Int) -> Unit,
    isFollowed: Boolean,
    onToggleFollow: () -> Unit,
    onRefresh: () -> Unit,
    firstFocus: FocusRequester,
    onInteract: () -> Unit,
    onMenuOpenChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 当前展开的选项面板（-1 = 无）
    var openMenu by remember { mutableIntStateOf(-1) }

    val showQuality = qualities.isNotEmpty()
    val showLine = lineCount > 1
    val firstVisible = if (showQuality) B_QUALITY else if (showLine) B_LINE else B_ASPECT
    // 第一个可见按钮复用上层传入的 firstFocus（控制层出现时的默认焦点）
    val buttonFocus = remember(firstFocus, firstVisible) {
        List(B_COUNT) { if (it == firstVisible) firstFocus else FocusRequester() }
    }

    LaunchedEffect(openMenu) { onMenuOpenChange(openMenu >= 0) }
    BackHandler(enabled = openMenu >= 0) {
        val idx = openMenu
        openMenu = -1
        onInteract()
        runCatching { buttonFocus[idx].requestFocus() }
    }

    fun menuSpec(index: Int): MenuSpec? = when (index) {
        B_QUALITY -> MenuSpec("清晰度", qualities.map { it to it }, selectedQuality) { onSelectQuality(it as String) }
        B_LINE -> MenuSpec("线路", (0 until lineCount).map { it to "线路 ${it + 1}" }, lineIndex) { onSelectLine(it as Int) }
        B_ASPECT -> MenuSpec("画面比例", VideoAspect.entries.map { it to it.label }, aspect) { onSelectAspect(it as VideoAspect) }
        B_SIZE -> MenuSpec("弹幕大小", DANMAKU_SIZES.map { it.first to it.second }, danmakuTextSp) { onSelectTextSp(it as Int) }
        B_AREA -> MenuSpec("弹幕屏占比", DANMAKU_AREAS.map { it to "$it%" }, danmakuArea) { onSelectArea(it as Int) }
        else -> null
    }

    fun toggleMenu(index: Int) {
        openMenu = if (openMenu == index) -1 else index
        onInteract()
    }

    // 控制层叠在视频上，背景恒为深色面板：内部按钮/胶囊必须固定使用深色调色板，
    // 否则浅色主题下文字(深色)压在深色面板上看不清。
    val accent = LocalAccentColor.current
    val darkPalette = remember(accent) { TvPaletteDark.withAccent(accent) }
    CompositionLocalProvider(LocalTvColors provides darkPalette) {
    Box(modifier = modifier) {
        // ---------- 顶部：标题信息 ----------
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.75f), Color.Transparent)))
                .padding(start = 48.dp, end = 48.dp, top = 28.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                title,
                style = TvType.Title,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    subtitle,
                    style = TvType.Body,
                    color = Color.White.copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (online != null) {
                    TvPill(
                        "在线 $online",
                        background = LocalTvColors.current.Accent.copy(alpha = 0.22f),
                        color = accent.tint(Color(0xFF7FE3EA)),
                        dot = TvColors.Live,
                    )
                }
            }
        }

        // ---------- 底部：选项面板 + 控制条 ----------
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
                .padding(start = 40.dp, end = 40.dp, top = 56.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val spec = if (openMenu >= 0) menuSpec(openMenu) else null
            if (spec != null) {
                val chipFocus = remember(openMenu) { List(spec.options.size) { FocusRequester() } }
                LaunchedEffect(openMenu) {
                    kotlinx.coroutines.delay(60)
                    val i = spec.options.indexOfFirst { it.first == spec.selected }.coerceAtLeast(0)
                    runCatching { chipFocus[i].requestFocus() }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(PanelBg, RoundedCornerShape(22.dp))
                        .border(1.dp, TvColors.Outline, RoundedCornerShape(22.dp))
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(spec.title, style = TvType.Heading, color = Color.White)
                    Spacer(Modifier.width(24.dp))
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        spec.options.forEachIndexed { i, (value, text) ->
                            TvChip(
                                label = text,
                                selected = value == spec.selected,
                                modifier = Modifier.focusRequester(chipFocus[i]),
                                onClick = {
                                    val idx = openMenu
                                    openMenu = -1
                                    spec.onSelect(value)
                                    onInteract()
                                    runCatching { buttonFocus[idx].requestFocus() }
                                },
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PanelBg, RoundedCornerShape(26.dp))
                    .border(1.dp, TvColors.Outline, RoundedCornerShape(26.dp))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showQuality) {
                    BarButton(
                        Icons.Filled.HighQuality, "清晰度", selectedQuality ?: "-",
                        expanded = openMenu == B_QUALITY,
                        modifier = Modifier.focusRequester(buttonFocus[B_QUALITY]),
                    ) { toggleMenu(B_QUALITY) }
                }
                if (showLine) {
                    BarButton(
                        Icons.Filled.Dns, "线路", "${lineIndex + 1}/$lineCount",
                        expanded = openMenu == B_LINE,
                        modifier = Modifier.focusRequester(buttonFocus[B_LINE]),
                    ) { toggleMenu(B_LINE) }
                }
                BarButton(
                    Icons.Filled.AspectRatio, "画面", aspect.label,
                    expanded = openMenu == B_ASPECT,
                    modifier = Modifier.focusRequester(buttonFocus[B_ASPECT]),
                ) { toggleMenu(B_ASPECT) }
                BarButton(
                    Icons.Filled.Memory, "解码",
                    when (decodeMode) { "hw" -> "硬解"; "sw" -> "软解"; else -> "自动" },
                    modifier = Modifier.focusRequester(buttonFocus[B_DECODE]),
                ) { onInteract(); onToggleDecode() }

                BarDivider()

                BarButton(
                    if (danmakuEnabled) Icons.Filled.ChatBubble else Icons.Filled.ChatBubbleOutline,
                    "弹幕", if (danmakuEnabled) "开" else "关",
                    modifier = Modifier.focusRequester(buttonFocus[B_DANMAKU]),
                ) { onInteract(); onToggleDanmaku() }
                BarButton(
                    Icons.Filled.FormatSize, "字号",
                    DANMAKU_SIZES.firstOrNull { it.first == danmakuTextSp }?.second ?: "${danmakuTextSp}sp",
                    expanded = openMenu == B_SIZE,
                    modifier = Modifier.focusRequester(buttonFocus[B_SIZE]),
                ) { toggleMenu(B_SIZE) }
                BarButton(
                    Icons.Filled.Height, "屏占比", "$danmakuArea%",
                    expanded = openMenu == B_AREA,
                    modifier = Modifier.focusRequester(buttonFocus[B_AREA]),
                ) { toggleMenu(B_AREA) }

                BarDivider()

                BarButton(
                    Icons.Filled.Refresh, "刷新", "重载",
                    modifier = Modifier.focusRequester(buttonFocus[B_REFRESH]),
                ) { onInteract(); onRefresh() }
                BarButton(
                    if (isFollowed) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    "关注", if (isFollowed) "已关注" else "未关注",
                    iconTint = if (isFollowed) TvColors.Pink else null,
                    modifier = Modifier.focusRequester(buttonFocus[B_FOLLOW]),
                ) { onInteract(); onToggleFollow() }
            }
        }
    }
    }
}

@Composable
private fun BarDivider() {
    Box(
        Modifier
            .padding(horizontal = 6.dp)
            .size(width = 1.dp, height = 40.dp)
            .background(TvColors.Outline)
    )
}

/** 控制条按钮：图标 + 名称 + 当前值；展开选项面板时名称前不额外标记，仅保持聚焦白底 */
@Composable
private fun BarButton(
    icon: ImageVector,
    name: String,
    value: String,
    modifier: Modifier = Modifier,
    expanded: Boolean = false,
    iconTint: Color? = null,
    onClick: () -> Unit,
) {
    TvButton(
        onClick = onClick,
        modifier = modifier,
        kind = TvButtonKind.Ghost,
        selected = expanded,
        shape = RoundedCornerShape(18.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        focusedScale = 1.08f,
    ) {
        Column(
            modifier = Modifier.width(92.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (iconTint != null) {
                Icon(icon, contentDescription = name, tint = iconTint, modifier = Modifier.size(30.dp))
            } else {
                Icon(icon, contentDescription = name, modifier = Modifier.size(30.dp))
            }
            Spacer(Modifier.height(4.dp))
            Text(
                value,
                style = TvType.Label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Text(
                name,
                style = TvType.Caption,
                color = LocalContentColor.current.copy(alpha = 0.65f),
                maxLines = 1,
                textAlign = TextAlign.Center,
            )
        }
    }
}
