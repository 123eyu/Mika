package com.wangzan101.mika.miniapp

import android.content.Context
import android.util.Log
import com.wangzan101.mika.core.miniapp.ColType
import com.wangzan101.mika.core.miniapp.ColumnDecl
import com.wangzan101.mika.core.miniapp.LocalMiniAppPort
import com.wangzan101.mika.core.miniapp.MiniAppIndex
import com.wangzan101.mika.core.miniapp.MiniAppManifest
import com.wangzan101.mika.core.miniapp.MiniAppSaver
import com.wangzan101.mika.core.miniapp.MiniAppStore
import com.wangzan101.mika.core.miniapp.Suggestions
import com.wangzan101.mika.core.miniapp.TableDecl
import com.wangzan101.mika.core.model.Author
import com.wangzan101.mika.core.model.Message
import com.wangzan101.mika.core.model.ModelRole
import com.wangzan101.mika.core.model.Part
import com.wangzan101.mika.core.model.Role
import com.wangzan101.mika.memory.MemoryRuntime
import com.wangzan101.mika.settings.FeatureFlags
import com.wangzan101.mika.settings.MikaPause
import com.wangzan101.mika.settings.ProviderStore
import com.wangzan101.mika.settings.modelFor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.time.ZoneId
import java.util.UUID

/**
 * 小应用的运行时，一个进程一份：存储（`files/miniapps/`，系统 SQLite）、唯一的 [MiniAppSaver]、端口。
 * 库连接和动作引擎每次调用现从 [store] 取（回退、存新版本后会换），这里不留。
 * 后面各处接线（能力、索引、入口、数据来源）都先看 [enabled]。
 */
class MiniApps private constructor(context: Context) {
    private val app = context.applicationContext
    private val zone: ZoneId = ZoneId.systemDefault()

    val store = MiniAppStore(File(app.filesDir, ROOT), AndroidSqlOpener, System::currentTimeMillis)

    private val _changes = MutableStateFlow<Map<String, Long>>(emptyMap())

    /** 小应用 id → 数据版本号；打开着的界面看自己那一项变了就刷新。 */
    val changes: StateFlow<Map<String, Long>> = _changes.asStateFlow()

    private val saver = MiniAppSaver(store, WebUiProbe(app), zone)

    val port = LocalMiniAppPort(store, saver, AndroidMiniAppHost(app), zone, ::onSignals)

    /** 同时到的几次信号排队起草：先后两次都按旧登记判断会重复起草。 */
    private val drafting = Mutex()

    init {
        store.onChange = { id -> _changes.update { it + (id to store.dataVersion(id)) } }
    }

    /** 总开关（设置里的「小应用」）。 */
    fun enabled(): Boolean = FeatureFlags.get(app).miniApps()

    /** 把每个小应用库的 WAL 写回主库（备份、导出前）；一个失败不挡别的。 */
    fun checkpointAll() {
        store.list().forEach { e ->
            runCatching { store.db(e.id).checkpoint() }.onFailure { Log.w(TAG, "checkpoint ${e.id} failed", it) }
        }
    }

    /**
     * 开局上下文里的小应用索引（设计稿 §10.2）。关着为 null；[scope] 给了只列那一个；
     * 否则列全部，这次对话绑定了小应用时后面接它的名片。
     */
    fun index(task: String, conversationId: String, scope: String?): String? {
        if (!enabled()) return null
        val now = store.clock()
        if (scope != null) return MiniAppIndex.render(port.list().filter { it.id == scope }, task, now)
        val bound = port.boundTo(conversationId)
        val lines = MiniAppIndex.render(port.list(), task, now, bound = bound) ?: return null
        val card = bound?.let(port::card) ?: return lines
        return "$lines\n\n$card"
    }

    /**
     * 改进信号（设计稿 §11.5）：交出回答之后在后台起草一条建议。暂停着、总开关关着都不做；失败只记日志。
     * 信号里没带用户这次的话，提示里用户的话给空（核心的 [com.wangzan101.mika.core.miniapp.MiniAppPort.signals] 只传 id 和信号）。
     */
    private fun onSignals(id: String, signals: Set<String>) {
        if (signals.isEmpty() || !enabled() || MikaPause.get(app).paused()) return
        MemoryRuntime.of(app).scope.launch(Dispatchers.IO) {
            try {
                drafting.withLock { draft(id, signals) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "drafting a suggestion for $id failed", e)
            }
        }
    }

    /** 该起草的信号一起交给模型一次，只起草一条；那几种信号都记下起草时间。 */
    private suspend fun draft(id: String, signals: Set<String>) {
        val now = store.clock()
        val entry = store.entry(id) ?: return
        val todo = Suggestions.shouldDraft(entry, signals, now)
        if (todo.isEmpty()) return
        val providers = ProviderStore.get(app)
        val model = providers.modelFor(ModelRole.Light) ?: providers.modelFor(ModelRole.Main) ?: return
        val prompt = Suggestions.prompt(store.manifest(id), port.card(id).orEmpty(), todo, userWords = "")
        val reply = withTimeoutOrNull(DRAFT_TIMEOUT_MS) {
            // 提示里已经把名片和用户的话包好了，整段当一条消息发
            model.complete("", listOf(Message(Role.User, listOf(Part.Text(prompt)), Author.Mika)), emptyList())
        } ?: run {
            Log.w(TAG, "drafting a suggestion for $id timed out")
            return
        }
        val text = reply.parts.filterIsInstance<Part.Text>().joinToString("") { it.text }
        val primary = PRIMARY.firstOrNull { it in todo } ?: todo.first()
        val suggestion = Suggestions.parse(text, primary, now, "s-" + UUID.randomUUID().toString().take(8))
            ?: run {
                Log.w(TAG, "the suggestion reply for $id was unusable")
                return
            }
        store.update(id) { e ->
            val added = Suggestions.add(e, suggestion)
            added.copy(drafted = added.drafted + todo.associateWith { maxOf(added.drafted[it] ?: now, now) })
        }
    }

    /** 真机上对 [AndroidSqlOpener] 跑一遍库契约（开发者菜单「小应用库自检」）；返回失败项。 */
    internal fun selfTest(): List<String> = AndroidSqlSelfTest.run(File(app.cacheDir, SELF_TEST_DIR))

    /**
     * 试跑自检：一页带一条 console.error、一个引用了不存在的列的表单、一张没声明 net 却要联网的图，试跑应当正好报这三条。
     * 不符时返回说明（含试跑实际收集到的），符合时为空。
     */
    internal suspend fun probeSelfTest(): List<String> {
        val m = MiniAppManifest(
            name = "Probe self-test",
            tables = mapOf("entries" to TableDecl(mapOf("note" to ColumnDecl(ColType.text)))),
        )
        val page = """
            <!doctype html><html><head><meta charset="utf-8">
            <link rel="stylesheet" href="https://lib.mika.local/1/mika-ui.css">
            <script src="https://lib.mika.local/1/mika-ui.js"></script></head>
            <body><mika-form table="entries" fields="nope"></mika-form>
            <mika-list query="SELECT note FROM entries"></mika-list>
            <img src="https://example.com/probe.png" alt="">
            <script>console.error('$PROBE_MARK');</script></body></html>
        """.trimIndent()
        val got = WebUiProbe(app).probe(m, mapOf(m.ui to page.toByteArray()))
        Log.i(TAG, "probe self-test collected: $got")
        val ok = got.size == 3 && got.any { PROBE_MARK in it } && got.any { "no_column" in it } && got.any { "blocked request" in it }
        return if (ok) emptyList() else listOf("probe: expected the console error, no_column and the blocked request, got $got")
    }

    companion object {
        private const val TAG = "MiniApps"
        private const val ROOT = "miniapps"
        private const val SELF_TEST_DIR = "miniapp-selftest"
        private const val PROBE_MARK = "probe-selftest-marker"
        private const val DRAFT_TIMEOUT_MS = 60_000L

        /** 起草时当起因记下的信号：参数被拒优先于用了只读 SQL。 */
        private val PRIMARY = listOf("rejected_params", "raw_sql")

        @Volatile private var instance: MiniApps? = null

        fun get(context: Context): MiniApps = instance ?: synchronized(this) {
            instance ?: MiniApps(context).also { instance = it }
        }
    }
}
