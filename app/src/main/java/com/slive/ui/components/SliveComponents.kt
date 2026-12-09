package com.slive.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.slive.ui.theme.LiveGreen

/** 手机 / 平板通用卡片底色：白（浅色）/ 逐级提亮（深色）+ 极淡描边 */
@Composable
fun sliveCardColors() = CardDefaults.cardColors(
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    contentColor = MaterialTheme.colorScheme.onSurface,
)

@Composable
fun sliveCardBorder(): BorderStroke =
    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

/** 不可点击的分组卡片（设置页各分区） */
@Composable
fun SliveCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = sliveCardColors(),
        border = sliveCardBorder(),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        content = content,
    )
}

/**
 * 可点击卡片（关注项 / 搜索结果）。
 * [onLongClick] 不为 null 时启用长按（如关注项的 置顶/删除 操作弹窗），
 * 此时改用普通 Card + combinedClickable 实现（Material3 Card 的 onClick 不支持长按）。
 */
@OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class
)
@Composable
fun SliveClickCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (onLongClick == null) {
        Card(
            onClick = onClick,
            modifier = modifier,
            shape = MaterialTheme.shapes.large,
            colors = sliveCardColors(),
            border = sliveCardBorder(),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp, pressedElevation = 2.dp),
            content = content,
        )
    } else {
        Card(
            modifier = modifier,
            shape = MaterialTheme.shapes.large,
            colors = sliveCardColors(),
            border = sliveCardBorder(),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp, pressedElevation = 2.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            ) {
                Column(content = content)
            }
        }
    }
}

/** 圆形头像：直播中带绿色光环（环与头像之间留 2dp 间隙） */
@Composable
fun LiveAvatar(
    model: Any?,
    isLive: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    /** 头像为空时显示昵称首字，避免出现无信息的空白圆 */
    fallbackText: String? = null,
) {
    Box(
        modifier = modifier
            .size(size)
            .then(
                if (isLive) Modifier.border(2.dp, LiveGreen, CircleShape) else Modifier
            )
            .padding(if (isLive) 3.dp else 0.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        val hasImage = when (model) {
            is String -> model.isNotBlank()
            null -> false
            else -> true
        }
        if (hasImage) {
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            val initial = fallbackText?.trim()?.take(1)?.uppercase().orEmpty().ifEmpty { "?" }
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    initial,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** 小胶囊标签；[dot] 不为空时前面带一个状态圆点 */
@Composable
fun SlivePill(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    background: Color = MaterialTheme.colorScheme.surfaceContainer,
    dot: Color? = null,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot != null) {
            Box(Modifier.size(6.dp).background(dot, CircleShape))
            Spacer(Modifier.width(4.dp))
        }
        Text(text, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1)
    }
}

/** 直播中 / 未开播 状态标签 */
@Composable
fun LiveStatusPill(isLive: Boolean, modifier: Modifier = Modifier) {
    if (isLive) {
        SlivePill("直播中", modifier, color = LiveGreen, background = LiveGreen.copy(alpha = 0.14f), dot = LiveGreen)
    } else {
        SlivePill("未开播", modifier)
    }
}

/** 页面居中提示 */
@Composable
fun CenterHint(text: String, modifier: Modifier = Modifier, isError: Boolean = false) {
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
            modifier = Modifier.padding(32.dp),
        )
    }
}
