package com.slive.danmaku

import com.slive.core.DanmakuMessage
import com.slive.core.Http
import com.slive.core.PlatformIdentity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.json.JSONTokener

/**
 * 快手弹幕启动参数（对齐 simple_live / pure_live 现行 KuaishouDanmakuArgs）。
 * 快手弹幕已改为移动端评论 feed 轮询：匿名可用，只需本场 liveStreamId，
 * 不再需要桌面 WebSocket 的 token / websocketUrls / pageId（那些需要浏览器签名，匿名拿不到）。
 */
class KuaishouDanmakuArgs(
    val liveStreamId: String,
    val cookie: String = "",
)

/** feed 的 result 不是 1：本次请求失败，不换备用地址 */
private class KuaishouFeedRejected(val result: Int?) : Exception("快手 feed result=$result")

/** 一次 feed 回答的解析结果 */
private class KuaishouFeedBatch(
    val cursor: String,
    val pullDelayMs: Long,
    val onlineViewers: Long?,
    val messages: List<DanmakuMessage>,
)

/**
 * 快手弹幕：移动端评论 feed 轮询（HTTP），无 WebSocket、无心跳、无需登录/签名。
 *
 * 链路（对齐 simple_live_core / pure_live 的 kuaishou_danmaku.dart）：
 *  GET https://livev.m.chenzhongtech.com/wap/live/feed?liveStreamId=<id>[&cursor=<c>]
 *  主地址拿不到可用回答则换 https://m.gifshow.com/wap/live/feed
 *  响应是「装着 JSON 的 JSON 字符串」，最多解 3 层；外层 data 取内层；
 *  result==1 才算成功；liveStreamFeeds[] 里 type=comment 的 content 是弹幕；
 *  按 pullCycleSeconds（限制 1–10s，缺省 3s）带 cursor 轮询。
 */
class KuaishouDanmaku : DanmakuClient {

    private var onMessage: ((DanmakuMessage) -> Unit)? = null
    private var onClose: ((String) -> Unit)? = null
    private var scope: CoroutineScope? = null
    private var cursor: String = ""
    private var firstChatReported = false

    override fun start(args: Any?, onMessage: (DanmakuMessage) -> Unit, onClose: (String) -> Unit) {
        this.onMessage = onMessage
        this.onClose = onClose
        val a = args as? KuaishouDanmakuArgs
        if (a == null || a.liveStreamId.isBlank()) {
            onClose("快手弹幕缺少 liveStreamId")
            return
        }
        scope?.cancel()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        cursor = ""
        firstChatReported = false
        scope?.launch { run(a) }
    }

    override fun stop() {
        scope?.cancel()
        scope = null
        onMessage = null
        onClose = null
    }

    private suspend fun run(a: KuaishouDanmakuArgs) {
        var batch: KuaishouFeedBatch? = null
        var lastError: Exception? = null
        // 首次拉取最多 3 次（0 / 600ms / 1400ms），都失败才判定连接失败
        for (attempt in 0..2) {
            if (attempt > 0) delay(if (attempt == 1) 600L else 1400L)
            try {
                batch = fetch(a)
                break
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
            }
        }
        val first = batch ?: run {
            onClose?.invoke("快手弹幕连接失败：${lastError?.message ?: "未知错误"}")
            return
        }
        report(first)
        var wait = first.pullDelayMs
        var failures = 0
        while (currentCoroutineContext().isActive) {
            delay(wait)
            try {
                val next = fetch(a)
                failures = 0
                report(next)
                wait = next.pullDelayMs
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                failures++
                if (failures > MAX_FAILURES) {
                    onClose?.invoke("快手弹幕重连超过最大次数：${e.message ?: ""}")
                    return
                }
                // 失败退避 1,2,4,8,8… 秒
                wait = (1L shl (failures - 1).coerceAtMost(3)) * 1000L
            }
        }
    }

    /** 主地址失败换备用地址；被拒（result != 1）不换。返回前更新 cursor。 */
    private suspend fun fetch(a: KuaishouDanmakuArgs): KuaishouFeedBatch {
        var lastError: Exception? = null
        for (endpoint in ENDPOINTS) {
            try {
                val url = buildUrl(endpoint, a.liveStreamId, cursor)
                val resp = Http.getTextWithHeaders(url, headers(a.cookie))
                if (resp.code !in 200..299 || resp.body.isBlank()) {
                    lastError = Http.HttpException(resp.code, "HTTP ${resp.code} 或空响应")
                    continue
                }
                val batch = parsePayload(resp.body)
                if (batch.cursor.isNotEmpty()) cursor = batch.cursor
                return batch
            } catch (e: KuaishouFeedRejected) {
                // 被拒是有效回答，不换备用地址
                throw e
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: Exception("快手 feed 请求失败")
    }

    private fun report(batch: KuaishouFeedBatch) {
        batch.onlineViewers?.let { online ->
            if (online > 0) onMessage?.invoke(
                DanmakuMessage(DanmakuMessage.TYPE_ONLINE, "", "", 0L, online)
            )
        }
        for (msg in batch.messages) {
            onMessage?.invoke(msg)
            if (!firstChatReported) {
                firstChatReported = true
                android.util.Log.i(TAG, "快手弹幕已开始接收")
            }
        }
    }

    private fun buildUrl(endpoint: String, liveStreamId: String, cursor: String): String {
        val q = if (cursor.isEmpty()) "" else "&cursor=${java.net.URLEncoder.encode(cursor, "UTF-8")}"
        return "$endpoint?liveStreamId=${java.net.URLEncoder.encode(liveStreamId, "UTF-8")}$q"
    }

    private fun headers(cookie: String): Map<String, String> = buildMap {
        put("User-Agent", PlatformIdentity.KUAISHOU_FEED_UA)
        put("Accept", "application/json, text/plain, */*")
        put("Referer", "https://livev.m.chenzhongtech.com/")
        if (cookie.trim().isNotEmpty()) put("cookie", cookie.trim())
    }

    /** 解析多层 JSON：字符串反复 decode 至多 3 次，取 data 外壳，校验 result */
    private fun parsePayload(text: String): KuaishouFeedBatch {
        var value: Any? = text
        for (i in 0..3) {
            if (value is String) value = runCatching { JSONTokener(value as String).nextValue() }.getOrNull()
            else break
        }
        if (value is JSONObject && value.opt("data") is JSONObject) {
            value = value.optJSONObject("data")
        }
        if (value !is JSONObject) throw IllegalArgumentException("快手 feed 结构异常")
        val result = asInt(value.opt("result"))
        if (result != 1) throw KuaishouFeedRejected(result)

        val cursor = value.optString("cursor", "")
        val cycle = asInt(value.opt("pullCycleSeconds")) ?: DEFAULT_PULL_SECONDS
        val pullDelay = cycle.coerceIn(1, 10) * 1000L

        val watching = value.optString("currentWatchingCount", "").trim()
        val online = if (watching.isEmpty()) null else parseAudienceNumber(watching)

        val messages = mutableListOf<DanmakuMessage>()
        val feeds = value.optJSONArray("liveStreamFeeds")
        if (feeds != null) {
            for (i in 0 until feeds.length()) {
                val feed = feeds.optJSONObject(i) ?: continue
                val type = feed.optString("type", "").trim().lowercase()
                if (type != "comment") continue
                val content = feed.optString("content", "").trim()
                if (content.isEmpty()) continue
                val author = feed.optJSONObject("author")
                val userName = author?.optString("userName", "")?.trim()?.takeIf { it.isNotEmpty() }
                    ?: "快手用户"
                messages.add(
                    DanmakuMessage(DanmakuMessage.TYPE_CHAT, userName, content, 0L)
                )
            }
        }
        return KuaishouFeedBatch(cursor, pullDelay, online, messages)
    }

    /** 数字、文字 "1"、1.0 都算 1 */
    private fun asInt(v: Any?): Int? = when (v) {
        is Number -> v.toInt()
        is String -> v.toIntOrNull()
        else -> null
    }

    /** 5.6w / 1.2万 / 1,234 → Long */
    private fun parseAudienceNumber(raw: String): Long {
        val text = raw.trim()
        if (text.isEmpty()) return 0
        val wan = text.contains("万") || text.contains("w", ignoreCase = true)
        val value = text.replace("万", "").replace("w", "", ignoreCase = true)
            .replace(",", "").toDoubleOrNull() ?: return 0
        return (if (wan) value * 10000 else value).toLong()
    }

    companion object {
        private const val TAG = "slive"
        private val ENDPOINTS = listOf(
            "https://livev.m.chenzhongtech.com/wap/live/feed",
            "https://m.gifshow.com/wap/live/feed",
        )
        private const val DEFAULT_PULL_SECONDS = 3
        private const val MAX_FAILURES = 8
    }
}
