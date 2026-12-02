@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.silm.live.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

/**
 * TV 端设计令牌。
 *
 * 配色：深海军蓝底 + B 站蓝强调色；焦点态统一为「白色实底 + 深色文字 + 放大 + 蓝色辉光」
 * （卡片类则为「白色粗描边 + 放大 + 辉光」），保证 3 米外也能一眼看出焦点。
 */
object TvColors {
    val Bg = Color(0xFF0B0E14)
    val BgTop = Color(0xFF131A2A)
    val Surface = Color(0xFF171D2B)
    val SurfaceHigh = Color(0xFF222B3F)
    val Accent = Color(0xFF00A1D6)
    val AccentContainer = Color(0xFF0B4A63)
    val Live = Color(0xFF2ECC71)
    val Pink = Color(0xFFFF6B9D)
    val Warning = Color(0xFFFF7043)
    val Error = Color(0xFFFF6B6B)

    val TextPrimary = Color(0xFFF2F5FA)
    val TextSecondary = Color(0xFF9AA4B8)
    val Outline = Color(0x33FFFFFF)
    val Scrim = Color(0xB3000000)

    /** 焦点实底上的深色文字 */
    val OnFocus = Color(0xFF0B0E14)
    val Glow = Color(0x8000A1D6)
}

/** TV 文字层级（sp 已按 1080p 电视的观看距离放大） */
object TvType {
    val Display = TextStyle(fontSize = 36.sp, fontWeight = FontWeight.Bold, lineHeight = 44.sp)
    val Title = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.SemiBold, lineHeight = 36.sp)
    val Heading = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold, lineHeight = 30.sp)
    val Body = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Normal, lineHeight = 26.sp)
    val Label = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Medium, lineHeight = 24.sp)
    val Caption = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal, lineHeight = 21.sp)
}

/**
 * TV 界面整体缩放系数：dp 与 sp 同比缩放（1.0 = 原尺寸）。
 * 觉得偏大/偏小只需改这一个值，所有 TV 界面（含对话框、播放控制层）一起变化。
 */
const val TV_UI_SCALE = 0.75f

/** Compose for TV 的 MaterialTheme（Surface / Button 等 tv-material 组件依赖它） */
@Composable
fun TvTheme(content: @Composable () -> Unit) {
    val base = LocalDensity.current
    val scaled = remember(base) { Density(base.density * TV_UI_SCALE, base.fontScale) }
    CompositionLocalProvider(LocalDensity provides scaled) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = TvColors.Accent,
            onPrimary = Color.White,
            background = TvColors.Bg,
            onBackground = TvColors.TextPrimary,
            surface = TvColors.Surface,
            onSurface = TvColors.TextPrimary,
        ),
        content = content,
    )
    }
}

/** TV 页面底板：自上而下的深色渐变 + 左上角淡淡的品牌色光晕 */
@Composable
fun TvScreenBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(TvColors.BgTop, TvColors.Bg)))
            .background(
                Brush.radialGradient(
                    colors = listOf(TvColors.Accent.copy(alpha = 0.10f), Color.Transparent),
                    center = androidx.compose.ui.geometry.Offset(0f, 0f),
                    radius = 1400f,
                )
            ),
        content = content,
    )
}
