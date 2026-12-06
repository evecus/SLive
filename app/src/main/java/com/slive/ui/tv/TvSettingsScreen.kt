@file:OptIn(ExperimentalTvMaterial3Api::class, ExperimentalLayoutApi::class)

package com.slive.ui.tv

import com.slive.ui.tv.LocalTvColors

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Text
import com.slive.core.SiteManager
import com.slive.data.FollowStore
import com.slive.data.SettingsStore
import com.slive.ui.DisplayMode
import com.slive.ui.follow.FollowViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class SettingsCategory(val title: String, val icon: ImageVector)

private val CATEGORIES = listOf(
    SettingsCategory("显示", Icons.Filled.Tv),
    SettingsCategory("播放", Icons.Filled.PlayArrow),
    SettingsCategory("弹幕", Icons.Filled.ChatBubble),
    SettingsCategory("关注", Icons.Filled.Favorite),
    SettingsCategory("账号与链接", Icons.Filled.AccountCircle),
    SettingsCategory("关于", Icons.Filled.Info),
)

/**
 * TV 设置页：左侧分类（聚焦即切换右侧内容）+ 右侧设置项面板。
 * 每个设置项是一个面板：标题 / 说明 / 一排单选胶囊，遥控器左右移动、确认选择。
 */
@Composable
fun TvSettingsScreen(
    onBack: () -> Unit,
    onOpenSync: () -> Unit,
    onOpenAccount: () -> Unit,
    onOpenRoom: (platform: String, roomId: String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val toast = rememberTvToast()
    var category by remember { mutableIntStateOf(0) }
    val railFocus = remember { List(CATEGORIES.size + 1) { FocusRequester() } } // 最后一项 = 返回

    LaunchedEffect(Unit) {
        delay(120)
        runCatching { railFocus[0].requestFocus() }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val json = FollowStore.exportJson(context)
                    context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                    toast.show("关注数据已导出")
                } catch (e: Exception) {
                    toast.show("导出失败：${e.message}")
                }
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val json = context.contentResolver.openInputStream(uri)?.use {
                        it.readBytes().toString(Charsets.UTF_8)
                    } ?: ""
                    FollowStore.importJson(context, json, replace = false)
                    toast.show("关注数据已导入（合并）")
                } catch (e: Exception) {
                    toast.show("导入失败：${e.message}")
                }
            }
        }
    }

    TvScreenBackground {
        Row(modifier = Modifier.fillMaxSize()) {
            // ---------------- 左侧分类 ----------------
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(320.dp)
                    .background(Color.Black.copy(alpha = 0.22f))
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, bottom = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(width = 6.dp, height = 34.dp)
                            .background(LocalTvColors.current.Accent, RoundedCornerShape(3.dp))
                    )
                    Spacer(Modifier.width(14.dp))
                    Text("设置", style = TvType.Display, color = LocalTvColors.current.TextPrimary)
                }
                CATEGORIES.forEachIndexed { index, item ->
                    TvButton(
                        onClick = { category = index },
                        selected = category == index,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                        focusedScale = 1.04f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(railFocus[index])
                            .focusProperties {
                                if (index > 0) up = railFocus[index - 1]
                                down = railFocus[index + 1]
                            }
                            .onFocusChanged { if (it.hasFocus) category = index },
                    ) {
                        Icon(item.icon, contentDescription = null, modifier = Modifier.size(26.dp))
                        Text(item.title, style = TvType.Heading, maxLines = 1)
                    }
                }
                Spacer(Modifier.weight(1f))
                TvButton(
                    onClick = onBack,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                    focusedScale = 1.04f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(railFocus[CATEGORIES.size])
                        .focusProperties { up = railFocus[CATEGORIES.size - 1] },
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        modifier = Modifier.size(26.dp),
                    )
                    Text("返回首页", style = TvType.Heading, maxLines = 1)
                }
            }

            // ---------------- 右侧内容 ----------------
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 44.dp, vertical = 28.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                Text(CATEGORIES[category].title, style = TvType.Title, color = LocalTvColors.current.TextPrimary)
                when (category) {
                    0 -> DisplayPage()
                    1 -> PlaybackPage()
                    2 -> DanmakuPage()
                    3 -> FollowPage(
                        onOpenSync = onOpenSync,
                        onExport = {
                            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.CHINA).format(Date())
                            runCatching { exportLauncher.launch("slive_follows_$ts.json") }
                                .onFailure { scope.launch { toast.show("当前设备没有可用的文件选择器") } }
                        },
                        onImport = {
                            runCatching { importLauncher.launch(arrayOf("application/json", "text/*", "*/*")) }
                                .onFailure { scope.launch { toast.show("当前设备没有可用的文件选择器") } }
                        },
                    )
                    4 -> AccountPage(onOpenAccount = onOpenAccount, onOpenRoom = onOpenRoom, toast = toast)
                    else -> AboutPage()
                }
                Spacer(Modifier.height(24.dp))
            }
        }
        TvToastHost(toast, Modifier.align(Alignment.BottomCenter))
    }
}

// ---------------------------------------------------------------------------------------------
// 通用：设置项面板 + 单选胶囊组
// ---------------------------------------------------------------------------------------------

@Composable
private fun SettingPanel(
    title: String,
    description: String? = null,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    TvPanel {
        Text(title, style = TvType.Heading, color = LocalTvColors.current.TextPrimary)
        if (description != null) {
            Spacer(Modifier.height(4.dp))
            Text(description, style = TvType.Caption, color = LocalTvColors.current.TextSecondary)
        }
        Spacer(Modifier.height(16.dp))
        content()
    }
}

@Composable
private fun <T> OptionChips(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        options.forEach { (value, label) ->
            TvChip(label = label, selected = value == selected, onClick = { onSelect(value) })
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 各分类页
// ---------------------------------------------------------------------------------------------

@Composable
private fun DisplayPage() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val displayModeName by SettingsStore.displayMode(context).collectAsState(initial = "AUTO")
    val themeMode by com.slive.ui.theme.ThemePrefs.mode(context)
        .collectAsState(initial = com.slive.ui.theme.ThemePrefs.MODE_SYSTEM)
    val platformOrder by SettingsStore.platformOrder(context)
        .collectAsState(initial = SettingsStore.defaultPlatformOrder())

    SettingPanel(
        "显示模式",
        "自动：TV 设备显示电视界面，大屏（≥600dp）显示平板界面，其余显示手机界面",
    ) {
        OptionChips(
            options = DisplayMode.entries.map {
                it.name to when (it) {
                    DisplayMode.AUTO -> "自动"
                    DisplayMode.PHONE -> "手机"
                    DisplayMode.TABLET -> "平板"
                    DisplayMode.TV -> "电视"
                }
            },
            selected = displayModeName,
            onSelect = { scope.launch { SettingsStore.setDisplayMode(context, it) } },
        )
    }

    SettingPanel(
        "主题模式",
        "选择界面配色，手机 / 平板 / 电视三端同步生效",
    ) {
        OptionChips(
            options = listOf(
                com.slive.ui.theme.ThemePrefs.MODE_SYSTEM to "跟随系统",
                com.slive.ui.theme.ThemePrefs.MODE_LIGHT to "浅色",
                com.slive.ui.theme.ThemePrefs.MODE_DARK to "深色",
            ),
            selected = themeMode,
            onSelect = { scope.launch { com.slive.ui.theme.ThemePrefs.setMode(context, it) } },
        )
    }

    SettingPanel(
        "直播平台排序",
        "调整平台次序，搜索页的平台标签与关注页的平台分类都会按此顺序显示",
    ) {
        val ordered = SettingsStore.sitesInOrder(platformOrder)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ordered.forEachIndexed { index, site ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(LocalTvColors.current.Surface, RoundedCornerShape(14.dp))
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${index + 1}",
                        style = TvType.Heading,
                        color = LocalTvColors.current.Accent,
                        modifier = Modifier.width(48.dp),
                    )
                    Text(
                        site.name.removeSuffix("直播"),
                        style = TvType.Heading,
                        color = LocalTvColors.current.TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    TvIconButton(
                        icon = Icons.Filled.KeyboardArrowUp,
                        contentDescription = "上移",
                        enabled = index > 0,
                        size = 48.dp,
                        onClick = {
                            val ids = ordered.map { it.id }.toMutableList()
                            ids.add(index - 1, ids.removeAt(index))
                            scope.launch { SettingsStore.setPlatformOrder(context, ids) }
                        },
                    )
                    Spacer(Modifier.width(8.dp))
                    TvIconButton(
                        icon = Icons.Filled.KeyboardArrowDown,
                        contentDescription = "下移",
                        enabled = index < ordered.lastIndex,
                        size = 48.dp,
                        onClick = {
                            val ids = ordered.map { it.id }.toMutableList()
                            ids.add(index + 1, ids.removeAt(index))
                            scope.launch { SettingsStore.setPlatformOrder(context, ids) }
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        TvTextButton(
            label = "恢复默认顺序",
            onClick = { scope.launch { SettingsStore.resetPlatformOrder(context) } },
        )
    }
}

@Composable
private fun PlaybackPage() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hwDecode by SettingsStore.hwDecode(context).collectAsState(initial = true)
    val defaultQuality by SettingsStore.defaultQuality(context).collectAsState(initial = 0)

    SettingPanel(
        "默认清晰度",
        "进入直播间时默认选择的画质档位（按该平台全部可选画质从高到低的比例取位置，档位不足时自动取最接近的一档）",
    ) {
        OptionChips(
            options = listOf("最高", "较高", "中等", "较低", "最低").mapIndexed { i, s -> i to s },
            selected = defaultQuality,
            onSelect = { scope.launch { SettingsStore.setDefaultQuality(context, it) } },
        )
    }
    SettingPanel(
        "播放解码",
        "硬解：MediaCodec 硬件解码，省电流畅，个别设备可能花屏或黑屏；软解：兼容性最好但更耗电。切换后重新进入直播间生效",
    ) {
        OptionChips(
            options = listOf(true to "硬件解码", false to "软件解码"),
            selected = hwDecode,
            onSelect = { scope.launch { SettingsStore.setHwDecode(context, it) } },
        )
    }
}

@Composable
private fun DanmakuPage() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val textSp by SettingsStore.danmakuTextSp(context).collectAsState(initial = 16)
    val area by SettingsStore.danmakuArea(context).collectAsState(initial = 25)

    SettingPanel("弹幕大小", "弹幕字号") {
        OptionChips(
            options = listOf(12 to "小", 16 to "标准", 20 to "大", 24 to "特大", 28 to "超大"),
            selected = textSp,
            onSelect = { scope.launch { SettingsStore.setDanmakuTextSp(context, it) } },
        )
    }
    SettingPanel("弹幕屏占比", "弹幕从屏幕顶部开始，占屏幕高度的百分比") {
        OptionChips(
            options = listOf(10, 25, 50, 75, 100).map { it to "$it%" },
            selected = area,
            onSelect = { scope.launch { SettingsStore.setDanmakuArea(context, it) } },
        )
    }
}

@Composable
private fun FollowPage(
    onOpenSync: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val autoRefresh by SettingsStore.followAutoRefresh(context).collectAsState(initial = true)
    val minutes by SettingsStore.followRefreshMinutes(context).collectAsState(initial = 15)

    SettingPanel(
        "关注页自动刷新",
        "开启后进入关注页会自动请求开播状态；关闭则需手动点「刷新」",
    ) {
        OptionChips(
            options = listOf(true to "开启", false to "关闭"),
            selected = autoRefresh,
            onSelect = { scope.launch { SettingsStore.setFollowAutoRefresh(context, it) } },
        )
        if (autoRefresh) {
            Spacer(Modifier.height(20.dp))
            Text("刷新间隔", style = TvType.Label, color = LocalTvColors.current.TextPrimary)
            Text("在关注页停留期间，按间隔定时刷新开播状态", style = TvType.Caption, color = LocalTvColors.current.TextSecondary)
            Spacer(Modifier.height(12.dp))
            OptionChips(
                options = listOf(0 to "关闭", 5 to "5分钟", 10 to "10分钟", 15 to "15分钟", 30 to "30分钟"),
                selected = minutes,
                onSelect = { scope.launch { SettingsStore.setFollowRefreshMinutes(context, it) } },
            )
        }
    }

    TvPanel {
        TvListRow(
            title = "远程关注同步",
            subtitle = "扫描局域网设备，用本机关注列表覆盖其他设备",
            icon = Icons.Filled.Devices,
            onClick = onOpenSync,
            trailing = {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
            },
        )
    }

    SettingPanel("数据备份", "通过 JSON 文件备份 / 恢复关注列表，可在多设备间迁移") {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            TvTextButton("导出关注数据", onClick = onExport, kind = TvButtonKind.Primary)
            TvTextButton("导入关注数据", onClick = onImport)
        }
    }
}

@Composable
private fun AccountPage(
    onOpenAccount: () -> Unit,
    onOpenRoom: (String, String) -> Unit,
    toast: TvToastState,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val douyinCookie by SettingsStore.douyinCookie(context).collectAsState(initial = "")
    val kuaishouCookie by SettingsStore.kuaishouCookie(context).collectAsState(initial = "")
    var linkText by remember { mutableStateOf("") }
    var parsing by remember { mutableStateOf(false) }

    SettingPanel(
        "账号管理",
        "抖音搜索需要登录态，快手配置 Cookie 可降低搜索风控概率",
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("抖音直播" to douyinCookie, "快手直播" to kuaishouCookie).forEach { (label, cookie) ->
                TvListRow(
                    title = label,
                    subtitle = if (cookie.isBlank()) "未配置" else "已自定义（${cookie.length} 字符）",
                    onClick = onOpenAccount,
                    trailing = {
                        Text("配置", style = TvType.Label, color = LocalContentColor.current.copy(alpha = 0.8f))
                    },
                )
            }
        }
    }

    SettingPanel(
        "链接解析",
        "粘贴直播间分享链接（支持 B站 / 斗鱼 / 虎牙 / 抖音 / 快手 / 小红书，含各平台分享短链）",
    ) {
        val parse = {
            if (linkText.isNotBlank() && !parsing) {
                parsing = true
                scope.launch {
                    try {
                        val parsed = SiteManager.parseUrl(linkText.trim())
                        if (parsed != null) {
                            val (site, roomId) = parsed
                            linkText = ""
                            onOpenRoom(site.id, roomId)
                        } else {
                            toast.show("无法识别链接，请检查内容")
                        }
                    } catch (e: Exception) {
                        toast.show("解析失败：${e.message}")
                    } finally {
                        parsing = false
                    }
                }
            }
            Unit
        }
        TvTextField(
            value = linkText,
            onValueChange = { linkText = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = "https://live.bilibili.com/xxxxx",
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { parse() }),
        )
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            TvButton(
                onClick = parse,
                enabled = linkText.isNotBlank() && !parsing,
                kind = TvButtonKind.Primary,
            ) {
                if (parsing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = Color.White,
                    )
                } else {
                    Text("解析并打开", style = TvType.Label)
                }
            }
            TvTextButton("粘贴剪贴板", onClick = {
                val clip = context.getSystemService(android.content.ClipboardManager::class.java)
                val text = clip?.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
                if (text.isNotEmpty()) linkText = text
            })
        }
    }
}

@Composable
private fun AboutPage() {
    TvPanel {
        Text("SLive 1.1.4", style = TvType.Heading, color = LocalTvColors.current.TextPrimary)
        Spacer(Modifier.height(10.dp))
        Text(
            "Jetpack Compose 多端直播客户端（手机 / 平板 / 电视），支持哔哩哔哩 / 斗鱼 / 虎牙 / 抖音 / 快手 / 小红书直播观看与弹幕。\n\n" +
                "核心接口逻辑参考开源项目 dart_simple_live，仅供学习交流使用。",
            style = TvType.Body,
            color = LocalTvColors.current.TextSecondary,
        )
    }
}
