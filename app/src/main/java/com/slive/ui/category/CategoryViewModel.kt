package com.slive.ui.category

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.slive.core.CategoryRoomItem
import com.slive.core.LiveCategory
import com.slive.core.LiveSite
import com.slive.core.LiveSubCategory
import com.slive.core.SiteManager
import com.slive.data.SettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 分类数据仓库：进程内缓存各平台的全量分类。
 * 拉取失败不缓存，下次进入重试；拉取成功且非空才缓存。
 */
object CategoryRepository {
    private val cache = HashMap<String, List<LiveCategory>>()
    private val mutex = Mutex()

    suspend fun categories(siteId: String): List<LiveCategory> {
        cache[siteId]?.let { return it }
        return mutex.withLock {
            cache[siteId]?.let { return@withLock it }
            val site = SiteManager.byId(siteId) ?: return@withLock emptyList()
            val cats = site.getCategories()
            if (cats.isNotEmpty()) cache[siteId] = cats
            cats
        }
    }

    /** 在全量分类里递归查找子分区（详情页用） */
    suspend fun findSubCategory(siteId: String, cateId: String): LiveSubCategory? {
        fun find(list: List<LiveSubCategory>): LiveSubCategory? {
            for (sub in list) {
                if (sub.id == cateId) return sub
                find(sub.children)?.let { return it }
            }
            return null
        }
        for (cat in categories(siteId)) {
            // 大分区本身也可能就是要找的分区（如抖音首位子分区 = 大分区自身）
            val self = LiveSubCategory(id = cat.id, name = cat.name, parentId = "", children = cat.children)
            find(listOf(self))?.let { return it }
        }
        return null
    }

    fun clear(siteId: String = "") {
        if (siteId.isEmpty()) cache.clear() else cache.remove(siteId)
    }
}

/**
 * 分类页状态：siteId 当前平台；categories 当前平台的全量分组。
 * 平台 Tab 与关注页/搜索页共用「直播平台排序」。
 */
class CategoryViewModel(private val context: Context) : ViewModel() {

    data class UiState(
        val siteId: String = "",
        val categories: List<LiveCategory> = emptyList(),
        val loading: Boolean = false,
        val loaded: Boolean = false,
        val error: String = "",
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    /**
     * 平台 Tab 列表：直接由设置页「直播平台排序」派生，单一数据源。
     * 不再用 init 里两段 launch 各自读一次再写 _sites，避免初始化与 Flow 收集之间的
     * 竞态导致分类页停留在默认顺序；设置页改动排序后这里会立即同步。
     */
    val sites: StateFlow<List<LiveSite>> = SettingsStore.platformOrder(context)
        .map { SettingsStore.sitesInOrder(it) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = SettingsStore.sitesInOrder(SettingsStore.defaultPlatformOrder()),
        )

    init {
        // 排序变化（含首次 emission）时，默认落在排序后的第一个平台；
        // 用户手动点选的平台在排序未变时不会被覆盖。
        viewModelScope.launch {
            var lastOrder: List<String> = emptyList()
            sites.collect { ordered ->
                val ids = ordered.map { it.id }
                if (ids == lastOrder) return@collect
                lastOrder = ids
                if (ordered.isNotEmpty()) setSite(ordered.first().id)
            }
        }
    }

    fun setSite(siteId: String) {
        if (_state.value.siteId == siteId && (_state.value.loaded || _state.value.loading)) return
        _state.value = UiState(siteId = siteId, loading = true)
        viewModelScope.launch {
            try {
                val cats = CategoryRepository.categories(siteId)
                // 期间用户可能已切到别的平台
                if (_state.value.siteId != siteId) return@launch
                _state.value = UiState(
                    siteId = siteId,
                    categories = cats,
                    loaded = true,
                    error = if (cats.isEmpty()) "该平台暂不支持分类" else "",
                )
            } catch (e: Exception) {
                if (_state.value.siteId != siteId) return@launch
                _state.value = UiState(siteId = siteId, loaded = true, error = e.message ?: "分类拉取失败")
            }
        }
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            CategoryViewModel(context.applicationContext) as T
    }
}

/**
 * 分类详情页状态：
 *  - 子分区非空（抖音多级分区）→ 展示子分区文字卡片
 *  - 否则按页加载分区下的直播间，滚动到底自动翻页
 */
class CategoryDetailViewModel(
    private val context: Context,
    val siteId: String,
    val cateId: String,
    val cateName: String,
    val parentId: String,
) : ViewModel() {

    data class UiState(
        val children: List<LiveSubCategory> = emptyList(),
        val items: List<CategoryRoomItem> = emptyList(),
        val page: Int = 0,
        val hasMore: Boolean = false,
        val loading: Boolean = false,
        val loaded: Boolean = false,
        val error: String = "",
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val loadMutex = Mutex()

    init {
        viewModelScope.launch {
            try {
                val sub = CategoryRepository.findSubCategory(siteId, cateId)
                if (sub != null && sub.children.isNotEmpty()) {
                    _state.value = UiState(children = sub.children, loaded = true)
                    return@launch
                }
                loadPageLocked(1)
            } catch (e: Exception) {
                _state.value = UiState(loaded = true, error = e.message ?: "分类加载失败")
            }
        }
    }

    fun loadMore() {
        val s = _state.value
        if (s.loading || !s.hasMore || s.children.isNotEmpty()) return
        viewModelScope.launch {
            loadMutex.withLock {
                if (_state.value.loading) return@withLock
                loadPageLocked(_state.value.page + 1)
            }
        }
    }

    private suspend fun loadPageLocked(page: Int) {
        val site = SiteManager.byId(siteId)
        if (site == null) {
            _state.value = _state.value.copy(loading = false, error = "平台不存在", loaded = true)
            return
        }
        _state.value = _state.value.copy(loading = true, error = "")
        try {
            val result = site.getCategoryRooms(
                LiveSubCategory(id = cateId, name = cateName, parentId = parentId),
                page,
            )
            _state.value = _state.value.copy(
                items = _state.value.items + result.items,
                page = page,
                hasMore = result.hasMore,
                loading = false,
                loaded = true,
            )
        } catch (e: Exception) {
            _state.value = _state.value.copy(
                loading = false,
                hasMore = false,
                loaded = true,
                error = e.message ?: "分类直播间加载失败",
            )
        }
    }

    class Factory(
        private val context: Context,
        private val siteId: String,
        private val cateId: String,
        private val cateName: String,
        private val parentId: String,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            CategoryDetailViewModel(context.applicationContext, siteId, cateId, cateName, parentId) as T
    }
}
