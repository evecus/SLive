@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.slive.ui.tv

import com.slive.ui.tv.LocalTvColors

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import com.slive.core.CookieText
import com.slive.data.SettingsStore
import com.slive.ui.account.douyinSummary
import com.slive.ui.account.kuaishouSummary
import com.slive.ui.account.saveCookie
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * TV 账号管理：两张平台卡片 → 操作菜单对话框（粘贴 / 文件导入 / 查看 / 复制 / 清除）。
 * 原来的底部抽屉与 AlertDialog 在遥控器上焦点不可见，全部换成 [TvDialog]。
 */
@Composable
fun TvAccountScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val toast = rememberTvToast()
    val clipboard = LocalClipboardManager.current

    val douyinCookie by SettingsStore.douyinCookie(context).collectAsState(initial = "")
    val kuaishouCookie by SettingsStore.kuaishouCookie(context).collectAsState(initial = "")

    var menuPlatform by remember { mutableStateOf<String?>(null) }
    var editingPlatform by remember { mutableStateOf<String?>(null) }
    var viewingPlatform by remember { mutableStateOf<String?>(null) }
    var clearingPlatform by remember { mutableStateOf<String?>(null) }
    var importTarget by remember { mutableStateOf<String?>(null) }

    val firstCardFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(120)
        runCatching { firstCardFocus.requestFocus() }
    }

    fun cookieOf(platform: String) = if (platform == "douyin") douyinCookie else kuaishouCookie

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val platform = importTarget
        importTarget = null
        if (uri != null && platform != null) {
            scope.launch {
                try {
                    val text = context.contentResolver.openInputStream(uri)?.use {
                        it.readBytes().toString(Charsets.UTF_8)
                    } ?: ""
                    saveCookie(context, platform, CookieText.normalize(text)) { toast.show(it) }
                } catch (e: Exception) {
                    toast.show("导入失败：${e.message}")
                }
            }
        }
    }

    TvScreenBackground {
        Column(modifier = Modifier.fillMaxSize()) {
            TvScreenHeader(title = "账号管理", subtitle = "抖音 / 快手 Cookie 配置", onBack = onBack)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 48.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Text(
                    "抖音搜索需要登录态，粘贴 www.douyin.com 完整 Cookie；快手粘贴 live.kuaishou.com 完整 Cookie（用于搜索与弹幕）。" +
                        "可直接粘贴整段 Request Headers，会自动提取 Cookie。",
                    style = TvType.Body,
                    color = LocalTvColors.current.TextSecondary,
                )
                listOf(
                    Triple("douyin", "抖音直播", douyinSummary(douyinCookie)),
                    Triple("kuaishou", "快手直播", kuaishouSummary(kuaishouCookie)),
                ).forEachIndexed { index, (platform, label, summary) ->
                    TvCard(
                        onClick = { menuPlatform = platform },
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (index == 0) Modifier.focusRequester(firstCardFocus) else Modifier),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 28.dp, vertical = 22.dp)) {
                            Text(label, style = TvType.Title, color = LocalTvColors.current.TextPrimary)
                            Spacer(Modifier.height(6.dp))
                            Text(summary, style = TvType.Body, color = LocalTvColors.current.TextSecondary)
                        }
                    }
                }
            }
        }
        TvToastHost(toast, Modifier.align(Alignment.BottomCenter))
    }

    // ---------- 操作菜单 ----------
    menuPlatform?.let { platform ->
        val first = remember(platform) { FocusRequester() }
        val hasCookie = cookieOf(platform).isNotBlank()
        TvDialog(
            title = if (platform == "douyin") "抖音账号" else "快手账号",
            onDismiss = { menuPlatform = null },
            initialFocus = first,
            actions = { TvTextButton("关闭", onClick = { menuPlatform = null }) },
        ) {
            TvListRow(
                title = "Cookie 登录",
                subtitle = if (platform == "douyin") "手动粘贴 www.douyin.com 完整 Cookie" else "手动粘贴 live.kuaishou.com 完整 Cookie",
                icon = Icons.Filled.Edit,
                modifier = Modifier.focusRequester(first),
                onClick = { menuPlatform = null; editingPlatform = platform },
            )
            TvListRow(
                title = "从文件导入 Cookie",
                subtitle = "选择 U 盘 / 局域网中的 txt 或 cookie 文件",
                icon = Icons.Filled.UploadFile,
                onClick = {
                    menuPlatform = null
                    importTarget = platform
                    runCatching { importLauncher.launch(arrayOf("*/*")) }
                        .onFailure { scope.launch { toast.show("当前设备没有可用的文件选择器") } }
                },
            )
            if (hasCookie) {
                TvListRow(
                    title = "查看当前 Cookie",
                    subtitle = "查看当前保存内容",
                    icon = Icons.Filled.Visibility,
                    onClick = { menuPlatform = null; viewingPlatform = platform },
                )
                TvListRow(
                    title = "复制到剪贴板",
                    subtitle = "复制当前 Cookie 文本",
                    icon = Icons.Filled.ContentCopy,
                    onClick = {
                        menuPlatform = null
                        clipboard.setText(AnnotatedString(cookieOf(platform)))
                        scope.launch { toast.show("Cookie 已复制到剪贴板") }
                    },
                )
                TvListRow(
                    title = "清除 Cookie",
                    subtitle = if (platform == "douyin") "清除后恢复默认 ttwid" else "清除后快手搜索和弹幕可能受限",
                    icon = Icons.Filled.Delete,
                    onClick = { menuPlatform = null; clearingPlatform = platform },
                )
            }
        }
    }

    // ---------- 粘贴 / 编辑 ----------
    editingPlatform?.let { platform ->
        var text by remember(platform) { mutableStateOf(cookieOf(platform)) }
        val field = remember { FocusRequester() }
        TvDialog(
            title = if (platform == "douyin") "配置抖音 Cookie" else "配置快手 Cookie",
            onDismiss = { editingPlatform = null },
            initialFocus = field,
            width = 820.dp,
            actions = {
                TvTextButton("取消", onClick = { editingPlatform = null })
                TvTextButton("保存", kind = TvButtonKind.Primary, onClick = {
                    editingPlatform = null
                    scope.launch { saveCookie(context, platform, CookieText.normalize(text)) { toast.show(it) } }
                })
            },
        ) {
            TvTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 160.dp)
                    .focusRequester(field),
                placeholder = if (platform == "douyin") "粘贴 www.douyin.com 的完整 Cookie" else "粘贴 live.kuaishou.com 的完整 Cookie",
                singleLine = false,
                minLines = 5,
                maxLines = 8,
            )
        }
    }

    // ---------- 查看 ----------
    viewingPlatform?.let { platform ->
        val copy = remember { FocusRequester() }
        TvDialog(
            title = "当前 Cookie",
            onDismiss = { viewingPlatform = null },
            initialFocus = copy,
            width = 820.dp,
            actions = {
                TvTextButton("关闭", onClick = { viewingPlatform = null })
                TvTextButton(
                    "复制",
                    kind = TvButtonKind.Primary,
                    modifier = Modifier.focusRequester(copy),
                    onClick = {
                        clipboard.setText(AnnotatedString(cookieOf(platform)))
                        viewingPlatform = null
                        scope.launch { toast.show("Cookie 已复制到剪贴板") }
                    },
                )
            },
        ) {
            Text(
                cookieOf(platform),
                style = TvType.Caption,
                color = LocalTvColors.current.TextSecondary,
                modifier = Modifier
                    .heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState()),
            )
        }
    }

    // ---------- 清除确认 ----------
    clearingPlatform?.let { platform ->
        val cancel = remember { FocusRequester() }
        TvDialog(
            title = "清除配置",
            onDismiss = { clearingPlatform = null },
            initialFocus = cancel,
            actions = {
                TvTextButton("取消", modifier = Modifier.focusRequester(cancel), onClick = { clearingPlatform = null })
                TvTextButton("清除", kind = TvButtonKind.Primary, onClick = {
                    clearingPlatform = null
                    scope.launch { saveCookie(context, platform, "") { toast.show(it) } }
                })
            },
        ) {
            Text(
                if (platform == "douyin") "确定要清除自定义抖音 Cookie 吗？" else "确定要清除快手 Cookie 吗？",
                style = TvType.Body,
                color = LocalTvColors.current.TextSecondary,
            )
        }
    }
}
