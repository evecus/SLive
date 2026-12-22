package com.slive.ui.theme

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

/**
 * 主题模式：跟随系统 / 浅色 / 深色，复用 SettingsStore 持久化，三端共用同一份设置。
 * 手机 / 平板 / TV 三端共用同一份设置，切换即时生效。
 */
object ThemePrefs {
    const val MODE_SYSTEM = "SYSTEM"
    const val MODE_LIGHT = "LIGHT"
    const val MODE_DARK = "DARK"

    /** 复用 SettingsStore 的 DataStore，三端设置与主题读取共享同一份持久化数据。 */
    fun mode(context: Context) = com.slive.data.SettingsStore.themeMode(context)

    suspend fun setMode(context: Context, mode: String) =
        com.slive.data.SettingsStore.setThemeMode(context, mode)
}

/** 当前是否深色主题：页面里需要"亮底深字 / 黑底白字"二选一时读它（含 TV 端）。 */
val LocalSliveDarkTheme = compositionLocalOf { true }

/** 当前主题色（设置页可选），TV 端与播放控制层据此换色。 */
val LocalAccentColor = compositionLocalOf { AccentColor.CYAN }

/** 把青色系色值换算为当前主题色。 */
fun AccentColor.tint(color: Color): Color = Color(tintArgb(color.toArgb()))

/** 只替换带主题色倾向的角色；error、tertiary 与中性灰保持不变。 */
private fun ColorScheme.withAccent(accent: AccentColor): ColorScheme {
    if (accent == AccentColor.CYAN) return this
    fun t(c: Color) = accent.tint(c)
    return copy(
        primary = t(primary),
        onPrimary = t(onPrimary),
        primaryContainer = t(primaryContainer),
        onPrimaryContainer = t(onPrimaryContainer),
        inversePrimary = t(inversePrimary),
        surfaceTint = t(surfaceTint),
        secondary = t(secondary),
        onSecondary = t(onSecondary),
        secondaryContainer = t(secondaryContainer),
        onSecondaryContainer = t(onSecondaryContainer),
        background = t(background),
        onBackground = t(onBackground),
        surface = t(surface),
        onSurface = t(onSurface),
        surfaceVariant = t(surfaceVariant),
        surfaceContainerLowest = t(surfaceContainerLowest),
        surfaceContainerLow = t(surfaceContainerLow),
        surfaceContainer = t(surfaceContainer),
        surfaceContainerHigh = t(surfaceContainerHigh),
        surfaceContainerHighest = t(surfaceContainerHighest),
        outlineVariant = t(outlineVariant),
    )
}

/** 直播中 / 状态色（手机、平板界面共用） */
val LiveGreen = Color(0xFF2ECC71)
val HotOrange = Color(0xFFFF7043)

/** TV 端背景（保留静态别名，供关键处引用） */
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

/** 状态栏 / 导航栏图标明暗跟随主题：浅色用深色图标，深色用浅色图标。 */
@Composable
private fun ThemeSystemBarsEffect(darkTheme: Boolean) {
    val view = LocalView.current
    DisposableEffect(darkTheme) {
        val activity = findThemeActivity(view.context)
        if (activity != null) {
            val window = activity.window
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
            // enableEdgeToEdge 下系统栏透明、内容绘制到其下，这里只切换图标明暗，
            // 不设置实色背景，避免与沉浸式布局产生割裂。
        }
        onDispose { }
    }
}

private tailrec fun findThemeActivity(context: Context): android.app.Activity? = when (context) {
    is android.app.Activity -> context
    is android.content.ContextWrapper -> findThemeActivity(context.baseContext)
    else -> null
}

/**
 * 应用主题：读取持久化的主题模式（跟随系统 / 浅色 / 深色），三端统一。
 * 同时向子树暴露 [LocalSliveDarkTheme]（TV 端据此切换 TvColors），
 * 并为无 Scaffold 的界面兜底 LocalContentColor，避免深色下未指定颜色的文字变黑。
 */
@Composable
fun SliveTheme(
    darkTheme: Boolean? = null,
    forceDark: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val mode by ThemePrefs.mode(context).collectAsState(initial = ThemePrefs.MODE_SYSTEM)
    val accentName by com.slive.data.SettingsStore.accentColor(context)
        .collectAsState(initial = AccentColor.CYAN.name)
    val accent = AccentColor.fromName(accentName)
    val systemDark = isSystemInDarkTheme()
    val resolvedDark = when {
        darkTheme != null -> darkTheme
        forceDark -> true
        mode == ThemePrefs.MODE_LIGHT -> false
        mode == ThemePrefs.MODE_DARK -> true
        else -> systemDark
    }
    ThemeSystemBarsEffect(resolvedDark)
    val colorScheme = remember(resolvedDark, accent) {
        (if (resolvedDark) DarkColors else LightColors).withAccent(accent)
    }
    CompositionLocalProvider(
        LocalSliveDarkTheme provides resolvedDark,
        LocalAccentColor provides accent,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = SliveShapes,
            typography = SliveTypography,
        ) {
            CompositionLocalProvider(
                LocalContentColor provides MaterialTheme.colorScheme.onSurface,
            ) {
                content()
            }
        }
    }
}
