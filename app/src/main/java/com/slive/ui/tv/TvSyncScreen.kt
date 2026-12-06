@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.slive.ui.tv

import com.slive.ui.tv.LocalTvColors

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.slive.data.FollowStore
import com.slive.sync.LanSyncService
import com.slive.sync.SyncPeer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * TV 远程关注同步：与手机版逻辑一致（进入页面启动局域网发现，离开关闭），界面改为 TV 风格：
 * 设备卡片（聚焦描边 + 选中打勾）+ 底部同步按钮 + 覆盖确认对话框。
 */
@Composable
fun TvSyncScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val toast = rememberTvToast()

    val peers = remember { mutableStateListOf<SyncPeer>() }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var syncing by remember { mutableStateOf(false) }
    var confirmSync by remember { mutableStateOf(false) }
    var restartKey by remember { mutableStateOf(0) }

    DisposableEffect(restartKey) {
        LanSyncService.onPeerFound = { peer ->
            if (peers.none { it.deviceId == peer.deviceId || it.address == peer.address }) peers.add(peer)
        }
        LanSyncService.start(context)
        onDispose { LanSyncService.stop() }
    }
    LaunchedEffect(restartKey) {
        delay(300)
        LanSyncService.lastError?.let { toast.show(it) }
    }

    fun refresh() {
        peers.clear()
        selectedId = null
        LanSyncService.start(context)
        LanSyncService.sendHello()
    }

    val backFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(120)
        runCatching { backFocus.requestFocus() }
    }

    TvScreenBackground {
        Column(modifier = Modifier.fillMaxSize()) {
            TvScreenHeader(
                title = "远程关注同步",
                subtitle = "本机：${LanSyncService.deviceName}",
                onBack = onBack,
                backFocus = backFocus,
                trailing = { TvTextButton("重新扫描", icon = Icons.Filled.Refresh, onClick = { refresh() }) },
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 48.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Text("已发现设备（${peers.size}）", style = TvType.Heading, color = LocalTvColors.current.TextPrimary)

                if (peers.isEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 3.dp,
                            color = LocalTvColors.current.Accent,
                        )
                        Spacer(Modifier.width(16.dp))
                        Text("正在扫描局域网设备…", style = TvType.Body, color = LocalTvColors.current.TextSecondary)
                    }
                } else {
                    peers.forEach { peer ->
                        TvPeerCard(
                            peer = peer,
                            selected = selectedId == peer.deviceId,
                            onClick = { selectedId = peer.deviceId },
                        )
                    }
                }

                TvPanel {
                    Text(
                        "选择一台设备后点击同步，将会用本机关注列表覆盖对方设备的关注列表（对方无需确认）。",
                        style = TvType.Body,
                        color = LocalTvColors.current.TextSecondary,
                    )
                    Spacer(Modifier.height(18.dp))
                    TvButton(
                        onClick = { if (selectedId != null && !syncing) confirmSync = true },
                        enabled = selectedId != null && !syncing,
                        kind = TvButtonKind.Primary,
                    ) {
                        if (syncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.dp,
                                color = Color.White,
                            )
                            Text("同步中…", style = TvType.Label)
                        } else {
                            Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(24.dp))
                            Text("同步（覆盖对方关注列表）", style = TvType.Label)
                        }
                    }
                }

                Text(
                    "需要两台设备在同一 Wi-Fi / 局域网，并都停留在「远程关注同步」页面才能互相发现。",
                    style = TvType.Caption,
                    color = LocalTvColors.current.TextSecondary,
                )
                Spacer(Modifier.height(24.dp))
            }
        }
        TvToastHost(toast, Modifier.align(Alignment.BottomCenter))
    }

    if (confirmSync) {
        val peer = peers.firstOrNull { it.deviceId == selectedId }
        val cancel = remember { FocusRequester() }
        TvDialog(
            title = "覆盖对方关注列表？",
            onDismiss = { confirmSync = false },
            initialFocus = cancel,
            actions = {
                TvTextButton("取消", modifier = Modifier.focusRequester(cancel), onClick = { confirmSync = false })
                TvTextButton("覆盖同步", kind = TvButtonKind.Primary, onClick = {
                    confirmSync = false
                    val target = peer ?: return@TvTextButton
                    syncing = true
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            val items = FollowStore.current(context)
                            LanSyncService.pushFollows(context, target, items, overlay = true)
                        }
                        syncing = false
                        toast.show(
                            result.fold(
                                { "已同步 $it 个关注到 ${target.name}" },
                                { "同步失败：${it.message}" },
                            )
                        )
                    }
                })
            },
        ) {
            Text(
                "将把本机关注列表发送到「${peer?.name ?: ""}（${peer?.address ?: ""}）」，覆盖对方现有的关注列表。",
                style = TvType.Body,
                color = LocalTvColors.current.TextSecondary,
            )
        }
    }
}

@Composable
private fun TvPeerCard(peer: SyncPeer, selected: Boolean, onClick: () -> Unit) {
    TvCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(56.dp).background(LocalTvColors.current.AccentContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Devices,
                    contentDescription = null,
                    tint = LocalTvColors.current.Accent,
                    modifier = Modifier.size(30.dp),
                )
            }
            Spacer(Modifier.width(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(peer.name, style = TvType.Heading, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${peer.address} · ${peer.type.uppercase()}",
                    style = TvType.Caption,
                    color = LocalTvColors.current.TextSecondary,
                )
            }
            // 选中指示：实心蓝圆 + 对勾；未选中：空心圆
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .then(
                        if (selected) Modifier.background(LocalTvColors.current.Accent, CircleShape)
                        else Modifier.border(2.dp, LocalTvColors.current.TextSecondary, CircleShape)
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(Icons.Filled.Check, contentDescription = "已选中", tint = Color.White, modifier = Modifier.size(22.dp))
                }
            }
        }
    }
}
