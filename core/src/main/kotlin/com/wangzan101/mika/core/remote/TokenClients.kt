package com.wangzan101.mika.core.remote

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 凭访问令牌连进来过的一个 AI:[name] 是它自己报的名字(MCP 握手的 clientInfo、命令行的 X-Mika-Client,去掉版本号),没报为空。 */
data class TokenClientInfo(val name: String, val via: RemoteTransport, val firstAt: Long, val lastAt: Long)

/**
 * 凭访问令牌(不是网页版 AI 的授权)连进来的 AI 都记一条,连接 AI 页「已接入的 AI」照着列出来。
 * 同一个名字只记一条,每用一次更新经哪条路、什么时候用过;名字是对方自己报的,只用来让人认出是谁,不参与鉴权。
 * 换访问令牌时 [clearShared]:凭它连的都断了,不再列;经 USB 的用的是另一个令牌,留着。
 * 用过的时间十分钟写一次盘(和网页版 AI 的授权记录一样),界面上的列表每次都更新。
 */
class TokenClients(
    private val load: () -> String? = { null },
    private val save: (String) -> Unit = {},
    private val clock: () -> Long = System::currentTimeMillis,
) {
    @Serializable private data class Entry(val name: String, val via: String, val firstAt: Long, val lastAt: Long)
    @Serializable private data class Stored(val clients: List<Entry> = emptyList())

    private val map = LinkedHashMap<String, Entry>()
    private var lastSaved = 0L
    private val mutable = MutableStateFlow<List<TokenClientInfo>>(emptyList())
    /** 最近用过的在前。 */
    val clients: StateFlow<List<TokenClientInfo>> = mutable.asStateFlow()

    init {
        runCatching { load()?.let { json.decodeFromString<Stored>(it) } }.getOrNull()?.clients?.forEach { map[it.name] = it }
        publish()
    }

    @Synchronized fun seen(rawName: String?, via: RemoteTransport) {
        val name = normalize(rawName)
        val now = clock()
        val old = map[name]
        map[name] = Entry(name, via.name, old?.firstAt ?: now, now)
        // 新来的、换了路的马上存;只是又用了一次的十分钟存一次
        if (old == null || old.via != via.name || now - lastSaved > SAVE_EVERY_MS) persist(now) else publish()
    }

    /** 换了访问令牌:凭它连的都断了。经 USB 的用的是 USB 那个令牌,还连得上,留着。 */
    @Synchronized fun clearShared() {
        if (map.entries.removeAll { it.value.via != RemoteTransport.Usb.name }) persist(clock())
    }

    private fun persist(now: Long) {
        lastSaved = now
        runCatching { save(json.encodeToString(Stored.serializer(), Stored(map.values.toList()))) }
        publish()
    }

    private fun publish() {
        mutable.value = map.values.sortedByDescending { it.lastAt }.map {
            TokenClientInfo(it.name, runCatching { RemoteTransport.valueOf(it.via) }.getOrDefault(RemoteTransport.Network), it.firstAt, it.lastAt)
        }
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        private const val SAVE_EVERY_MS = 10 * 60_000L

        /** 「claude-code/2.1」「mika-cli/0.1.62」这类写法去掉版本号;名字长度有上限,没报为空。 */
        fun normalize(raw: String?): String = raw?.trim()?.substringBefore('/')?.trim()?.take(64).orEmpty()
    }
}
