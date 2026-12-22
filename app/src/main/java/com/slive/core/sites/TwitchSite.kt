package com.slive.core.sites

import com.slive.core.CategoryRoomItem
import com.slive.core.CoreError
import com.slive.core.Http
import com.slive.core.LiveCategory
import com.slive.core.LiveCategoryResult
import com.slive.core.LivePlayQuality
import com.slive.core.LivePlayUrl
import com.slive.core.LiveRoomDetail
import com.slive.core.LiveSite
import com.slive.core.LiveSubCategory
import com.slive.core.SearchAnchorItem
import com.slive.core.SearchAnchorResult
import com.slive.core.SearchRoomItem
import com.slive.core.SearchRoomResult
import com.slive.danmaku.DanmakuClient
import com.slive.danmaku.TwitchDanmaku
import com.slive.danmaku.TwitchDanmakuArgs
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Twitch。房间号即频道登录名（如 twitch.tv/xxx 中的 xxx）。
 *
 * 使用网页端公开的 GQL 接口与 Client-ID，免登录；接口非官方开放，Twitch 调整后可能需要适配。
 * 中国大陆网络需开启代理/VPN。
 */
class TwitchSite : LiveSite {
    override val id = "twitch"
    override val name = "Twitch直播"

    private val headers = mapOf("Client-ID" to "kimne78kx3ncx6brgo4mv6wki5h1ko")

    /** 接口用游标翻页：记录「查询 + 页码」对应的起始游标 */
    private val cursors = ConcurrentHashMap<String, String>()

    override fun createDanmakuClient(): DanmakuClient = TwitchDanmaku()

    // ---------------- 房间 ----------------

    private suspend fun getUser(login: String): JSONObject {
        val data = gql(
            """query(${'$'}login: String!) {
                user(login: ${'$'}login) {
                    login displayName description profileImageURL(width: 150)
                    broadcastSettings { title }
                    stream { viewersCount previewImageURL game { displayName } }
                }
            }""",
            JSONObject().put("login", login),
        )
        return data.optJSONObject("user") ?: throw CoreError("Twitch 频道不存在：$login")
    }

    override suspend fun getRoomDetail(roomId: String): LiveRoomDetail {
        val login = roomId.trim().lowercase()
        val user = getUser(login)
        val stream = user.optJSONObject("stream")
        val online = stream?.optLong("viewersCount") ?: 0L
        return LiveRoomDetail(
            platform = id,
            roomId = login,
            title = user.optJSONObject("broadcastSettings").str("title"),
            cover = imageUrl(stream.str("previewImageURL"), 640, 360),
            userName = user.str("displayName").ifEmpty { login },
            userAvatar = user.str("profileImageURL"),
            online = online,
            status = stream != null,
            url = "https://www.twitch.tv/$login",
            introduction = user.str("description"),
            danmakuArgs = TwitchDanmakuArgs(login, online),
        )
    }

    override suspend fun getLiveStatus(roomId: String): Boolean =
        getUser(roomId.trim().lowercase()).optJSONObject("stream") != null

    // ---------------- 取流 ----------------

    override suspend fun getPlayQualities(detail: LiveRoomDetail): List<LivePlayQuality> {
        val data = gql(
            """query(${'$'}login: String!) {
                streamPlaybackAccessToken(channelName: ${'$'}login, params: { platform: "site", playerType: "embed" }) {
                    value signature
                }
            }""",
            JSONObject().put("login", detail.roomId),
        )
        val token = data.optJSONObject("streamPlaybackAccessToken")
            ?: throw CoreError("Twitch 播放授权获取失败")
        val url = "https://usher.ttvnw.net/api/v2/channel/hls/${detail.roomId}.m3u8" +
            "?platform=web&p=${(0..999999).random()}" +
            "&allow_source=true&allow_audio_only=true&playlist_include_framerate=true" +
            "&multigroup_video=true&supported_codecs=h264&fast_bread=true" +
            "&sig=${encode(token.str("signature"))}&token=${encode(token.str("value"))}"
        val playlist = network {
            Http.getText(url, mapOf("Referer" to "https://player.twitch.tv", "Origin" to "https://player.twitch.tv"))
        }
        return parsePlaylist(playlist).ifEmpty { throw CoreError("Twitch 未返回可用的清晰度") }
    }

    override suspend fun getPlayUrls(detail: LiveRoomDetail, quality: LivePlayQuality): LivePlayUrl =
        LivePlayUrl(
            urls = listOf(quality.data as String),
            headers = mapOf("Referer" to "https://player.twitch.tv", "Origin" to "https://player.twitch.tv"),
        )

    // ---------------- 搜索 ----------------

    override suspend fun searchRooms(keyword: String, page: Int): SearchRoomResult {
        val (nodes, hasMore) = paged("rooms|$keyword", page) { after ->
            gql(
                """query(${'$'}query: String!, ${'$'}after: Cursor) {
                    searchStreams(userQuery: ${'$'}query, first: 30, after: ${'$'}after) {
                        edges { cursor node { previewImageURL viewersCount broadcaster { login displayName broadcastSettings { title } } } }
                        pageInfo { hasNextPage }
                    }
                }""",
                JSONObject().put("query", keyword).put("after", after),
            ).optJSONObject("searchStreams")
        }
        val items = nodes.mapNotNull { node ->
            val user = node.optJSONObject("broadcaster") ?: return@mapNotNull null
            SearchRoomItem(
                roomId = user.str("login"),
                title = user.optJSONObject("broadcastSettings").str("title"),
                cover = imageUrl(node.str("previewImageURL"), 440, 248),
                userName = user.str("displayName"),
                online = node.optLong("viewersCount"),
            )
        }
        return SearchRoomResult(hasMore, items)
    }

    override suspend fun searchAnchors(keyword: String, page: Int): SearchAnchorResult {
        val (nodes, hasMore) = paged("anchors|$keyword", page) { after ->
            gql(
                """query(${'$'}query: String!, ${'$'}after: Cursor) {
                    searchUsers(userQuery: ${'$'}query, first: 30, after: ${'$'}after) {
                        edges { cursor node { login displayName profileImageURL(width: 150) stream { viewersCount } } }
                        pageInfo { hasNextPage }
                    }
                }""",
                JSONObject().put("query", keyword).put("after", after),
            ).optJSONObject("searchUsers")
        }
        val items = nodes.map { node ->
            SearchAnchorItem(
                roomId = node.str("login"),
                avatar = node.str("profileImageURL"),
                userName = node.str("displayName"),
                liveStatus = node.optJSONObject("stream") != null,
            )
        }
        return SearchAnchorResult(hasMore, items)
    }

    // ---------------- 分类 ----------------

    override suspend fun getCategories(): List<LiveCategory> {
        val data = gql(
            """query { games(first: 100) { edges { node { id displayName } } } }""",
            JSONObject(),
        )
        val games = nodesOf(data.optJSONObject("games")).map {
            LiveSubCategory(id = it.str("id"), name = it.str("displayName"), parentId = "hot")
        }
        return if (games.isEmpty()) emptyList() else listOf(LiveCategory("hot", "热门分类", games))
    }

    override suspend fun getCategoryRooms(category: LiveSubCategory, page: Int): LiveCategoryResult {
        val (nodes, hasMore) = paged("game|${category.id}", page) { after ->
            gql(
                """query(${'$'}id: ID, ${'$'}after: Cursor) {
                    game(id: ${'$'}id) {
                        streams(first: 30, after: ${'$'}after) {
                            edges { cursor node { previewImageURL viewersCount broadcaster { login displayName broadcastSettings { title } } } }
                            pageInfo { hasNextPage }
                        }
                    }
                }""",
                JSONObject().put("id", category.id).put("after", after),
            ).optJSONObject("game")?.optJSONObject("streams")
        }
        val items = nodes.mapNotNull { node ->
            val user = node.optJSONObject("broadcaster") ?: return@mapNotNull null
            CategoryRoomItem(
                roomId = user.str("login"),
                title = user.optJSONObject("broadcastSettings").str("title"),
                cover = imageUrl(node.str("previewImageURL"), 440, 248),
                userName = user.str("displayName"),
                online = node.optLong("viewersCount"),
            )
        }
        return LiveCategoryResult(hasMore, items)
    }

    // ---------------- 通用 ----------------

    private suspend fun paged(
        key: String,
        page: Int,
        fetch: suspend (after: String?) -> JSONObject?,
    ): Pair<List<JSONObject>, Boolean> {
        val after = if (page <= 1) null else cursors["$key|$page"] ?: return emptyList<JSONObject>() to false
        val connection = fetch(after)
        val edges = connection?.optJSONArray("edges")
        val last = edges?.optJSONObject(edges.length() - 1).str("cursor")
        val hasMore = last.isNotEmpty() &&
            connection?.optJSONObject("pageInfo")?.optBoolean("hasNextPage") == true
        if (hasMore) cursors["$key|${page + 1}"] = last
        return nodesOf(connection) to hasMore
    }

    private fun nodesOf(connection: JSONObject?): List<JSONObject> {
        val edges = connection?.optJSONArray("edges") ?: return emptyList()
        return (0 until edges.length()).mapNotNull { edges.optJSONObject(it)?.optJSONObject("node") }
    }

    private suspend fun gql(query: String, variables: JSONObject): JSONObject {
        val body = JSONObject().put("query", query).put("variables", variables).toString()
        val response = network { Http.postJson("https://gql.twitch.tv/gql", body, headers) }
        val data = response.optJSONObject("data")
        val error = response.optJSONArray("errors")?.optJSONObject(0).str("message")
        if (error.isNotEmpty()) throw CoreError("Twitch 接口错误：$error")
        return data ?: throw CoreError("Twitch 接口返回为空")
    }

    private suspend fun <T> network(block: suspend () -> T): T = try {
        block()
    } catch (e: IOException) {
        throw CoreError("无法连接 Twitch，请检查网络（中国大陆需开启代理）")
    }

    private fun encode(value: String) = URLEncoder.encode(value, "UTF-8")
}

/** org.json 的 optString 会把 JSON null 读成 "null"，这里统一返回空串 */
private fun JSONObject?.str(key: String): String =
    if (this == null || isNull(key)) "" else optString(key)

private fun imageUrl(template: String, width: Int, height: Int): String =
    template.replace("{width}", "$width").replace("{height}", "$height")

/** 解析主播放列表，每个视频变体对应一档清晰度（纯音频流忽略） */
internal fun parsePlaylist(playlist: String): List<LivePlayQuality> {
    val lines = playlist.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val result = mutableListOf<LivePlayQuality>()
    lines.forEachIndexed { index, line ->
        if (!line.startsWith("#EXT-X-STREAM-INF:")) return@forEachIndexed
        val url = lines.drop(index + 1).firstOrNull { !it.startsWith("#") } ?: return@forEachIndexed
        val height = Regex("RESOLUTION=\\d+x(\\d+)").find(line)?.groupValues?.get(1)
            ?: return@forEachIndexed
        val fps = Regex("FRAME-RATE=([\\d.]+)").find(line)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
        val bandwidth = Regex("[:,]BANDWIDTH=(\\d+)").find(line)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val source = line.contains("\"chunked\"") || line.contains("(source)")
        val label = "${height}p" + (if (fps > 31) "${Math.round(fps)}" else "") + (if (source) "（原画）" else "")
        result.add(LivePlayQuality(quality = label, sort = bandwidth, data = url))
    }
    return result.sortedByDescending { it.sort }
}
