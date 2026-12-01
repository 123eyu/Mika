package com.wangzan101.mika.miniapp

import android.app.Notification
import android.content.Context
import android.os.Bundle
import android.service.notification.StatusBarNotification
import android.util.Log
import com.wangzan101.mika.core.miniapp.ActionResult
import com.wangzan101.mika.core.miniapp.FeedDecl
import com.wangzan101.mika.core.miniapp.FeedState
import com.wangzan101.mika.core.miniapp.Feeds
import com.wangzan101.mika.core.miniapp.MiniAppEntry
import com.wangzan101.mika.core.miniapp.MiniAppManifest
import com.wangzan101.mika.core.miniapp.MiniAppPort
import com.wangzan101.mika.core.miniapp.NoticeHit
import com.wangzan101.mika.core.model.Author
import com.wangzan101.mika.core.model.Message
import com.wangzan101.mika.core.model.ModelRole
import com.wangzan101.mika.core.model.Part
import com.wangzan101.mika.core.model.Role
import com.wangzan101.mika.settings.MikaPause
import com.wangzan101.mika.settings.ProviderStore
import com.wangzan101.mika.settings.modelFor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.security.MessageDigest
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * 通知数据来源的分发（设计稿 §9.2）：通知监听收到一条，交到这里，在后台一条一条地办——
 * 按包名和正则挑出开着的通知类数据来源 → 取参数（命名组；没取全且写了 ai 时用轻量模型抽一次）→ 经 then 动作写入，
 * 来源记 `feed:<数据来源 id>`，不许 ask_mika。
 *
 * - [apps]：(小应用 id, 当前清单, 登记)；总开关关着时给空。只看 [FeedState.enabled] 的数据来源。
 * - [paused]：「暂停 Mika」期间不写，也不去问模型；这一条不记成办过，恢复后同一条再来照写。
 * - 同一条通知（同一个 key 加同样的正文）只办一次；记最近 [SEEN_MAX] 条，只在内存里。
 * - 通知正文是别的 App 写的：先截到 [MAX_TEXT] 个字；正则按条限时 [matchBudgetMs]（清单里的正则可能灾难性回溯，见 [match]），
 *   超时当没命中；问模型限时 [extractTimeoutMs]，超时、没回、回的不是 JSON 都当没取到，这一条不写。
 *
 * [onPosted] 只把通知放进队列就返回，不挡通知监听的线程；队满时丢最早的（一下子来太多时宁可漏几条，不攒内存）。
 */
class NoticeFeedDispatcher(
    private val apps: () -> List<Triple<String, MiniAppManifest, MiniAppEntry>>,
    private val port: MiniAppPort,
    private val extract: suspend (String) -> String?,
    private val paused: () -> Boolean,
    private val scope: CoroutineScope,
    /** Mika 自己的包名：自己发的通知不算。 */
    private val ownPackage: String? = null,
    private val log: (String) -> Unit = {},
    private val matchBudgetMs: Long = MATCH_BUDGET_MS,
    private val extractTimeoutMs: Long = EXTRACT_TIMEOUT_MS,
) {
    private class Pending(val pkg: String, val key: String, val text: () -> String?)

    private val queue = Channel<Pending>(QUEUE_MAX, BufferOverflow.DROP_OLDEST)

    /** 办过的通知（key + 正文摘要），按先后；只在 [queue] 的那一个协程里读写。 */
    private val seen = LinkedHashSet<String>()

    /** 匹配超过时限的（小应用 id、数据来源 id、正则），这个进程里不再匹配；只在队列协程里读写。 */
    private val tooSlow = HashSet<String>()

    init {
        scope.launch {
            for (p in queue) {
                try {
                    handle(p)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // 一条办坏了不挡后面的
                    log("notice feed failed: ${e.javaClass.simpleName}")
                }
            }
        }
    }

    /** 一条通知：[text] 是标题加换行加正文。 */
    fun onPosted(pkg: String, key: String, text: String) = enqueue(Pending(pkg, key) { text })

    private fun enqueue(p: Pending) {
        if (p.pkg == ownPackage) return
        queue.trySend(p)
    }

    private suspend fun handle(p: Pending) {
        if (paused()) return
        val text = p.text()?.take(MAX_TEXT)?.takeIf { it.isNotBlank() } ?: return
        val mark = p.key + "\u0000" + sha1(text)
        if (mark in seen) return
        var hit = false
        for ((id, manifest, entry) in apps()) {
            val feeds = manifest.feeds.mapNotNull { f ->
                entry.feeds[f.id]?.takeIf { it.enabled && f.on.notification != null }?.let { f to it }
            }
            for (pair in feeds) {
                val h = match(id, pair, p.pkg, text, manifest) ?: continue
                hit = true
                // 问模型要时间，回来时可能已经暂停了
                val full = complete(h, manifest, text) ?: continue
                if (paused()) return
                write(id, full)
            }
        }
        // 暂停中途返回的不记：恢复后同一条再来照写。没有一条数据来源命中的也不记，免得占位
        if (hit) remember(mark)
    }

    /**
     * 一条数据来源对这条通知：正则在 [MATCHERS] 的线程上跑，最多等 [matchBudgetMs]（照真实时间等）；超时当没命中，
     * 并且这条数据来源的这个正则在这个进程里不再拿来匹配——安卓的正则在原生代码里跑，打断不了，超时的那条线程只能扔下不等，
     * 不能让每来一条通知就再扔下一条。改了正则（存了新版本）的照常匹配。
     */
    private fun match(appId: String, pair: Pair<FeedDecl, FeedState>, pkg: String, text: String, manifest: MiniAppManifest): NoticeHit? {
        val slow = appId + "\u0000" + pair.first.id + "\u0000" + pair.first.on.notification?.match
        if (slow in tooSlow) return null
        val task = FutureTask { Feeds.matchNotice(listOf(pair), pkg, text, manifest).firstOrNull() }
        MATCHERS.execute(task)
        return try {
            task.get(matchBudgetMs, TimeUnit.MILLISECONDS)
        } catch (_: TimeoutException) {
            task.cancel(true)
            tooSlow += slow
            log("notice feed ${pair.first.id} of $appId: match ran over ${matchBudgetMs} ms, not used again")
            null
        } catch (e: ExecutionException) {
            log("notice feed ${pair.first.id} of $appId: match failed: ${e.cause?.javaClass?.simpleName}")
            null
        }
    }

    /** 取全了原样给；没取全、写了 ai 时问模型补一次；还是不全为 null。 */
    private suspend fun complete(hit: NoticeHit, manifest: MiniAppManifest, text: String): NoticeHit? {
        if (hit.complete) return hit
        if (!hit.feed.ai) return null
        val action = manifest.actions[hit.feed.then] ?: return null
        val prompt = Feeds.extractPrompt(action, manifest, text)
        val reply = withTimeoutOrNull(extractTimeoutMs) { extract(prompt) } ?: run {
            log("notice feed ${hit.feed.id}: no extraction")
            return null
        }
        val extracted = Feeds.parseExtract(reply) ?: return null
        return Feeds.fillExtracted(hit, extracted, manifest).takeIf { it.complete }
    }

    private suspend fun write(id: String, hit: NoticeHit) {
        when (val r = port.run(id, hit.feed.then, hit.params, "feed:${hit.feed.id}", allowAsk = false)) {
            is ActionResult.Rejected -> log("notice feed ${hit.feed.id} of $id rejected: ${r.code}")
            else -> {}
        }
    }

    private fun sha1(text: String): String =
        MessageDigest.getInstance("SHA-1").digest(text.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

    private fun remember(mark: String) {
        seen.remove(mark)
        seen.add(mark)
        while (seen.size > SEEN_MAX) seen.remove(seen.first())
    }

    companion object {
        /** 通知正文最多看这么多字。 */
        const val MAX_TEXT = 2_000
        /** 一条数据来源的正则对一条通知最多跑多久。 */
        const val MATCH_BUDGET_MS = 250L
        /** 问轻量模型补参数最多等多久。 */
        const val EXTRACT_TIMEOUT_MS = 30_000L
        /** 记住办过的通知条数。 */
        const val SEEN_MAX = 500
        /** 排队等着办的通知最多这么多条。 */
        private const val QUEUE_MAX = 64
        private const val TAG = "MiniAppNotice"

        /**
         * 跑正则的线程：要多少开多少、闲了回收；守护线程、最低优先级，超时被扔下的那条不拦着进程退出，也少抢前台的 CPU。
         */
        private val MATCHERS = ThreadPoolExecutor(0, Int.MAX_VALUE, 30L, TimeUnit.SECONDS, SynchronousQueue()) { r ->
            Thread(r, "miniapp-notice-match").apply {
                isDaemon = true
                priority = Thread.MIN_PRIORITY
            }
        }

        @Volatile private var instance: NoticeFeedDispatcher? = null

        /**
         * 进程里的那一个。建它不读盘（小应用运行时的构造只是摆好对象），读登记、清单、问模型都在后台办的时候才做。
         * 总开关关着、完全退出期间、没有开着的通知类数据来源时 [apps] 给空（设计稿：关掉时通知分发不写）；
         * 只列有开着的数据来源的小应用，别的不读清单。
         */
        fun get(context: Context): NoticeFeedDispatcher = instance ?: synchronized(this) {
            instance ?: run {
                val app = context.applicationContext
                NoticeFeedDispatcher(
                    apps = { feedApps(app) },
                    port = MiniApps.get(app).port,
                    extract = { prompt -> extractWithLightModel(app, prompt) },
                    paused = { MikaPause.get(app).paused() },
                    scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
                    ownPackage = app.packageName,
                    log = { Log.i(TAG, it) },
                )
            }.also { instance = it }
        }

        /**
         * 通知监听转来的一条：自己的通知不看；标题、正文到后台再读。在监听的线程上调，这里只入队，什么错都不往外抛。
         */
        fun post(context: Context, sbn: StatusBarNotification) {
            val pkg = sbn.packageName ?: return
            if (pkg == context.packageName) return
            val extras = sbn.notification?.extras
            get(context).enqueue(Pending(pkg, sbn.key ?: return) { noticeText(extras) })
        }

        /** 标题 + 换行 + 正文（长文优先）；都没有为 null。 */
        internal fun noticeText(title: CharSequence?, big: CharSequence?, text: CharSequence?): String? {
            val body = big?.takeIf { it.isNotBlank() } ?: text
            return listOfNotNull(title, body).map { it.toString().trim() }.filter { it.isNotEmpty() }
                .joinToString("\n").takeIf { it.isNotEmpty() }
        }

        private fun noticeText(extras: Bundle?): String? = extras?.let {
            noticeText(
                it.getCharSequence(Notification.EXTRA_TITLE),
                it.getCharSequence(Notification.EXTRA_BIG_TEXT),
                it.getCharSequence(Notification.EXTRA_TEXT),
            )
        }

        private fun feedApps(app: Context): List<Triple<String, MiniAppManifest, MiniAppEntry>> {
            // 先看记在内存里的「有没有开着的通知类数据来源」（含总开关）：没有就不为每条通知读一遍登记
            if (!NoticeFeedListener.keepBound(app)) return emptyList()
            val store = MiniApps.get(app).store
            return store.list().filter { e -> e.feeds.values.any { it.enabled } }.mapNotNull { e ->
                // 一个小应用的清单读不出来不挡别的
                runCatching { Triple(e.id, store.manifest(e.id), e) }.getOrNull()
            }
        }

        /** 用轻量模型（没配用主模型）抽一次；提示里已经把通知包好了，整段当一条消息发。没配模型为 null。 */
        private suspend fun extractWithLightModel(app: Context, prompt: String): String? {
            val providers = ProviderStore.get(app)
            val model = providers.modelFor(ModelRole.Light) ?: providers.modelFor(ModelRole.Main) ?: return null
            val reply = model.complete("", listOf(Message(Role.User, listOf(Part.Text(prompt)), Author.Mika)), emptyList())
            return reply.parts.filterIsInstance<Part.Text>().joinToString("") { it.text }
        }
    }
}
