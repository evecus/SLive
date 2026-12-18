package com.slive.ui.follow

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.slive.core.LiveRoomDetail
import com.slive.core.SiteManager
import com.slive.data.FollowItem
import com.slive.data.FollowStore
import com.slive.data.SettingsStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class FollowViewModel(private val appContext: Context) : ViewModel() {

    private val _follows = MutableStateFlow<List<FollowItem>>(emptyList())
    val follows: StateFlow<List<FollowItem>> = _follows

    /** roomId(platform:roomId) -> 是否直播中 */
    private val _liveStatus = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val liveStatus: StateFlow<Map<String, Boolean>> = _liveStatus

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing

    private val _sorted = MutableStateFlow<List<FollowItem>>(emptyList())
    val sorted: StateFlow<List<FollowItem>> = _sorted

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded

    init {
        viewModelScope.launch {
            FollowStore.follows(appContext).collect { list ->
                _follows.value = list
                _sorted.value = list
                _loaded.value = true
            }
        }
    }

    private var enterRefreshDone = false

    /** 上一次刷新完成的时间 (ms)，0 = 还没刷新过；定时刷新据此补刷，避免离开页面后计时被重置 */
    @Volatile
    var lastRefreshAt: Long = 0L
        private set

    /** 进入关注页时调用：仅在「自动刷新」开关开启、且本 ViewModel 尚未做过进入刷新时请求一次开播状态 */
    fun refreshOnEnter() {
        if (enterRefreshDone) return
        enterRefreshDone = true
        viewModelScope.launch {
            if (SettingsStore.followAutoRefresh(appContext).first()) refresh()
        }
    }

    fun refresh() {
        if (_refreshing.value) return
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _refreshing.value = true
            try {
                val list = FollowStore.current(appContext)
                // 与 Flutter 一致：并发数 = CPU 核数 × 2.5，限制在 4..20
                val concurrency = (Runtime.getRuntime().availableProcessors() * 2.5)
                    .toInt().coerceIn(4, 20)
                // 按平台交错排列，避免某个慢平台占满并发名额
                val queue = java.util.concurrent.ConcurrentLinkedQueue(interleaveByPlatform(list))
                // 与 Flutter 一致：全部查完后一次性更新，已开播的据此排到列表上面
                val result = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
                // 借开播刷新顺带补全旧关注项的头像/昵称/标题（空字段由 FollowStore 忽略）
                val profiles = java.util.concurrent.ConcurrentHashMap<String, FollowStore.ProfilePatch>()
                val workers = (1..concurrency).map {
                    viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                        while (true) {
                            val item = queue.poll() ?: break
                            try {
                                val site = SiteManager.byId(item.platform) ?: continue
                                // 单项最多等 8 秒，避免个别房间拖垮整个刷新
                                val status = kotlinx.coroutines.withTimeoutOrNull(8_000) {
                                    site.getLiveStatus(item.roomId)
                                } ?: continue
                                val key = "${item.platform}:${item.roomId}"
                                result[key] = status
                                // 仅旧数据缺头像/昵称/标题时才额外请求详情补全，
                                // 不改变其它平台原有的开播检测路径（如 B 站轻量接口）
                                if (item.avatar.isBlank() || item.userName.isBlank() || item.title.isBlank()) {
                                    val detail = kotlinx.coroutines.withTimeoutOrNull(8_000) {
                                        site.getRoomDetail(item.roomId)
                                    }
                                    if (detail != null) {
                                        profiles[key] = FollowStore.ProfilePatch(
                                            platform = item.platform,
                                            roomId = item.roomId,
                                            avatar = detail.userAvatar,
                                            userName = detail.userName,
                                            title = detail.title,
                                        )
                                    }
                                }
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (e: Exception) {
                            }
                        }
                    }
                }
                workers.forEach { it.join() }
                // 超时 / 出错的房间不在 result 里：保留它们上一次的状态，避免被误判成「未开播」
                // 而在每次刷新时来回跳动
                val valid = list.map { "${it.platform}:${it.roomId}" }.toSet()
                _liveStatus.value = _liveStatus.value.filterKeys { it in valid } + result.toMap()
                FollowStore.patchProfiles(appContext, profiles.values.toList())
                lastRefreshAt = System.currentTimeMillis()
            } finally {
                _refreshing.value = false
            }
        }
    }

    private fun interleaveByPlatform(list: List<FollowItem>): List<FollowItem> {
        val groups = list.groupBy { it.platform }.values.map { ArrayDeque(it) }
        val out = ArrayList<FollowItem>(list.size)
        while (groups.any { it.isNotEmpty() }) {
            groups.forEach { g -> if (g.isNotEmpty()) out.add(g.removeFirst()) }
        }
        return out
    }

    fun addFollow(detail: LiveRoomDetail) {
        viewModelScope.launch {
            FollowStore.add(
                appContext,
                FollowItem(
                    platform = detail.platform,
                    roomId = detail.roomId,
                    userName = detail.userName,
                    avatar = detail.userAvatar,
                    title = detail.title,
                )
            )
        }
    }

    fun remove(item: FollowItem) {
        viewModelScope.launch { FollowStore.remove(appContext, item) }
    }

    fun toggleTop(item: FollowItem) {
        viewModelScope.launch { FollowStore.toggleTop(appContext, item) }
    }

    fun isFollowed(platform: String, roomId: String): Boolean =
        _follows.value.any { it.platform == platform && it.roomId == roomId }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            FollowViewModel(context.applicationContext) as T
    }
}
