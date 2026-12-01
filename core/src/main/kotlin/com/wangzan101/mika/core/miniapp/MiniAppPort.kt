package com.wangzan101.mika.core.miniapp

import kotlinx.serialization.json.JsonObject
import java.io.File

/**
 * 开局索引里的一个小应用（设计稿 §10.2）：[tables] 是各表行数，[foreign] 为 true 时说明是别人写的（导入、目录）。
 */
data class IndexApp(
    val id: String,
    val name: String,
    val forMika: String,
    val tables: Map<String, Int>,
    val usedMs: Long,
    val updatedMs: Long,
    val foreign: Boolean,
)

/**
 * 端口自己办不了、要宿主（App）办的事。核心只认这个接口，App 侧实现；测试里用假的。
 */
interface MiniAppHost {
    /** 「暂停 Mika」开着：ask_mika、ai、script 都不跑（设计稿 §13）。 */
    fun paused(): Boolean

    /** 这台手机能不能跑脚本动作（沙箱装好、是 arm64）。 */
    fun scriptsAvailable(): Boolean

    /** 把 [goal] 派给 Mika 当一个用户在场的任务；返回「已派出」的说明。 */
    suspend fun askMika(appId: String, goal: String): String

    /** 调一次轻量模型（没配用主模型）；返回模型原文。 */
    suspend fun ai(appId: String, prompt: String): String

    /** 在这个小应用的沙箱工作区里跑 [file]，[input] 是输入 JSON；返回标准输出全文，失败抛异常。 */
    suspend fun script(appId: String, file: File, input: String): String
}

/**
 * 所有调用方（模型工具、界面的桥、MCP、数据来源）用小应用都经这里。
 * 找不到小应用时：读的返回 null，动作返回 `Rejected("no_app", …)`。
 */
interface MiniAppPort {
    /** 全部小应用，每个一项（开局索引、列表）。 */
    fun list(): List<IndexApp>

    /** 小应用的「名片」（[MiniAppCard]）；没有这个小应用为 null。 */
    fun card(id: String): String?

    /** 当前版本里一个文件的全文（含 app.json）；没有为 null。 */
    fun file(id: String, path: String): String?

    /**
     * 跑一个声明的 query/aggregate 动作（[action]），或一条只读 SQL（[sql]），二选一。
     * [forModel] 时最多 50 行，否则 1,000 行；[ActionResult.Rows.total] 是不截断时的行数。
     * 用 [sql] 时 [params] 只能是空的，或 `{"args":[…]}` 依次填 SQL 里的 `?`。
     */
    fun query(id: String, action: String?, sql: String?, params: JsonObject, forModel: Boolean): ActionResult

    /**
     * 跑一个声明的动作；写入的来源记 [source]。ask_mika、ai、script 也在这里办完；
     * [allowAsk] 为 false（调用方就是 Mika）时 ask_mika 被拒。
     */
    suspend fun run(id: String, action: String, params: JsonObject, source: String, allowAsk: Boolean): ActionResult

    /** 按撤销编号撤销一批。 */
    fun undo(id: String, batch: Long, source: String): ActionResult

    /**
     * 插入了 [table] 里第 [row] 行的那一批（变化记录里最新的一次插入，撤销放回的也算）；
     * 界面上按行「撤销这条」靠它找撤销编号。变化记录里没有（超过 30 天被清掉、行是迁移带来的）或没有这个小应用为 null。
     */
    fun batchOf(id: String, table: String, row: Long): Long?

    /** 新建或存新版本（设计稿 §11）。 */
    suspend fun save(req: SaveRequest): SaveOutcome

    /** 绑定了这个对话的小应用；绑了几个时取最近建立或最近绑上的。 */
    fun boundTo(conversationId: String): String?

    /** 一次任务里这个小应用出现的改进信号（设计稿 §11.5），交给起草建议的一方。 */
    fun signals(id: String, signals: Set<String>)
}
