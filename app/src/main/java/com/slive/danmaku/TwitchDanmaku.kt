package com.slive.danmaku

import com.slive.core.DanmakuMessage
import okio.ByteString

class TwitchDanmakuArgs(val login: String, val online: Long)

/** Twitch 聊天：匿名身份连接 IRC over WebSocket，只读。 */
class TwitchDanmaku : BaseDanmaku() {

    override var heartbeatIntervalMs: Long = 60_000
    private val args: TwitchDanmakuArgs? get() = startArgs as? TwitchDanmakuArgs

    override suspend fun buildUrls(): List<String> =
        if (args == null) emptyList() else listOf("wss://irc-ws.chat.twitch.tv:443")

    override fun onOpen() {
        val a = args ?: return
        sendText("CAP REQ :twitch.tv/tags")
        sendText("NICK justinfan${(10000..99999).random()}")
        sendText("JOIN #${a.login}")
        // 聊天协议不带在线人数，用进房时的观看人数
        onMessage?.invoke(DanmakuMessage(DanmakuMessage.TYPE_ONLINE, "", "", 0, a.online))
    }

    override fun heartbeat() {
        sendText("PING")
    }

    override fun onMessageInternal(bytes: ByteString) {
        bytes.utf8().split("\r\n").forEach { line ->
            if (line.startsWith("PING")) {
                sendText("PONG :tmi.twitch.tv")
            } else {
                parseTwitchChat(line)?.let {
                    onChatReceived()
                    onMessage?.invoke(it)
                }
            }
        }
    }
}

/** 解析一行 PRIVMSG：`@tags :nick!user@host PRIVMSG #channel :内容`，其他指令返回 null */
internal fun parseTwitchChat(line: String): DanmakuMessage? {
    val match = Regex("^(?:@(\\S+) )?:([^! ]+)!\\S+ PRIVMSG #\\S+ :(.*)$").find(line) ?: return null
    val (rawTags, nick, rawText) = match.destructured
    val tags = rawTags.split(';').associate { it.substringBefore('=') to it.substringAfter('=', "") }
    // /me 消息带 CTCP ACTION 包装
    val text = rawText.removePrefix("\u0001ACTION ").removeSuffix("\u0001")
    if (text.isBlank()) return null
    return DanmakuMessage(
        type = DanmakuMessage.TYPE_CHAT,
        userName = tags["display-name"].orEmpty().ifEmpty { nick },
        message = text,
        color = tags["color"].orEmpty().removePrefix("#").toLongOrNull(16) ?: 0L,
    )
}
