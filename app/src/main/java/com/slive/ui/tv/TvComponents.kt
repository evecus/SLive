@file:OptIn(ExperimentalTvMaterial3Api::class, ExperimentalFoundationApi::class)

package com.slive.ui.tv

import com.slive.ui.tv.LocalTvColors

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.zIndex
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.mutableIntStateOf
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Glow
import androidx.tv.material3.Icon
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import androidx.tv.material3.Border
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type

// ---------------------------------------------------------------------------------------------
// 按钮 / 标签 / 图标按钮
// ---------------------------------------------------------------------------------------------

// ---------------------------------------------------------------------------------------------
// 聚焦放大 / 辉光 的完整显示
// ---------------------------------------------------------------------------------------------

/** 按钮 / 卡片聚焦辉光的外扩半径，与 [Glow] 的 elevation 保持一致。 */
internal val TV_BUTTON_GLOW = 14.dp
internal val TV_CARD_GLOW = 18.dp

/**
 * 让「放大后的焦点框 + 辉光」完整可见。
 *
 * 聚焦放大(graphicsLayer)与辉光都画在布局边界之外，而滚动容器 (verticalScroll / LazyGrid / horizontalScroll)
 * 会沿滚动方向裁剪，且 Compose 默认的「焦点滚入可视区」只保证未放大的布局矩形可见，
 * 条目因此会紧贴容器边缘，放大出去的那圈边框和辉光就被裁掉了。
 *
 * 这里在获得焦点时额外请求滚动，让「放大后的外扩矩形」(布局矩形 + 放大溢出量 + 辉光半径) 整体进入可视区；
 * 同时聚焦时把条目提到兄弟节点之上 (zIndex)，放大的边框不会被相邻条目盖住。
 *
 * 放在修饰链最前面 (zIndex 需要作用在条目根节点上)，[userModifier] 为调用方传入的修饰符。
 */
@Composable
internal fun tvFocusFx(userModifier: Modifier, focusedScale: Float, glow: Dp): Modifier {
    var focused by remember { mutableStateOf(false) }
    val size = remember { mutableStateOf(IntSize.Zero) }
    val requester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    val glowPx = with(LocalDensity.current) { glow.toPx() }
    return Modifier
        .zIndex(if (focused) 1f else 0f)
        .then(userModifier)
        .onSizeChanged { size.value = it }
        .bringIntoViewRequester(requester)
        .onFocusChanged { state ->
            focused = state.hasFocus
            if (state.hasFocus) {
                val w = size.value.width.toFloat()
                val h = size.value.height.toFloat()
                if (w > 0f && h > 0f) {
                    val mx = w * (focusedScale - 1f) / 2f + glowPx
                    val my = h * (focusedScale - 1f) / 2f + glowPx
                    scope.launch { requester.bringIntoView(Rect(-mx, -my, w + mx, h + my)) }
                }
            }
        }
}

enum class TvButtonKind {
    /** 主操作：蓝底白字 */
    Primary,

    /** 次要操作 / 选项：深灰蓝底 */
    Tonal,

    /** 无底色（导航项、图标按钮）：聚焦才出现底色 */
    Ghost,
}

/**
 * TV 通用按钮（基于 tv-material 的 [Surface]）。
 *
 * 焦点：白色实底 + 深色文字 + 放大 1.06 + 蓝色辉光；
 * 选中（未聚焦）：蓝色容器 + 白字，焦点与选中态不会混淆。
 */
@Composable
fun TvButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    kind: TvButtonKind = TvButtonKind.Tonal,
    shape: Shape = RoundedCornerShape(14.dp),
    contentPadding: PaddingValues = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
    focusedScale: Float = 1.06f,
    content: @Composable RowScope.() -> Unit,
) {
    val container = when {
        selected -> LocalTvColors.current.AccentContainer
        kind == TvButtonKind.Primary -> LocalTvColors.current.Accent
        kind == TvButtonKind.Tonal -> LocalTvColors.current.SurfaceHigh
        else -> Color.Transparent
    }
    Surface(
        onClick = onClick,
        modifier = tvFocusFx(modifier, focusedScale, TV_BUTTON_GLOW),
        enabled = enabled,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = container,
            contentColor = LocalTvColors.current.TextPrimary,
            focusedContainerColor = LocalTvColors.current.FocusContainer,
            focusedContentColor = LocalTvColors.current.OnFocus,
            pressedContainerColor = LocalTvColors.current.FocusContainer.copy(alpha = 0.85f),
            pressedContentColor = LocalTvColors.current.OnFocus,
            disabledContainerColor = container.copy(alpha = container.alpha * 0.4f),
            disabledContentColor = LocalTvColors.current.TextPrimary.copy(alpha = 0.35f),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = focusedScale),
        glow = ClickableSurfaceDefaults.glow(
            focusedGlow = Glow(elevationColor = LocalTvColors.current.Glow, elevation = TV_BUTTON_GLOW),
        ),
    ) {
        Row(
            modifier = Modifier.padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

/** 文字按钮 */
@Composable
fun TvTextButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    kind: TvButtonKind = TvButtonKind.Tonal,
) {
    TvButton(onClick = onClick, modifier = modifier, enabled = enabled, kind = kind) {
        if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
        Text(label, style = TvType.Label, maxLines = 1)
    }
}

/** 选项胶囊（设置页 / 播放菜单里的单选项） */
@Composable
fun TvChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    TvButton(
        onClick = onClick,
        modifier = modifier,
        selected = selected,
        shape = RoundedCornerShape(50),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
        focusedScale = 1.08f,
    ) {
        if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
        Text(label, style = TvType.Label, maxLines = 1)
    }
}

/** 圆形图标按钮 */
@Composable
fun TvIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = 52.dp,
    kind: TvButtonKind = TvButtonKind.Ghost,
) {
    TvButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        kind = kind,
        shape = CircleShape,
        contentPadding = PaddingValues(0.dp),
        focusedScale = 1.12f,
    ) {
        Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(size * 0.5f))
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 卡片
// ---------------------------------------------------------------------------------------------

/**
 * 可聚焦卡片（关注项 / 搜索结果）：
 * 聚焦 = 白色 3dp 描边 + 放大 1.05 + 蓝色辉光 + 容器提亮；内容颜色保持白色，无需反色。
 */
@Composable
fun TvCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp),
    focusedScale: Float = 1.05f,
    onFocusChange: (Boolean) -> Unit = {},
    content: @Composable BoxScope.() -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = tvFocusFx(modifier, focusedScale, TV_CARD_GLOW).onFocusChanged { onFocusChange(it.hasFocus) },
        shape = ClickableSurfaceDefaults.shape(shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = LocalTvColors.current.Surface,
            contentColor = LocalTvColors.current.TextPrimary,
            focusedContainerColor = LocalTvColors.current.SurfaceHigh,
            focusedContentColor = LocalTvColors.current.TextPrimary,
            pressedContainerColor = LocalTvColors.current.SurfaceHigh,
            pressedContentColor = LocalTvColors.current.TextPrimary,
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(3.dp, LocalTvColors.current.FocusBorder), shape = shape),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = focusedScale),
        glow = ClickableSurfaceDefaults.glow(
            focusedGlow = Glow(elevationColor = LocalTvColors.current.Glow, elevation = TV_CARD_GLOW),
        ),
        content = content,
    )
}

/** 不可聚焦的分组面板（设置分区等） */
@Composable
fun TvPanel(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(LocalTvColors.current.Surface, RoundedCornerShape(20.dp))
            .border(1.dp, LocalTvColors.current.Outline, RoundedCornerShape(20.dp))
            .padding(28.dp),
        content = content,
    )
}

/** 小标签（平台 / 直播状态） */
@Composable
fun TvPill(
    text: String,
    modifier: Modifier = Modifier,
    background: Color = LocalTvColors.current.SurfaceHigh,
    color: Color = LocalContentColor.current,
    dot: Color? = null,
) {
    Row(
        modifier = modifier
            .background(background, RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot != null) {
            Box(Modifier.size(8.dp).background(dot, CircleShape))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = TvType.Caption, color = color, maxLines = 1)
    }
}

// ---------------------------------------------------------------------------------------------
// 页头
// ---------------------------------------------------------------------------------------------

/** 子页面页头：返回 + 标题（+ 副标题）+ 右侧自定义操作 */
@Composable
fun TvScreenHeader(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    backFocus: FocusRequester? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 48.dp, vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        TvIconButton(
            icon = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "返回",
            onClick = onBack,
            kind = TvButtonKind.Tonal,
            modifier = if (backFocus != null) Modifier.focusRequester(backFocus) else Modifier,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = TvType.Display, color = LocalTvColors.current.TextPrimary, maxLines = 1)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = TvType.Caption,
                    color = LocalTvColors.current.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing()
    }
}

// ---------------------------------------------------------------------------------------------
// 输入框
// ---------------------------------------------------------------------------------------------

/** TV 输入框：聚焦时白色描边 + 提亮底色（遥控器确认键唤出输入法） */
@Composable
fun TvTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    leadingIcon: ImageVector? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .onFocusChanged { focused = it.hasFocus }
            .background(if (focused) LocalTvColors.current.SurfaceHigh else LocalTvColors.current.Surface, shape)
            .border(
                width = if (focused) 3.dp else 1.dp,
                color = if (focused) LocalTvColors.current.FocusBorder else LocalTvColors.current.Outline,
                shape = shape,
            )
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (leadingIcon != null) {
            Icon(
                leadingIcon,
                contentDescription = null,
                tint = LocalTvColors.current.TextSecondary,
                modifier = Modifier.size(26.dp),
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f),
            textStyle = TvType.Body.copy(color = LocalTvColors.current.TextPrimary),
            cursorBrush = SolidColor(LocalTvColors.current.Accent),
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) {
                        Text(placeholder, style = TvType.Body, color = LocalTvColors.current.TextSecondary)
                    }
                    inner()
                }
            },
        )
    }
}

// ---------------------------------------------------------------------------------------------
// 对话框
// ---------------------------------------------------------------------------------------------

/**
 * TV 对话框：半透明遮罩 + 圆角面板；返回键关闭。
 * [initialFocus] 指向面板内应默认获得焦点的控件（通常是主按钮）。
 */
@Composable
fun TvDialog(
    title: String,
    onDismiss: () -> Unit,
    initialFocus: FocusRequester,
    modifier: Modifier = Modifier,
    width: Dp = 640.dp,
    actions: @Composable RowScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        LaunchedEffect(Unit) {
            delay(80)
            runCatching { initialFocus.requestFocus() }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(LocalTvColors.current.Scrim),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = modifier
                    .width(width)
                    .background(LocalTvColors.current.SurfaceHigh, RoundedCornerShape(28.dp))
                    .border(1.dp, LocalTvColors.current.Outline, RoundedCornerShape(28.dp))
                    .padding(36.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(title, style = TvType.Title, color = LocalTvColors.current.TextPrimary)
                content()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    content = actions,
                )
            }
        }
    }
}

/** 列表式对话框里的一行（图标 + 标题 + 副标题），用于「操作菜单」 */
@Composable
fun TvListRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    TvButton(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        kind = TvButtonKind.Ghost,
        shape = RoundedCornerShape(16.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        focusedScale = 1.03f,
    ) {
        if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(30.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = TvType.Heading, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = TvType.Caption,
                    color = LocalContentColor.current.copy(alpha = 0.65f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing?.invoke()
    }
}

// ---------------------------------------------------------------------------------------------
// Toast（替代 Material Snackbar，保证 TV 配色一致）
// ---------------------------------------------------------------------------------------------

class TvToastState {
    var message by mutableStateOf<String?>(null)
        private set
    private var token by mutableIntStateOf(0)

    suspend fun show(text: String) {
        token += 1
        val mine = token
        message = text
        delay(2800)
        if (token == mine) message = null
    }
}

@Composable
fun rememberTvToast(): TvToastState = remember { TvToastState() }

@Composable
fun TvToastHost(state: TvToastState, modifier: Modifier = Modifier) {
    val msg = state.message ?: return
    Box(
        modifier = modifier
            .padding(bottom = 48.dp)
            .background(LocalTvColors.current.SurfaceHigh, RoundedCornerShape(50))
            .border(1.dp, LocalTvColors.current.Outline, RoundedCornerShape(50))
            .padding(horizontal = 28.dp, vertical = 14.dp),
    ) {
        Text(msg, style = TvType.Label, color = LocalTvColors.current.TextPrimary)
    }
}


// ---------------------------------------------------------------- TV 网格纵向焦点修正

/**
 * 海报 / 卡片网格的焦点记录: 每个条目一个 [FocusRequester] + 当前焦点条目序号.
 * 配合 [tvGridItem] (挂在每个条目上) 与 [tvGridVerticalFocus] (挂在网格上) 使用.
 */
class TvGridFocus {
    internal val requesters = HashMap<Int, FocusRequester>()
    internal var focusedIndex = -1
    internal var moving = false
}

/** 网格条目: 登记焦点请求器并记录焦点所在序号 (修饰链结构恒定). */
@Composable
fun Modifier.tvGridItem(helper: TvGridFocus, index: Int): Modifier {
    val requester = remember(helper, index) { helper.requesters.getOrPut(index) { FocusRequester() } }
    return this
        .focusRequester(requester)
        .onFocusChanged { if (it.hasFocus) helper.focusedIndex = index }
}

/**
 * 纵向换行时保持列不变.
 *
 * 问题: LazyVerticalGrid 里下一行 / 上一行还没组合 (滚出可视区) 时, Compose 自带的方向键
 * 焦点搜索找不到同列条目, 焦点会落到下一行第一列. 这里在按键预处理阶段接管上 / 下键:
 * 目标 = 当前序号 ± 列数 (同列), 目标不在可视区先滚一行, 等它组合后再请求焦点.
 * 第一行按上 / 最后一行按下 放行默认行为. 左右键不受影响.
 */
@Composable
fun Modifier.tvGridVerticalFocus(
    state: androidx.compose.foundation.lazy.grid.LazyGridState,
    helper: TvGridFocus,
    itemCount: Int,
    spacing: Dp,
): Modifier {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val spacingPx = with(androidx.compose.ui.platform.LocalDensity.current) { spacing.toPx() }
    val count by androidx.compose.runtime.rememberUpdatedState(itemCount)
    return this.onPreviewKeyEvent { event ->
        val code = event.nativeKeyEvent.keyCode
        val down = code == android.view.KeyEvent.KEYCODE_DPAD_DOWN
        val up = code == android.view.KeyEvent.KEYCODE_DPAD_UP
        if (!down && !up) return@onPreviewKeyEvent false
        val from = helper.focusedIndex
        val total = count
        if (from < 0 || from >= total) return@onPreviewKeyEvent false
        val visible = state.layoutInfo.visibleItemsInfo
        val cols = (visible.maxOfOrNull { it.column } ?: return@onPreviewKeyEvent false) + 1
        if (cols <= 1) return@onPreviewKeyEvent false
        val row = from / cols
        val lastRow = (total - 1) / cols
        val target = if (down) {
            if (row >= lastRow) return@onPreviewKeyEvent false
            minOf(from + cols, total - 1)
        } else {
            if (row == 0) return@onPreviewKeyEvent false
            from - cols
        }
        // 抬键事件一并吞掉, 不再交给默认焦点搜索.
        if (event.type != androidx.compose.ui.input.key.KeyEventType.KeyDown) return@onPreviewKeyEvent true
        if (helper.moving) return@onPreviewKeyEvent true
        helper.moving = true
        scope.launch {
            try {
                val infos = state.layoutInfo.visibleItemsInfo
                if (infos.none { it.index == target }) {
                    val fromInfo = infos.firstOrNull { it.index == from }
                    if (fromInfo != null) {
                        val rowH = fromInfo.size.height + spacingPx
                        state.animateScrollBy(if (down) rowH else -rowH)
                    }
                    if (state.layoutInfo.visibleItemsInfo.none { it.index == target }) {
                        state.scrollToItem(target)
                    }
                }
                repeat(8) {
                    androidx.compose.runtime.withFrameNanos { }
                    // 本项目的 Compose 版本里 requestFocus() 返回 Unit: 条目未组合时会抛
                    // IllegalStateException, 没抛即视为请求成功.
                    val ok = try {
                        val r = helper.requesters[target]
                        if (r != null) { r.requestFocus(); true } else false
                    } catch (_: IllegalStateException) {
                        false
                    }
                    if (ok) return@launch
                }
            } finally {
                helper.moving = false
            }
        }
        true
    }
}
