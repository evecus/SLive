package com.slive.core.sites

import android.content.Context
import com.slive.core.AccountCookies
import com.slive.core.CoreError
import com.slive.core.Http
import com.slive.core.LivePlayQuality
import com.slive.core.LivePlayUrl
import com.slive.core.LiveRoomDetail
import com.slive.core.LiveSite
import com.slive.core.SearchAnchorItem
import com.slive.core.SearchAnchorResult
import com.slive.core.SearchRoomItem
import com.slive.core.SearchRoomResult
import com.slive.core.PlatformIdentity
import com.slive.core.sign.JsSignEngine
import com.slive.danmaku.DanmakuClient
import com.slive.danmaku.DouyinDanmaku
import com.slive.danmaku.DouyinDanmakuArgs
import org.json.JSONObject
import kotlin.random.Random
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

/**
 * 抖音直播，接口逻辑移植自 dart_simple_live。
 * 依赖 QuickJS 引擎（JsSignEngine）生成 a_bogus 签名。
 */
class DouyinSite : LiveSite {
    override val id = "douyin"
    override val name = "抖音直播"

    companion object {
        const val DEFAULT_UA = PlatformIdentity.DOUYIN_UA
        const val DEFAULT_REFERER = "https://live.douyin.com"
        const val DEFAULT_AUTHORITY = "live.douyin.com"

        /**
         * 内置匿名 ttwid：仅作最后兜底（访问 live.douyin.com 失败时才用）。
         * 这是公共固定值，被大量客户端共用，抖音按频率风控时最容易命中 444，
         * 正常路径一律走 fetchFreshAnonTtwid() 动态抓取新鲜值（对齐 MyDouyin）。
         */
        const val DEFAULT_COOKIE =
            "ttwid=1%7CB1qls3GdnZhUov9o2NxOMxxYS2ff6OSvEWbv0ytbES4%7C1680522049%7C280d802d6d478e3e78d0c807f7c487e7ffec0ae4e5fdd6a0fe74c3c6af149511"

        private const val FORCE_REFRESH_MIN_INTERVAL_MS = 10_000L
        private const val COOLDOWN_MS = 60_000L

        /** 匿名 ttwid 缓存 TTL（对齐 MyDouyin liveTTWIDTTL = 30 分钟） */
        private const val ANON_TTWID_TTL_MS = 30 * 60 * 1000L

        /** 匿名请求携带的 __ac_nonce（对齐 MyDouyin liveACNonce，降低风控命中） */
        private const val LIVE_AC_NONCE = "__ac_nonce=0123407cc00a9e438deb4"

        /** App 分享页 reflow 接口的移动端 UA（无需登录/签名） */
        private const val REFLOW_MOBILE_UA =
            "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1"

        @Volatile
        var appContext: Context? = null

        /** 直播间页面 Cookie 缓存 TTL（对齐 Flutter _webCookieCacheTtl = 5 分钟） */
        private const val WEB_COOKIE_TTL_MS = 5 * 60 * 1000L
    }

    /** key = webRid|baseCookieHash，value = cookie 到缓存时间 */
    private val webCookieCache = java.util.concurrent.ConcurrentHashMap<String, Pair<String, Long>>()

    /** 动态抓取的匿名 ttwid 缓存（对齐 MyDouyin liveTTWID/liveTTWIDExp） */
    @Volatile
    private var cachedAnonTtwid: String = ""
    @Volatile
    private var cachedAnonTtwidAt: Long = 0L

    private val ttwidMutex = Mutex()
    private val statusGate = Semaphore(2)
    @Volatile
    private var blockedUntil = 0L

    private fun context(): Context = appContext ?: throw CoreError("App 未初始化")

    /**
     * 返回完整的 `ttwid=值` 片段（与 Flutter 的 kDefaultCookie 形式一致）。
     * 此前只返回值、丢了 `ttwid=` 前缀，Cookie 头变成没有名字的字符串，
     * 抖音按匿名请求处理（首次放行，之后空响应/444），弹幕 Cookie 合并时也会丢掉 ttwid。
     */
    private fun extractTtwid(cookie: String): String? =
        cookie.split(";").map { it.trim() }.firstOrNull { it.startsWith("ttwid=") }
            ?.takeIf { it.length > "ttwid=".length }

    /**
     * 动态抓取新鲜的匿名 ttwid（对齐 MyDouyin fetchFreshLiveTTWID）。
     * 先 HEAD 再 GET live.douyin.com/，从 Set-Cookie 取 ttwid；30 分钟缓存。
     * forceRefresh=true 时忽略缓存（444/空响应后重试用）。
     */
    private suspend fun fetchFreshAnonTtwid(forceRefresh: Boolean = false): String = ttwidMutex.withLock {
        val now = System.currentTimeMillis()
        // 并发请求只刷新一次：强制刷新时，10 秒内别人刚刷过的值直接复用
        val ttl = if (forceRefresh) FORCE_REFRESH_MIN_INTERVAL_MS else ANON_TTWID_TTL_MS
        if (cachedAnonTtwid.isNotEmpty() && now - cachedAnonTtwidAt < ttl) {
            return@withLock cachedAnonTtwid
        }
        for (useGet in listOf(false, true)) {
            try {
                val headers = if (useGet) {
                    Http.getTextWithHeaders("https://live.douyin.com/", mapOf("user-agent" to DEFAULT_UA)).headers
                } else {
                    Http.head("https://live.douyin.com/", mapOf("user-agent" to DEFAULT_UA))
                }
                val fresh = headers.values("set-cookie")
                    .map { it.split(";")[0].trim() }
                    .firstOrNull { it.startsWith("ttwid=") && it.length > "ttwid=".length }
                if (!fresh.isNullOrEmpty()) {
                    cachedAnonTtwid = fresh
                    cachedAnonTtwidAt = System.currentTimeMillis()
                    android.util.Log.i("slive", "抖音匿名 ttwid 已刷新")
                    return@withLock fresh
                }
            } catch (e: Exception) {
                // 444 = 当前出口/指纹已被限制，不再追加请求
                if (e is Http.HttpException && e.code == 444) break
            }
        }
        cachedAnonTtwid.ifEmpty { extractTtwid(DEFAULT_COOKIE) ?: DEFAULT_COOKIE }
    }

    /** 默认匿名 Cookie：新鲜 ttwid + __ac_nonce（对齐 MyDouyin liveEnterCookie） */
    private suspend fun defaultPlaybackCookie(forceRefresh: Boolean = false): String {
        val ttwid = fetchFreshAnonTtwid(forceRefresh)
        return if (ttwid.contains("__ac_nonce")) ttwid else "$ttwid; $LIVE_AC_NONCE"
    }

    /** 用户自定义 Cookie 中的 ttwid，未配置返回空（对齐 Flutter _customPlaybackCookie） */
    private fun customPlaybackCookie(): String =
        AccountCookies.douyin.trim().let { extractTtwid(it) ?: "" }

    /** 播放/弹幕/状态接口用：用户 ttwid 优先，否则动态新鲜 ttwid */
    private suspend fun playbackCookie(): String =
        customPlaybackCookie().ifEmpty { defaultPlaybackCookie() }

    /** 搜索用：完整用户 Cookie 优先（对齐 Flutter _searchCookie） */
    private suspend fun searchCookie(): String = AccountCookies.douyin.trim().ifEmpty { defaultPlaybackCookie() }

    private fun hasCustomCookie(): Boolean = AccountCookies.douyin.trim().isNotEmpty()

    /**
     * 请求封装 + 风控重试（对齐 MyDouyin liveWebGet）：
     * 只有 200 空响应体才换新 ttwid 重试一次；444 等错误直接抛出，重试只会加重限流。
     * 自定义 Cookie 拿不到数据时，仍回退匿名 Cookie 试一次。
     */
    private suspend fun <T> requestWithCustomCookieFallback(
        request: suspend (String) -> T,
        hasData: (T) -> Boolean,
    ): T {
        val first: T? = try {
            request(playbackCookie())
        } catch (e: Http.HttpException) {
            if (e.code != 200) throw e
            null
        }
        if (first != null && (hasData(first) || !hasCustomCookie())) return first
        return request(defaultPlaybackCookie(forceRefresh = true))
    }

    private suspend fun requestHeaders(cookieValue: String? = null): Map<String, String> {
        val cookie = cookieValue ?: playbackCookie()
        val headers = mutableMapOf(
            "referer" to DEFAULT_REFERER,
            "user-agent" to DEFAULT_UA,
        )
        if (cookie.isNotEmpty()) headers["cookie"] = cookie
        return headers
    }

    private fun generateRandomNumber(length: Int): Long {
        val sb = StringBuilder()
        repeat(length) { sb.append(Random.nextInt(10)) }
        return sb.toString().toLongOrNull() ?: Random.nextLong(1000000000)
    }

    override fun createDanmakuClient(): DanmakuClient = DouyinDanmaku()

    // ---------------- 搜索（移植自 simple_live_core） ----------------

    override suspend fun searchRooms(keyword: String, page: Int): SearchRoomResult {
        val kw = java.net.URLEncoder.encode(keyword, "UTF-8")
        val offset = (page - 1) * 10
        val url = "https://www.douyin.com/aweme/v1/web/live/search/" +
            "?device_platform=webapp&aid=6383&channel=channel_pc_web" +
            "&search_channel=aweme_live&keyword=$kw&search_source=switch_tab" +
            "&query_correct_type=1&is_filter_search=0&from_group_id=" +
            "&offset=$offset&count=10" +
            "&pc_client_type=1&version_code=170400&version_name=17.4.0" +
            "&cookie_enabled=true&screen_width=1980&screen_height=1080" +
            "&browser_language=zh-CN&browser_platform=Win32&browser_name=Chrome" +
            "&browser_version=130.0.0.0&browser_online=true&engine_name=Blink" +
            "&engine_version=130.0.0.0&os_name=Windows&os_version=10" +
            "&cpu_core_num=12&device_memory=8&platform=PC" +
            "&downlink=10&effective_type=4g&round_trip_time=100" +
            "&webid=7382872326016435738"

        // 搜索 Cookie：用户登录态优先（对齐 Flutter _searchCookie），否则退回默认 ttwid
        var dyCookie = "${searchCookie()};"
        runCatching {
            val headers = Http.head("https://live.douyin.com", requestHeaders())
            headers.values("set-cookie").forEach { element ->
                val cookie = element.split(";")[0]
                if (cookie.contains("ttwid") || cookie.contains("__ac_nonce")) {
                    dyCookie += "$cookie;"
                }
            }
        }

        val headers = mapOf(
            "accept" to "application/json, text/plain, */*",
            "accept-language" to "zh-CN,zh;q=0.9,en;q=0.8",
            "cookie" to dyCookie,
            "priority" to "u=1, i",
            "referer" to "https://www.douyin.com/search/$kw?type=live",
            "sec-ch-ua" to "\"Chromium\";v=\"130\", \"Google Chrome\";v=\"130\", \"Not?A_Brand\";v=\"99\"",
            "sec-ch-ua-mobile" to "?0",
            "sec-ch-ua-platform" to "\"Windows\"",
            "sec-fetch-dest" to "empty",
            "sec-fetch-mode" to "cors",
            "sec-fetch-site" to "same-origin",
            "user-agent" to DEFAULT_UA,
        )

        val text = Http.getText(url, headers)
        if (text.isBlank() || text.trim() == "blocked") {
            throw CoreError("抖音直播搜索被限制，请稍后再试")
        }
        val result = runCatching { JSONObject(text) }.getOrElse {
            throw CoreError("抖音直播搜索返回异常数据，请稍后再试")
        }
        if (result.optInt("status_code", 0) == 2483) {
            throw CoreError("抖音搜索需要登录：请在 设置 → 账号登录 中登录抖音后重试")
        }

        val items = mutableListOf<SearchRoomItem>()
        val data = result.optJSONArray("data")
        data?.let { arr ->
            for (i in 0 until arr.length()) {
                val rawdata = arr.getJSONObject(i).optJSONObject("lives")
                    ?.optString("rawdata", "") ?: ""
                if (rawdata.isEmpty()) continue
                val live = runCatching { JSONObject(rawdata) }.getOrNull() ?: continue
                val owner = live.optJSONObject("owner") ?: continue
                items.add(
                    SearchRoomItem(
                        roomId = owner.optString("web_rid"),
                        title = live.optString("title"),
                        cover = live.optJSONObject("cover")
                            ?.optJSONArray("url_list")?.optString(0, "") ?: "",
                        userName = owner.optString("nickname"),
                        online = live.optJSONObject("stats")?.optLong("total_user", 0) ?: 0,
                    )
                )
            }
        }
        return SearchRoomResult(hasMore = items.size >= 10, items = items)
    }

    /** 抖音无独立主播搜索：复用房间搜索，主播名命中置顶、人气降序（与 Flutter 一致） */
    override suspend fun searchAnchors(keyword: String, page: Int): SearchAnchorResult {
        val result = searchRooms(keyword, page)
        val lowerKeyword = keyword.trim().lowercase()
        val rooms = result.items.sortedWith(
            compareByDescending<SearchRoomItem> {
                it.userName.lowercase().contains(lowerKeyword)
            }.thenByDescending { it.online }
        )
        return SearchAnchorResult(
            hasMore = result.hasMore,
            items = rooms.map {
                SearchAnchorItem(
                    roomId = it.roomId,
                    userName = it.userName,
                    avatar = it.cover,
                    liveStatus = true,
                )
            }
        )
    }

    // ---------------- Cookie / 房间信息 ----------------

    /** 访问直播间页面取 ttwid/__ac_nonce/msToken，用于弹幕连接（5 分钟缓存，对齐 Flutter _getWebCookie） */
    private suspend fun getWebCookie(webRid: String): String {
        val baseCookie = playbackCookie()
        val cacheKey = "$webRid|${baseCookie.hashCode()}"
        val now = System.currentTimeMillis()
        webCookieCache[cacheKey]?.let { (value, cachedAt) ->
            if (now - cachedAt < WEB_COOKIE_TTL_MS) return value
        }
        val headResp = try {
            Http.head(
                "https://live.douyin.com/$webRid",
                requestHeaders() + mapOf("referer" to "https://live.douyin.com/$webRid")
            )
        } catch (e: Exception) {
            // HEAD 失败：有 base Cookie（含用户 ttwid）时直接用它继续，否则向上抛
            if (baseCookie.isNotEmpty()) {
                val fallback = "$baseCookie;"
                webCookieCache[cacheKey] = fallback to now
                return fallback
            }
            throw e
        }
        var dyCookie = if (baseCookie.isNotEmpty()) "$baseCookie;" else ""
        headResp.values("set-cookie").forEach { element ->
            val cookie = element.split(";")[0]
            if (cookie.contains("ttwid") || cookie.contains("__ac_nonce") || cookie.contains("msToken")) {
                dyCookie += "$cookie;"
            }
        }
        webCookieCache[cacheKey] = dyCookie to now
        return dyCookie
    }

    /** 弹幕连接 Cookie：base（用户 ttwid 优先）+ 页面新鲜 Cookie 合并（对齐 Flutter _getDanmakuCookie） */
    private suspend fun getDanmakuCookie(webRid: String): String {
        val base = playbackCookie()
        return try {
            val webCookie = withTimeout(5_000) { getWebCookie(webRid) }
            // 用户有自定义 Cookie 时以 base 为准（新鲜页面值仅补缺），否则新鲜值优先
            if (hasCustomCookie()) mergeCookies(webCookie, base) else mergeCookies(base, webCookie)
        } catch (e: Exception) {
            base
        }
    }

    private fun mergeCookies(vararg cookies: String): String {
        val map = linkedMapOf<String, String>()
        cookies.forEach { c ->
            c.split(";").forEach { part ->
                val item = part.trim()
                val idx = item.indexOf('=')
                if (idx > 0) {
                    map[item.substring(0, idx).trim()] = item.substring(idx + 1).trim()
                }
            }
        }
        return map.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    override suspend fun getRoomDetail(roomId: String): LiveRoomDetail {
        return if (roomId.length <= 16) {
            getRoomDetailByWebRid(roomId)
        } else {
            getRoomDetailByRoomId(roomId)
        }
    }

    /** reflow 接口（带自定义 Cookie 失败回退，对齐 Flutter _getRoomDataByRoomId） */
    private suspend fun getRoomDataByRoomId(roomId: String): JSONObject =
        requestWithCustomCookieFallback(
            request = { cookieValue ->
                Http.getJson(
                    "https://webcast.amemv.com/webcast/room/reflow/info/" +
                        "?type_id=0&live_id=1&room_id=$roomId&sec_user_id=&version_code=99.99.99&app_id=6383",
                    requestHeaders(cookieValue)
                )
            },
            hasData = { r -> r.optJSONObject("data")?.optJSONObject("room") != null },
        )

    private suspend fun getRoomDetailByRoomId(roomId: String): LiveRoomDetail {
        val result = getRoomDataByRoomId(roomId)
        val room = result.optJSONObject("data")?.optJSONObject("room")
            ?: throw CoreError("抖音直播间数据为空，可能是房间不存在、未开播或被风控限制")
        val webRid = room.optJSONObject("owner")?.optString("web_rid", "") ?: ""
        if (room.optInt("status", 0) == 4 && webRid.isNotEmpty()) {
            return getRoomDetailByWebRid(webRid)
        }
        return buildDetailFromRoom(room, webRid, roomId)
    }

    private suspend fun getRoomDetailByWebRid(webRid: String): LiveRoomDetail {
        try {
            return getRoomDetailByWebRidApi(webRid)
        } catch (e: Exception) {
            // 对齐 Flutter：API 失败（含 444 风控）一律回退 HTML 路径再试
            android.util.Log.e("slive", "抖音 enter 接口失败，回退 HTML：${e.message}")
        }
        return getRoomDetailByWebRidHtml(webRid)
    }

    private suspend fun getRoomDetailByWebRidApi(webRid: String): LiveRoomDetail {
        val data = getRoomDataByApi(webRid)
        val roomData = data.optJSONArray("data")?.optJSONObject(0)
            ?: throw CoreError("抖音直播间数据为空，可能是房间不存在、未开播或被风控限制")
        val roomId = roomData.optString("id_str", "")
        val roomStatus = roomData.optInt("status", 0) == 2
        val danmakuCookie = getDanmakuCookie(webRid)
        val secUid = roomData.optJSONObject("owner")?.optString("sec_uid", "") ?: ""
        var detail = buildDetailFromRoom(roomData, webRid, roomId)
        detail = enrichStreamFromReflow(detail, roomId, secUid)
        return detail.copy(
            danmakuArgs = DouyinDanmakuArgs(
                webRid = webRid,
                roomId = roomId,
                userId = generateRandomNumber(12).toString(),
                cookie = danmakuCookie,
            ),
            status = roomStatus,
        )
    }

    private suspend fun getRoomDetailByWebRidHtml(webRid: String): LiveRoomDetail {
        val roomData = getRoomDataByHtml(webRid)
        val roomStore = roomData.optJSONObject("roomStore")
            ?: throw CoreError("抖音直播间数据异常：roomStore 为空，可能该用户不存在或未开播")
        val roomInfo = roomStore.optJSONObject("roomInfo")
            ?: throw CoreError("抖音直播间数据异常：roomInfo 为空，可能该用户不存在或未开播")
        val room = roomInfo.optJSONObject("room")
            ?: throw CoreError("抖音直播间数据异常：房间数据为空，可能该用户 '$webRid' 不存在或从未开播")
        val roomId = room.optString("id_str", "")
        val roomStatus = room.optInt("status", 0) == 2
        val danmakuCookie = getDanmakuCookie(webRid)
        val secUid = room.optJSONObject("owner")?.optString("sec_uid", "") ?: ""
        var detail = buildDetailFromRoom(room, webRid, roomId)
        detail = enrichStreamFromReflow(detail, roomId, secUid)
        return detail.copy(
            danmakuArgs = DouyinDanmakuArgs(
                webRid = webRid,
                roomId = roomId,
                userId = generateRandomNumber(12).toString(),
                cookie = danmakuCookie,
            ),
            status = roomStatus,
        )
    }

    private fun buildDetailFromRoom(room: JSONObject, webRid: String, roomId: String): LiveRoomDetail {
        val owner = room.optJSONObject("owner") ?: JSONObject()
        val status = room.optInt("status", 0) == 2
        val cover = if (status) room.optJSONObject("cover")?.optJSONArray("url_list")?.optString(0, "") ?: "" else ""
        return LiveRoomDetail(
            platform = id,
            roomId = webRid.ifEmpty { roomId },
            title = room.optString("title", ""),
            cover = cover,
            userName = owner.optString("nickname", ""),
            userAvatar = owner.optJSONObject("avatar_thumb")?.optJSONArray("url_list")
                ?.optString(0, "") ?: "",
            online = 0,
            status = status,
            url = "https://live.douyin.com/$webRid",
            introduction = owner.optString("signature", ""),
            danmakuArgs = null,
            extra = room.optJSONObject("stream_url"),
        )
    }

    /**
     * stream_url 是否含可用拉流地址。
     * web/enter 在部分房间（连麦/PK、仅 App 播放）只给房间信息、stream_url 为空，
     * 此时用数字 roomId 走 App 分享页 reflow 接口补流（对齐 MyDouyin liveRoomReflow）。
     */
    private fun hasPlayableStream(stream: JSONObject?): Boolean {
        if (stream == null) return false
        if ((stream.optJSONObject("flv_pull_url")?.length() ?: 0) > 0) return true
        if ((stream.optJSONObject("hls_pull_url_map")?.length() ?: 0) > 0) return true
        val core = stream.optJSONObject("live_core_sdk_data")?.optJSONObject("pull_data")
            ?.optString("stream_data", "") ?: ""
        return core.startsWith("{")
    }

    /** App 分享页 reflow 接口：无需登录/签名，带移动端 UA（对齐 MyDouyin liveReflowAddress） */
    private suspend fun fetchReflowStream(roomId: String, secUid: String): JSONObject? {
        if (roomId.isEmpty()) return null
        val q = StringBuilder("type_id=0&live_id=1&version_code=99.99.99&app_id=1128&room_id=$roomId")
        if (secUid.isNotEmpty()) q.append("&sec_user_id=").append(secUid)
        return try {
            val result = Http.getJson(
                "https://webcast.amemv.com/webcast/room/reflow/info/?$q",
                mapOf("user-agent" to REFLOW_MOBILE_UA)
            )
            if (result.optInt("status_code", -1) != 0) return null
            result.optJSONObject("data")?.optJSONObject("room")?.optJSONObject("stream_url")
        } catch (e: Exception) {
            android.util.Log.w("slive", "抖音 reflow 补流失败：${e.message}")
            null
        }
    }

    /** 若详情无可用流，用 reflow 补 stream_url；返回补流后的详情 */
    private suspend fun enrichStreamFromReflow(detail: LiveRoomDetail, roomId: String, secUid: String): LiveRoomDetail {
        if (detail.status && !hasPlayableStream(detail.extra as? JSONObject) && roomId.isNotEmpty()) {
            fetchReflowStream(roomId, secUid)?.let { stream ->
                if (hasPlayableStream(stream)) {
                    android.util.Log.i("slive", "抖音 enter 无流，已用 reflow 补齐 $roomId")
                    return detail.copy(extra = stream)
                }
            }
        }
        return detail
    }

    /** webcast/room/web/enter 接口（带自定义 Cookie 失败回退，对齐 Flutter _getRoomDataByApi） */
    private suspend fun getRoomDataByApi(webRid: String): JSONObject {
        val result = requestWithCustomCookieFallback(
            request = { cookieValue -> requestRoomDataByApi(webRid, cookieValue) },
            hasData = ::hasWebRoomData,
        )
        val data = result.optJSONObject("data")
            ?: throw CoreError("抖音直播间数据为空，请稍后再试")
        val rooms = data.optJSONArray("data")
        if (rooms == null || rooms.length() == 0) {
            throw CoreError("抖音直播间数据为空，可能是房间不存在、未开播或被风控限制")
        }
        return data
    }

    /** Flutter _hasWebRoomData：data.data 列表非空才算有效 */
    private fun hasWebRoomData(result: JSONObject): Boolean =
        (result.optJSONObject("data")?.optJSONArray("data")?.length() ?: 0) > 0

    private suspend fun requestRoomDataByApi(webRid: String, cookieValue: String): JSONObject {
        val requestHeader = requestHeaders(cookieValue) +
            mapOf("referer" to "https://live.douyin.com/$webRid")
        val uri = "https://live.douyin.com/webcast/room/web/enter/" +
            "?aid=6383&app_name=douyin_web&live_id=1&device_platform=web&language=zh-CN" +
            "&browser_language=zh-CN&browser_platform=Win32&browser_name=Chrome" +
            "&browser_version=130.0.0.0&web_rid=$webRid"
        val requestUrl = JsSignEngine.douyinABogusUrl(context(), uri, DEFAULT_UA)
        return Http.getJson(requestUrl, requestHeader)
    }

    /** 直播间页面 state 数据 */
    private suspend fun getRoomDataByHtml(webRid: String): JSONObject {
        val dyCookie = getWebCookie(webRid)
        val result = Http.getText(
            "https://live.douyin.com/$webRid",
            mapOf(
                "referer" to DEFAULT_REFERER,
                "cookie" to dyCookie,
                "user-agent" to DEFAULT_UA,
            )
        )
        if (result.isBlank()) throw CoreError("抖音直播间页面返回为空，请稍后再试")
        if (!result.contains("\\\"state\\\"")) {
            throw CoreError("抖音直播间页面数据不可用，可能是访问受限或页面结构已变化")
        }
        parseStateFromPage(result)
            ?.let { return it }
        // 旧版页面格式兜底 (state 以 ]\n 结尾的整块 JSON)
        val match = Regex("\\{\\\\\"state\\\\\":\\{\\\\\"appStore.*?\\]\\n").find(result)?.value
            ?: throw CoreError("抖音直播间页面数据解析失败，请稍后再试")
        val str = match.trim()
            .replace("\\\"", "\"")
            .replace("\\\\", "\\")
            .replace("]\\n", "")
        val renderDataJson = JSONObject(str)
        val state = renderDataJson.optJSONObject("state")
            ?: throw CoreError("抖音直播间页面状态数据异常")
        return state
    }

    /**
     * 新版页面 (React Server Components) 的 state 藏在
     * `self.__pace_f.push([1,"e:[\"$\",\"$L13\",null,{\"state\":{...}}])` 的转义字符串里,
     * 结尾不再是 `]\n`, 固定正则会失配. 这里定位 `\"state\":{` 后按转义层做括号配平,
     * 截出完整的 state 对象再反解 (与 python 验证一致).
     */
    private fun parseStateFromPage(page: String): JSONObject? {
        val key = "\\\"state\\\":{"
        val idx = page.indexOf(key)
        if (idx < 0) return null
        val start = idx + key.length - 1 // 指向 state 值的 '{'
        var depth = 0
        var i = start
        while (i < page.length) {
            val c = page[i]
            if (c == '\\') {
                i += 2 // 转义对整体跳过 (\", \\, \n ...)
                continue
            }
            when (c) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) {
                        val raw = page.substring(start, i + 1)
                        return try {
                            // 注意替换顺序: \" -> " 先做, \\ -> \ 后做
                            JSONObject(raw.replace("\\\"", "\"").replace("\\\\", "\\"))
                        } catch (_: Exception) {
                            null
                        }
                    }
                }
            }
            i++
        }
        return null
    }

    // ---------------- 播放信息 ----------------

    override suspend fun getPlayQualities(detail: LiveRoomDetail): List<LivePlayQuality> {
        val qualities = mutableListOf<LivePlayQuality>()
        val streamUrl = detail.extra as? JSONObject ?: return qualities
        val liveCoreData = streamUrl.optJSONObject("live_core_sdk_data") ?: return qualities
        val pullData = liveCoreData.optJSONObject("pull_data") ?: return qualities
        val options = pullData.optJSONObject("options")
        val qualityList = options?.optJSONArray("qualities") ?: return qualities
        val streamData = pullData.optString("stream_data", "")

        if (!streamData.startsWith("{")) {
            val flvList = mutableListOf<String>()
            streamUrl.optJSONObject("flv_pull_url")?.keys()?.forEach { key ->
                streamUrl.optJSONObject("flv_pull_url")?.optString(key, "")?.let { flvList.add(it) }
            }
            val hlsList = mutableListOf<String>()
            streamUrl.optJSONObject("hls_pull_url_map")?.keys()?.forEach { key ->
                streamUrl.optJSONObject("hls_pull_url_map")?.optString(key, "")?.let { hlsList.add(it) }
            }
            for (i in 0 until qualityList.length()) {
                val q = qualityList.getJSONObject(i)
                val level = q.optInt("level", 0)
                val urls = mutableListOf<String>()
                // FLV 是持续推送的单连接，不依赖切片轮询，比 HLS 更抗抖动：FLV 优先，HLS 兜底
                val flvIndex = flvList.size - level
                if (flvIndex in flvList.indices) urls.add(flvList[flvIndex])
                val hlsIndex = hlsList.size - level
                if (hlsIndex in hlsList.indices) urls.add(hlsList[hlsIndex])
                if (urls.isNotEmpty()) {
                    qualities.add(LivePlayQuality(q.optString("name", "未知"), level, urls))
                }
            }
        } else {
            val qualityData = JSONObject(streamData).optJSONObject("data") ?: JSONObject()
            for (i in 0 until qualityList.length()) {
                val q = qualityList.getJSONObject(i)
                val sdkKey = q.optString("sdk_key", "")
                val urls = mutableListOf<String>()
                val main = qualityData.optJSONObject(sdkKey)?.optJSONObject("main")
                // FLV 优先（持续推送，抗 CDN 切片抖动），HLS 兜底；播放器对 FLV 有追帧与卡顿检测
                main?.optString("flv", "")?.takeIf { it.isNotEmpty() }?.let { urls.add(it) }
                main?.optString("hls", "")?.takeIf { it.isNotEmpty() }?.let { urls.add(it) }
                if (urls.isNotEmpty()) {
                    qualities.add(LivePlayQuality(q.optString("name", "未知"), q.optInt("level", 0), urls))
                }
            }
        }
        qualities.sortByDescending { it.sort }
        return qualities
    }

    override suspend fun getPlayUrls(detail: LiveRoomDetail, quality: LivePlayQuality): LivePlayUrl {
        @Suppress("UNCHECKED_CAST")
        val urls = quality.data as? List<String> ?: emptyList()
        return LivePlayUrl(urls = urls.toList())
    }

    /**
     * 开播状态：按 ID 长度只走一条路径；限制并发；遇到 444 后冷却 60 秒不再发请求。
     * 查不到时抛异常（关注页会保留上一次状态），而不是当作「未开播」。
     */
    override suspend fun getLiveStatus(roomId: String): Boolean {
        val targetId = roomId.trim()
        if (targetId.isEmpty()) return false
        checkCooldown()
        return statusGate.withPermit {
            checkCooldown()
            try {
                if (targetId.length <= 16) {
                    getLiveStatusByWebRid(targetId)
                } else {
                    getLiveStatusByRoomId(targetId) ?: throw CoreError("抖音直播状态数据为空")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e is Http.HttpException && e.code == 444) {
                    blockedUntil = System.currentTimeMillis() + COOLDOWN_MS
                    throw CoreError("抖音限制了访问（HTTP 444），请稍后再试", 444)
                }
                getRoomDetail(targetId).status
            }
        }
    }

    private fun checkCooldown() {
        if (System.currentTimeMillis() < blockedUntil) {
            throw CoreError("抖音限制了访问（HTTP 444），请稍后再试", 444)
        }
    }

    private suspend fun getLiveStatusByWebRid(webRid: String): Boolean {
        val result = requestWithCustomCookieFallback(
            request = { cookieValue -> requestRoomDataByApi(webRid, cookieValue) },
            hasData = ::hasWebRoomData,
        )
        val data = result.optJSONObject("data") ?: throw CoreError("抖音直播状态数据为空")
        // room_status != 0 表示已下播（对齐 MyDouyin）
        if (data.optInt("room_status", 0) != 0) return false
        val room = data.optJSONArray("data")?.optJSONObject(0)
            ?: throw CoreError("抖音直播状态数据为空")
        return isDouyinLiveStatus(room)
    }

    /**
     * reflow 接口常见 status=4（未开播/回放态），此时必须用 owner.web_rid 再查一次
     * web/enter 才能拿到真实开播状态 —— 此前直接判 ==2 导致抖音永远显示未开播。
     */
    private suspend fun getLiveStatusByRoomId(roomId: String): Boolean? {
        val result = getRoomDataByRoomId(roomId)
        val room = result.optJSONObject("data")?.optJSONObject("room") ?: return null
        val status = listOf("status", "live_status", "room_status")
            .firstNotNullOfOrNull { key -> parseDouyinStatus(room.opt(key)) }
            ?: return null
        if (status == 4L) {
            val webRid = room.optJSONObject("owner")?.optString("web_rid", "")?.trim().orEmpty()
            if (webRid.isNotEmpty()) return getLiveStatusByWebRid(webRid)
        }
        return status == 2L
    }

    private fun isDouyinLiveStatus(data: JSONObject?): Boolean {
        if (data == null) return false
        for (key in listOf("status", "live_status", "room_status", "status_str")) {
            val parsed = parseDouyinStatus(data.opt(key))
            if (parsed != null) return parsed == 2L
        }
        return false
    }

    /** 状态字段可能是数字、字符串甚至嵌套对象，逐个候选解析（对齐 Flutter _parseDouyinStatus） */
    private fun parseDouyinStatus(value: Any?): Long? = when (value) {
        null -> null
        is Long -> value
        is Int -> value.toLong()
        is Number -> value.toLong()
        is String -> value.trim().toLongOrNull()
        is JSONObject -> listOf("status", "live_status", "room_status")
            .firstNotNullOfOrNull { key -> parseDouyinStatus(value.opt(key)) }
        else -> value.toString().trim().toLongOrNull()
    }

    // ---------------- 分类（移植自 simple_live_core） ----------------

    override suspend fun getCategories(): List<com.slive.core.LiveCategory> {
        val html = Http.getText("https://live.douyin.com/", requestHeaders())
        val renderData = extractCategoryRenderData(html)
        val categoryData = renderData.optJSONArray("categoryData")
            ?: throw CoreError("抖音分类数据解析失败")
        val categories = mutableListOf<com.slive.core.LiveCategory>()
        for (i in 0 until categoryData.length()) {
            val item = categoryData.optJSONObject(i) ?: continue
            val partition = item.optJSONObject("partition") ?: continue
            val id = "${partition.optString("id_str")},${partition.optString("type")}"
            val name = partition.optString("title", "")
            val subs = mutableListOf<com.slive.core.LiveSubCategory>()
            val subPartitions = item.optJSONArray("sub_partition")
            subPartitions?.let { arr ->
                for (j in 0 until arr.length()) {
                    parseSubCategory(arr.optJSONObject(j), id)?.let { subs.add(it) }
                }
            }
            // 首位插入该大分区自身（对齐 Flutter：点进去就是该分区的房间列表）
            subs.add(0, com.slive.core.LiveSubCategory(id = id, name = name, parentId = id))
            categories.add(com.slive.core.LiveCategory(id = id, name = name, children = subs))
        }
        return categories
    }

    /** 递归解析子分区（支持多级嵌套） */
    private fun parseSubCategory(item: JSONObject?, parentId: String): com.slive.core.LiveSubCategory? {
        if (item == null) return null
        val partition = item.optJSONObject("partition") ?: return null
        val id = "${partition.optString("id_str")},${partition.optString("type")}"
        val name = partition.optString("title", "")
        val children = mutableListOf<com.slive.core.LiveSubCategory>()
        val subPartitions = item.optJSONArray("sub_partition")
        subPartitions?.let { arr ->
            for (i in 0 until arr.length()) {
                parseSubCategory(arr.optJSONObject(i), id)?.let { children.add(it) }
            }
        }
        return com.slive.core.LiveSubCategory(id = id, name = name, parentId = parentId, children = children)
    }

    /**
     * 从首页 HTML 里提取 `\"categoryData\":` 后的转义 JSON 数组：
     * 按 字符串/转义/括号深度 状态机扫描出成对的 `[...]`，再反转义解析
     * （对齐 Flutter _extractCategoryRenderData）。
     */
    private fun extractCategoryRenderData(html: String): JSONObject {
        val marker = "\\\"categoryData\\\":"
        val markerIndex = html.indexOf(marker)
        if (markerIndex < 0) throw CoreError("抖音分类数据解析失败")
        val arrayStart = html.indexOf('[', markerIndex)
        if (arrayStart < 0) throw CoreError("抖音分类数据解析失败")
        val sb = StringBuilder()
        var depth = 0
        var inString = false
        var escaped = false
        for (i in arrayStart until html.length) {
            val ch = html[i]
            sb.append(ch)
            when {
                escaped -> escaped = false
                ch == '\\' -> escaped = true
                ch == '"' -> inString = !inString
                inString -> {}
                ch == '[' -> depth++
                ch == ']' -> {
                    depth--
                    if (depth == 0) {
                        val normalized = sb.toString()
                            .replace("\\\"", "\"")
                            .replace("\\/", "/")
                            .replace("\\\\", "\\")
                        return runCatching { JSONObject("{\"categoryData\":$normalized}") }
                            .getOrElse { throw CoreError("抖音分类数据解析失败") }
                    }
                }
            }
        }
        throw CoreError("抖音分类数据解析失败")
    }

    override suspend fun getCategoryRooms(
        category: com.slive.core.LiveSubCategory,
        page: Int,
    ): com.slive.core.LiveCategoryResult {
        val parts = category.id.split(",")
        val partitionId = parts.getOrNull(0)?.trim().orEmpty()
        val partitionType = parts.getOrNull(1)?.trim().orEmpty()
        if (partitionId.isEmpty() || partitionType.isEmpty()) {
            throw CoreError("无效的抖音分区 ID：${category.id}")
        }
        val offset = (page - 1) * 15
        val uri = "https://live.douyin.com/webcast/web/partition/detail/room/v2/" +
            "?aid=6383&app_name=douyin_web&live_id=1&device_platform=web" +
            "&language=zh-CN&enter_from=link_share&cookie_enabled=true" +
            "&screen_width=1980&screen_height=1080&browser_language=zh-CN" +
            "&browser_platform=Win32&browser_name=Chrome&browser_version=130.0.0.0" +
            "&browser_online=true&count=15&offset=$offset" +
            "&partition=${java.net.URLEncoder.encode(partitionId, "UTF-8")}" +
            "&partition_type=${java.net.URLEncoder.encode(partitionType, "UTF-8")}" +
            "&req_from=2"
        val requestUrl = JsSignEngine.douyinABogusUrl(context(), uri, DEFAULT_UA)
        val result = Http.getJson(requestUrl, requestHeaders())

        if (result.optInt("status_code", 0) == 444) {
            throw CoreError("抖音分类接口被限制，请稍后再试")
        }
        val data = result.optJSONObject("data")
        val rooms = data?.optJSONArray("data")
            ?: throw CoreError("抖音分类接口返回异常，可能已触发访问限制")
        val items = mutableListOf<com.slive.core.CategoryRoomItem>()
        for (i in 0 until rooms.length()) {
            val item = rooms.optJSONObject(i) ?: continue
            val room = item.optJSONObject("room") ?: continue
            items.add(
                com.slive.core.CategoryRoomItem(
                    roomId = item.optString("web_rid", ""),
                    title = room.optString("title", ""),
                    cover = room.optJSONObject("cover")
                        ?.optJSONArray("url_list")?.optString(0, "") ?: "",
                    userName = room.optJSONObject("owner")?.optString("nickname", "") ?: "",
                    // display_value 形如 "1.2万"，无法转数字则保持 0（不展示）
                    online = room.optJSONObject("room_view_stats")
                        ?.optString("display_value", "")?.toLongOrNull() ?: 0,
                )
            )
        }
        return com.slive.core.LiveCategoryResult(hasMore = rooms.length() >= 15, items = items)
    }
}
