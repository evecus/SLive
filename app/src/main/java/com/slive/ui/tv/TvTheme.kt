@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.slive.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme
import androidx.tv.material3.lightColorScheme
import com.slive.ui.theme.AccentColor
import com.slive.ui.theme.LocalAccentColor
import com.slive.ui.theme.LocalSliveDarkTheme
import com.slive.ui.theme.tint

/**
 * TV 端设计令牌（一套深色、一套浅色，随 App 主题切换）。
 *
 * 配色：青黑底 + 青色强调色；焦点态统一为「实底 + 反色文字 + 放大 + 青色辉光」
 * （卡片类则为「描边 + 放大 + 辉光」），保证 3 米外也能一眼看出焦点。
 * 浅色主题下焦点实底改为深色（否则白底焦点在浅底上消失），文字改白色。
 */
data class TvPalette(
    val Bg: Color,
    val BgTop: Color,
    val Surface: Color,
    val SurfaceHigh: Color,
    val Accent: Color,
    val AccentContainer: Color,
    val Live: Color,
    val Pink: Color,
    val Warning: Color,
    val Error: Color,
    val TextPrimary: Color,
    val TextSecondary: Color,
    val Outline: Color,
    val Scrim: Color,
    /** 焦点实底（按钮）：深色主题白底，浅色主题深底。 */
    val FocusContainer: Color,
    /** 焦点实底上的文字：与 FocusContainer 反色。 */
    val OnFocus: Color,
    /** 焦点外描边（卡片）：深色主题白，浅色主题深。 */
    val FocusBorder: Color,
    val Glow: Color,
)

/** 深色调色板（对外可见：叠在视频上的播放控制层需固定使用它，不随 App 主题切换）。 */
val TvPaletteDark = TvPalette(
    Bg = Color(0xFF0B0E14),
    BgTop = Color(0xFF0F1F26),
    Surface = Color(0xFF171D2B),
    SurfaceHigh = Color(0xFF222B3F),
    Accent = Color(0xFF00BCD4),
    AccentContainer = Color(0xFF0B5A62),
    Live = Color(0xFF2ECC71),
    Pink = Color(0xFFFF6B9D),
    Warning = Color(0xFFFF7043),
    Error = Color(0xFFFF6B6B),
    TextPrimary = Color(0xFFF2F5FA),
    TextSecondary = Color(0xFF9AA4B8),
    Outline = Color(0x33FFFFFF),
    Scrim = Color(0xB3000000),
    FocusContainer = Color.White,
    OnFocus = Color(0xFF0B0E14),
    FocusBorder = Color.White,
    Glow = Color(0x8000BCD4),
)

private val TvPaletteLight = TvPalette(
    Bg = Color(0xFFEEF4F5),
    BgTop = Color(0xFFDCEDEF),
    Surface = Color(0xFFFFFFFF),
    SurfaceHigh = Color(0xFFE4EFF1),
    Accent = Color(0xFF00838F),
    AccentContainer = Color(0xFFC8E9ED),
    Live = Color(0xFF1E9E56),
    Pink = Color(0xFFD81B60),
    Warning = Color(0xFFC6531F),
    Error = Color(0xFFC62828),
    TextPrimary = Color(0xFF15202A),
    TextSecondary = Color(0xFF566A72),
    Outline = Color(0x3315202A),
    Scrim = Color(0xB3000000),
    FocusContainer = Color(0xFF006064),
    OnFocus = Color.White,
    FocusBorder = Color(0xFF006064),
    Glow = Color(0x6600838F),
)

/** 按主题色换色；直播绿、警示色、中性底色保持不变。 */
fun TvPalette.withAccent(accent: AccentColor): TvPalette {
    if (accent == AccentColor.CYAN) return this
    fun t(c: Color) = accent.tint(c)
    return copy(
        Bg = t(Bg),
        BgTop = t(BgTop),
        SurfaceHigh = t(SurfaceHigh),
        Accent = t(Accent),
        AccentContainer = t(AccentContainer),
        FocusContainer = t(FocusContainer),
        FocusBorder = t(FocusBorder),
        Glow = t(Glow),
    )
}

/** 当前 TV 配色令牌，随 App 主题（[LocalSliveDarkTheme]）切换。 */
val LocalTvColors = compositionLocalOf { TvPaletteDark }

/** 静态深色别名（不含随主题色变化的项，那些请读 [LocalTvColors]）：仅供需要"恒深色"的 TV 组件（如叠在视频上的播放控制）引用。 */
object TvColors {
    val Bg = TvPaletteDark.Bg
    val BgTop = TvPaletteDark.BgTop
    val Surface = TvPaletteDark.Surface
    val SurfaceHigh = TvPaletteDark.SurfaceHigh
    val Live = TvPaletteDark.Live
    val Pink = TvPaletteDark.Pink
    val Warning = TvPaletteDark.Warning
    val Error = TvPaletteDark.Error
    val TextPrimary = TvPaletteDark.TextPrimary
    val TextSecondary = TvPaletteDark.TextSecondary
    val Outline = TvPaletteDark.Outline
    val Scrim = TvPaletteDark.Scrim
    val OnFocus = TvPaletteDark.OnFocus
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

/** Compose for TV 的 MaterialTheme（Surface / Button 等 tv-material 组件依赖它）。 */
@Composable
fun TvTheme(content: @Composable () -> Unit) {
    val base = LocalDensity.current
    val scaled = remember(base) { Density(base.density * TV_UI_SCALE, base.fontScale) }
    val dark = LocalSliveDarkTheme.current
    val accent = LocalAccentColor.current
    val palette = remember(dark, accent) {
        (if (dark) TvPaletteDark else TvPaletteLight).withAccent(accent)
    }
    val scheme = if (dark) {
        darkColorScheme(
            primary = palette.Accent,
            onPrimary = palette.OnFocus,
            background = palette.Bg,
            onBackground = palette.TextPrimary,
            surface = palette.Surface,
            onSurface = palette.TextPrimary,
        )
    } else {
        lightColorScheme(
            primary = palette.Accent,
            onPrimary = Color.White,
            background = palette.Bg,
            onBackground = palette.TextPrimary,
            surface = palette.Surface,
            onSurface = palette.TextPrimary,
        )
    }
    CompositionLocalProvider(
        LocalDensity provides scaled,
        LocalTvColors provides palette,
    ) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

/** TV 页面底板：主题渐变 + 左上角淡淡的强调色光晕。 */
@Composable
fun TvScreenBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val c = LocalTvColors.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(c.BgTop, c.Bg)))
            .background(
                Brush.radialGradient(
                    colors = listOf(c.Accent.copy(alpha = 0.10f), Color.Transparent),
                    center = Offset(0f, 0f),
                    radius = 1400f,
                )
            ),
        content = content,
    )
}
