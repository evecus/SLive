package com.slive.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.slive.data.FollowStore
import com.slive.data.SettingsStore
import com.slive.ui.AppLayout
import com.slive.ui.DisplayMode
import com.slive.ui.PhonePlayOrientation
import com.slive.ui.follow.FollowViewModel
import com.slive.ui.components.SliveCard
import com.slive.ui.focusClickable
import com.slive.ui.theme.AccentColor
import com.slive.ui.theme.tint
import com.slive.ui.tvFocusHighlight
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    layout: AppLayout,
    onBack: () -> Unit,
    onOpenSync: () -> Unit,
    onOpenAccount: () -> Unit = {},
    followViewModel: FollowViewModel = viewModel(factory = FollowViewModel.Factory(LocalContext.current)),
) {
    val isTv = layout == AppLayout.TV
    // TV 端整体放大：卡片标题 / 说明文字 / chips 与按钮
    val titleStyle = if (isTv) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium
    val bodyStyle = if (isTv) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodySmall
    val chipStyle = if (isTv) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium
    val buttonStyle = if (isTv) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val displayModeName by SettingsStore.displayMode(context).collectAsState(initial = "AUTO")
    val themeMode by com.slive.ui.theme.ThemePrefs.mode(context)
        .collectAsState(initial = com.slive.ui.theme.ThemePrefs.MODE_SYSTEM)
    val disabledPlatforms by SettingsStore.disabledPlatforms(context)
        .collectAsState(initial = emptySet())
    val accentName by SettingsStore.accentColor(context)
        .collectAsState(initial = AccentColor.CYAN.name)
    val phoneOrientationName by SettingsStore.phoneOrientation(context)
        .collectAsState(initial = PhonePlayOrientation.AUTO.name)
    val decodeMode by SettingsStore.decodeMode(context).collectAsState(initial = SettingsStore.DECODE_HW)
    val defaultQuality by SettingsStore.defaultQuality(context).collectAsState(initial = 0)
    val followAutoRefresh by SettingsStore.followAutoRefresh(context).collectAsState(initial = true)
    val followRefreshMinutes by SettingsStore.followRefreshMinutes(context).collectAsState(initial = 15)
    val danmakuTextSp by SettingsStore.danmakuTextSp(context).collectAsState(initial = 16)
    val danmakuArea by SettingsStore.danmakuArea(context).collectAsState(initial = 25)
    val platformOrder by SettingsStore.platformOrder(context)
        .collectAsState(initial = SettingsStore.defaultPlatformOrder())
    val douyinCookie by SettingsStore.douyinCookie(context).collectAsState(initial = "")
    val kuaishouCookie by SettingsStore.kuaishouCookie(context).collectAsState(initial = "")

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val json = FollowStore.exportJson(context)
                    context.contentResolver.openOutputStream(uri)?.use {
                        it.write(json.toByteArray(Charsets.UTF_8))
                    }
                    snackbar.showSnackbar("关注数据已导出")
                } catch (e: Exception) {
                    snackbar.showSnackbar("导出失败：${e.message}")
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
                    snackbar.showSnackbar("关注数据已导入（合并）")
                } catch (e: Exception) {
                    snackbar.showSnackbar("导入失败：${e.message}")
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            // ---------- 紧凑头部（返回 + 标题） ----------
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.tvFocusHighlight(isTv, cornerRadius = 20.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                }
                Text(
                    "设置",
                    style = if (isTv) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }

            // ---------- 显示模式 ----------
            SliveCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("显示模式", style = titleStyle)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DisplayMode.entries.forEach { mode ->
                            val label = when (mode) {
                                DisplayMode.AUTO -> "自动"
                                DisplayMode.PHONE -> "手机"
                                DisplayMode.TABLET -> "平板"
                                DisplayMode.TV -> "电视"
                            }
                            FilterChip(
                                selected = displayModeName == mode.name,
                                onClick = {
                                    scope.launch { SettingsStore.setDisplayMode(context, mode.name) }
                                },
                                label = { Text(label, style = chipStyle) },
                                modifier = Modifier.tvFocusHighlight(isTv, cornerRadius = 8.dp)
                            )
                        }
                    }
                }
            }

            // ---------- 主题模式 ----------
            SliveCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("主题模式", style = titleStyle)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val themeOptions = listOf(
                            com.slive.ui.theme.ThemePrefs.MODE_SYSTEM to "跟随系统",
                            com.slive.ui.theme.ThemePrefs.MODE_LIGHT to "浅色",
                            com.slive.ui.theme.ThemePrefs.MODE_DARK to "深色",
                        )
                        themeOptions.forEach { (value, label) ->
                            FilterChip(
                                selected = themeMode == value,
                                onClick = {
                                    scope.launch {
                                        com.slive.ui.theme.ThemePrefs.setMode(context, value)
                                    }
                                },
                                label = { Text(label, style = chipStyle) },
                                modifier = Modifier.tvFocusHighlight(isTv, cornerRadius = 8.dp)
                            )
                        }
                    }
                }
            }

            // ---------- 主题色 ----------
            SliveCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("主题色", style = titleStyle)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AccentColor.entries.forEach { accent ->
                            FilterChip(
                                selected = accentName == accent.name,
                                onClick = {
                                    scope.launch { SettingsStore.setAccentColor(context, accent.name) }
                                },
                                label = { Text(accent.label, style = chipStyle) },
                                leadingIcon = {
                                    Box(
                                        Modifier
                                            .size(14.dp)
                                            .background(accent.tint(Color(0xFF00ACC1)), CircleShape)
                                    )
                                },
                                modifier = Modifier.tvFocusHighlight(isTv, cornerRadius = 8.dp)
                            )
                        }
                    }
                }
            }

            // ---------- 直播平台排序 ----------
            SliveCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("直播平台排序", style = titleStyle)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "关闭开关即停用，关注、搜索、分类页不再显示该平台标签",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    val orderedSites = SettingsStore.sitesInOrder(platformOrder)
                    orderedSites.forEachIndexed { index, site ->
                        val enabled = site.id !in disabledPlatforms
                        // 最后一个启用的平台不允许停用
                        val canToggle = !enabled || orderedSites.count { it.id !in disabledPlatforms } > 1
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${index + 1}",
                                style = chipStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(if (isTv) 36.dp else 28.dp)
                            )
                            Text(
                                site.name.removeSuffix("直播"),
                                style = if (isTv) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                                color = if (enabled) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.outline,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = enabled,
                                enabled = canToggle,
                                onCheckedChange = {
                                    scope.launch { SettingsStore.setPlatformEnabled(context, site.id, it) }
                                },
                                modifier = Modifier
                                    .padding(end = 8.dp)
                                    .tvFocusHighlight(isTv, cornerRadius = 20.dp)
                            )
                            IconButton(
                                enabled = index > 0,
                                onClick = {
                                    val ids = orderedSites.map { it.id }.toMutableList()
                                    ids.add(index - 1, ids.removeAt(index))
                                    scope.launch { SettingsStore.setPlatformOrder(context, ids) }
                                },
                                modifier = Modifier.tvFocusHighlight(isTv, cornerRadius = 20.dp)
                            ) {
                                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "上移")
                            }
                            IconButton(
                                enabled = index < orderedSites.lastIndex,
                                onClick = {
                                    val ids = orderedSites.map { it.id }.toMutableList()
                                    ids.add(index + 1, ids.removeAt(index))
                                    scope.launch { SettingsStore.setPlatformOrder(context, ids) }
                                },
                                modifier = Modifier.tvFocusHighlight(isTv, cornerRadius = 20.dp)
                            ) {
                                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "下移")
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = { scope.launch { SettingsStore.resetPlatformOrder(context) } },
                        modifier = Modifier.tvFocusHighlight(isTv, cornerRadius = 20.dp)
                    ) {
                        Text("恢复默认顺序", style = buttonStyle)
                    }
                }
            }

            // ---------- 关注列表自动刷新 ----------
            SliveCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("关注页自动刷新", style = titleStyle)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = followAutoRefresh,
                            onClick = { scope.launch { SettingsStore.setFollowAutoRefresh(context, true) } },
                            label = { Text("开启", style = chipStyle) },
                            modifier = Modifier.tvFocusHighlight(isTv, cornerRadius = 8.dp)
                        )
                        FilterChip(
                            selected = !followAutoRefresh,
                            onClick = { scope.launch { SettingsStore.setFollowAutoRefresh(context, false) } },
                            label = { Text("关闭", style = chipStyle) },
                            modifier = Modifier.tvFocusHighlight(isTv, cornerRadius = 8.dp)
                        )
                    }
                    if (followAutoRefresh) {
                        Spacer(Modifier.height(12.dp))
                        Text("刷新间隔", style = bodyStyle)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(0 to "关闭", 5 to "5分钟", 10 to "10分钟", 15 to "15分钟", 30 to "30分钟")
                                .forEach { (min, label) ->
                                    FilterChip(
                                        selected = followRefreshMinutes == min,
                                        onClick = {
                                            scope.launch { SettingsStore.setFollowRefreshMinutes(context, min) }
                                        },
                                        label = { Text(label, style = chipStyle) },
                                        modifier = Modifier.tvFocusHighlight(isTv, cornerRadius = 8.dp)
                                    )
                                }
                        }
                    }
                }
            }

            // ---------- 默认清晰度 ----------
            SliveCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("默认清晰度", style = titleStyle)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("最高", "较高", "中等", "较低", "最低").forEachIndexed { idx, label ->
                            FilterChip(
                                selected = defaultQuality == idx,
                                onClick = {
                                    scope.launch { SettingsStore.setDefaultQuality(context, idx) }
                                },
                                label = { Text(label, style = chipStyle) },
                                modifier = Modifier.tvFocusHighlight(isTv, cornerRadius = 8.dp)
                            )
                        }
                    }
                }
            }

            // ---------- 手机播放比例（仅在手机界面下显示） ----------
            if (layout == AppLayout.PHONE) {
                SliveCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("手机播放比例", style = titleStyle)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PhonePlayOrientation.entries.forEach { orientation ->
                                val label = when (orientation) {
                                    PhonePlayOrientation.LANDSCAPE -> "横屏"
                                    PhonePlayOrientation.PORTRAIT -> "竖屏"
                                    PhonePlayOrientation.AUTO -> "自动"
                                }
                                FilterChip(
                                    selected = phoneOrientationName == orientation.name,
                                    onClick = {
                                        scope.launch {
                                            SettingsStore.setPhoneOrientation(context, orientation.name)
                                        }
                                    },
                                    label = { Text(label, style = chipStyle) },
                                    modifier = Modifier.tvFocusHighlight(isTv, cornerRadius = 8.dp)
                                )
                            }
                        }
                    }
                }
            }

            // ---------- 解码方式 ----------
            SliveCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("播放解码", style = titleStyle)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            SettingsStore.DECODE_AUTO to "自动",
                            SettingsStore.DECODE_HW to "硬件解码",
                            SettingsStore.DECODE_SW to "软件解码",
                        ).forEach { (mode, label) ->
                            FilterChip(
                                selected = decodeMode == mode,
                                onClick = { scope.launch { SettingsStore.setDecodeMode(context, mode) } },
                                label = { Text(label, style = chipStyle) },
                                modifier = Modifier.tvFocusHighlight(isTv, cornerRadius = 8.dp)
                            )
                        }
                    }
                }
            }

            // ---------- 弹幕设置 ----------
            SliveCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("弹幕设置", style = titleStyle)
                    Spacer(Modifier.height(8.dp))
                    Text("弹幕大小", style = bodyStyle)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(12 to "小", 16 to "标准", 20 to "大", 24 to "特大", 28 to "超大").forEach { (sp, label) ->
                            FilterChip(
                                selected = danmakuTextSp == sp,
                                onClick = {
                                    scope.launch { SettingsStore.setDanmakuTextSp(context, sp) }
                                },
                                label = { Text(label, style = chipStyle) },
                                modifier = Modifier.tvFocusHighlight(isTv, cornerRadius = 8.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("弹幕屏占比", style = bodyStyle)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(10, 25, 50, 75, 100).forEach { pct ->
                            FilterChip(
                                selected = danmakuArea == pct,
                                onClick = {
                                    scope.launch { SettingsStore.setDanmakuArea(context, pct) }
                                },
                                label = { Text("$pct%", style = chipStyle) },
                                modifier = Modifier.tvFocusHighlight(isTv, cornerRadius = 8.dp)
                            )
                        }
                    }
                }
            }

            // ---------- 账号管理（抖音/快手 Cookie 粘贴配置） ----------
            SliveCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("账号管理", style = titleStyle)
                    Spacer(Modifier.height(8.dp))
                    listOf(
                        "douyin" to ("抖音直播" to douyinCookie),
                        "kuaishou" to ("快手直播" to kuaishouCookie),
                    ).forEach { (platform, pair) ->
                        val (label, cookie) = pair
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusClickable(isTv, 12.dp) { onOpenAccount() }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(label, style = chipStyle)
                                Text(
                                    if (cookie.isBlank()) "未配置" else "已自定义（${cookie.length} 字符）",
                                    style = bodyStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(onClick = { onOpenAccount() }) {
                                Text("配置", style = buttonStyle)
                            }
                        }
                    }
                }
            }

            // ---------- 远程关注同步 ----------
            SliveCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .focusClickable(isTv, 12.dp) { onOpenSync() }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Devices, contentDescription = null)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("远程关注同步", style = titleStyle)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                }
            }

            // ---------- 数据同步 ----------
            SliveCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("数据同步", style = titleStyle)
                    Spacer(Modifier.height(8.dp))
                    Row {
                        Button(modifier = Modifier.tvFocusHighlight(isTv, cornerRadius = 20.dp), onClick = {
                            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.CHINA).format(Date())
                            exportLauncher.launch("slive_follows_$ts.json")
                        }) {
                            Text("导出关注数据", style = buttonStyle)
                        }
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(modifier = Modifier.tvFocusHighlight(isTv, cornerRadius = 20.dp), onClick = {
                            importLauncher.launch(arrayOf("application/json", "text/*", "*/*"))
                        }) {
                            Text("导入关注数据", style = buttonStyle)
                        }
                    }
                }
            }

            // ---------- 关于 ----------
            SliveCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("关于", style = titleStyle)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "SLive 1.1.4\n" +
                            "Jetpack Compose 多端直播客户端（手机 / 平板 / 电视），支持哔哩哔哩 / 斗鱼 / 虎牙 / 抖音 / 快手 / 小红书 / Twitch 直播观看与弹幕。\n\n" +
                            "核心接口逻辑参考开源项目 dart_simple_live，仅供学习交流使用。",
                        style = bodyStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(32.dp))
        }

        SnackbarHost(
            snackbar,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}
