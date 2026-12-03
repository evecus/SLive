package com.silm.live.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

val Primary = Color(0xFF00A1D6)     // B 站蓝（品牌色）
val PrimaryDark = Color(0xFF0087B3)

/** 直播中 / 状态色（手机、平板界面共用） */
val LiveGreen = Color(0xFF2ECC71)
val HotOrange = Color(0xFFFF7043)

/** TV 端背景 */
val TvBackground = Color(0xFF0E1116)
val TvSurface = Color(0xFF1A1F26)

/**
 * 浅色：冷灰蓝底 + 纯白卡片。卡片统一使用 surfaceContainerLow（白），
 * 页面底色为 background，二者有轻微明度差，层次清晰又不刺眼。
 */
private val LightColors = lightColorScheme(
    primary = Color(0xFF0089B8),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD3F0FB),
    onPrimaryContainer = Color(0xFF00384B),
    secondary = Color(0xFF4F6872),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0EEF3),
    onSecondaryContainer = Color(0xFF0F2A33),
    tertiary = Color(0xFFE0457B),
    background = Color(0xFFF4F7FA),
    onBackground = Color(0xFF151B22),
    surface = Color(0xFFF4F7FA),
    onSurface = Color(0xFF151B22),
    surfaceVariant = Color(0xFFE3EAF0),
    onSurfaceVariant = Color(0xFF55626C),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFEDF2F6),
    surfaceContainerHigh = Color(0xFFE7EDF2),
    surfaceContainerHighest = Color(0xFFE1E8EE),
    outline = Color(0xFF7D8A94),
    outlineVariant = Color(0xFFD5DDE4),
    error = Color(0xFFD93A3A),
)

/** 深色：近黑蓝底，卡片逐级提亮（不用纯黑，OLED 上也不会拖影） */
private val DarkColors = darkColorScheme(
    primary = Color(0xFF4CC3EE),
    onPrimary = Color(0xFF00344A),
    primaryContainer = Color(0xFF004A61),
    onPrimaryContainer = Color(0xFFD3F0FB),
    secondary = Color(0xFFB2CBD5),
    onSecondary = Color(0xFF1C343C),
    secondaryContainer = Color(0xFF334B54),
    onSecondaryContainer = Color(0xFFCDE7F2),
    tertiary = Color(0xFFFF8FB5),
    background = Color(0xFF0E1218),
    onBackground = Color(0xFFE6EAF0),
    surface = Color(0xFF0E1218),
    onSurface = Color(0xFFE6EAF0),
    surfaceVariant = Color(0xFF262E39),
    onSurfaceVariant = Color(0xFFA9B3BF),
    surfaceContainerLowest = Color(0xFF0A0D12),
    surfaceContainerLow = Color(0xFF151A22),
    surfaceContainer = Color(0xFF1A2029),
    surfaceContainerHigh = Color(0xFF212833),
    surfaceContainerHighest = Color(0xFF2A3240),
    outline = Color(0xFF8A94A0),
    outlineVariant = Color(0xFF2E3744),
    error = Color(0xFFFF6B6B),
)

/** 更圆润的形状：卡片 20dp，对话框 / 底部抽屉 28dp */
private val SilmShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** 标题层级加粗一档，信息层次更分明；正文保持默认可读字重 */
private val SilmTypography: Typography = Typography().let { base ->
    base.copy(
        headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold),
        headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold),
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        titleSmall = base.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

@Composable
fun SilmTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    forceDark: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme || forceDark) DarkColors else LightColors,
        shapes = SilmShapes,
        typography = SilmTypography,
        content = content
    )
}
