package com.slive.ui.theme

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

val Primary = Color(0xFF00BCD4)     // 青色（品牌色）
val PrimaryDark = Color(0xFF00ACC1)

/** 直播中 / 状态色（手机、平板界面共用） */
val LiveGreen = Color(0xFF2ECC71)
val HotOrange = Color(0xFFFF7043)

/** TV 端背景 */
val TvBackground = Color(0xFF0E1116)
val TvSurface = Color(0xFF1A1F26)

/**
 * 浅色：淡青灰底 + 纯白卡片。卡片统一使用 surfaceContainerLow（白），
 * 页面底色为 background，二者有轻微明度差，层次清晰又不刺眼。
 */
private val LightColors = lightColorScheme(
    primary = Color(0xFF0097A7),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD2F4F6),
    onPrimaryContainer = Color(0xFF00363D),
    secondary = Color(0xFF4F7272),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDFF2F2),
    onSecondaryContainer = Color(0xFF0F3330),
    tertiary = Color(0xFFE0457B),
    background = Color(0xFFF3F9F8),
    onBackground = Color(0xFF151B22),
    surface = Color(0xFFF3F9F8),
    onSurface = Color(0xFF151B22),
    surfaceVariant = Color(0xFFE2EFEE),
    onSurfaceVariant = Color(0xFF55626C),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFEDF4F3),
    surfaceContainerHigh = Color(0xFFE7F1F0),
    surfaceContainerHighest = Color(0xFFE1EFED),
    outline = Color(0xFF7D8A94),
    outlineVariant = Color(0xFFD4E3E1),
    error = Color(0xFFD93A3A),
)

/** 深色：近黑蓝底，卡片逐级提亮（不用纯黑，OLED 上也不会拖影） */
private val DarkColors = darkColorScheme(
    primary = Color(0xFF4CD9E5),
    onPrimary = Color(0xFF003A40),
    primaryContainer = Color(0xFF005156),
    onPrimaryContainer = Color(0xFFD2F4F6),
    secondary = Color(0xFFB2D3D2),
    onSecondary = Color(0xFF1C3C3B),
    secondaryContainer = Color(0xFF335251),
    onSecondaryContainer = Color(0xFFCDEFEE),
    tertiary = Color(0xFFFF8FB5),
    background = Color(0xFF0D1517),
    onBackground = Color(0xFFE5F0EF),
    surface = Color(0xFF0D1517),
    onSurface = Color(0xFFE5F0EF),
    surfaceVariant = Color(0xFF253336),
    onSurfaceVariant = Color(0xFFA9B3BF),
    surfaceContainerLowest = Color(0xFF091012),
    surfaceContainerLow = Color(0xFF141C1F),
    surfaceContainer = Color(0xFF182225),
    surfaceContainerHigh = Color(0xFF1F2A2E),
    surfaceContainerHighest = Color(0xFF273438),
    outline = Color(0xFF8A94A0),
    outlineVariant = Color(0xFF2A3C40),
    error = Color(0xFFFF6B6B),
)

/** 更圆润的形状：卡片 20dp，对话框 / 底部抽屉 28dp */
private val SliveShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** 标题层级加粗一档，信息层次更分明；正文保持默认可读字重 */
private val SliveTypography: Typography = Typography().let { base ->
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
fun SliveTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    forceDark: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme || forceDark) DarkColors else LightColors,
        shapes = SliveShapes,
        typography = SliveTypography,
        content = content
    )
}
