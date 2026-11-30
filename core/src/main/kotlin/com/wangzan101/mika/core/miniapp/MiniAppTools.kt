package com.wangzan101.mika.core.miniapp

import com.wangzan101.mika.core.model.TokenEstimate
import com.wangzan101.mika.core.prompt.Feedback
import com.wangzan101.mika.core.prompt.Prompts
import com.wangzan101.mika.core.screen.observation.Untrusted
import com.wangzan101.mika.core.tool.AgentTool
import com.wangzan101.mika.core.tool.ArgError
import com.wangzan101.mika.core.tool.Args
import com.wangzan101.mika.core.tool.Concurrency
import com.wangzan101.mika.core.tool.Entry
import com.wangzan101.mika.core.tool.Risk
import com.wangzan101.mika.core.tool.ToolContext
import com.wangzan101.mika.core.tool.ToolDef
import com.wangzan101.mika.core.tool.ToolExecution
import com.wangzan101.mika.core.tool.Verb
import com.wangzan101.mika.core.tool.bool
import com.wangzan101.mika.core.tool.fail
import com.wangzan101.mika.core.tool.int
import com.wangzan101.mika.core.tool.obj
import com.wangzan101.mika.core.tool.objArray
import com.wangzan101.mika.core.tool.ok
import com.wangzan101.mika.core.tool.str
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

internal object MiniAppGroup {
    val tools: List<AgentTool> = listOf(MiniAppOpen, MiniAppQuery, MiniAppRun, MiniAppUndo, MiniAppSave)
}

/** 读一个包内文件时最多给这么多 token，超出截断并说明。 */
private const val FILE_MAX_TOKENS = 8_000
/** 给模型的查询结果：最多 50 行、约 2,000 token（设计稿 §7.2）。 */
private const val QUERY_MAX_ROWS = 50
private const val QUERY_MAX_TOKENS = 2_000
/** 开局索引、列表里 forMika 截到这么多字（设计稿 §10.2）。 */
private const val FOR_MIKA_CHARS = 60

private const val ID_DESC = "Mini app id, e.g. ledger-3f9a (from miniapp_open without id)."

/** 列出全部、读名片、读一个文件；入口，调用后展开这一组。 */
internal object MiniAppOpen : AgentTool {
    override val capability: String get() = MINIAPP
    override val verb = Verb.MiniAppOpen
    override val label = "打开小应用"
    override val risk = Risk.Read
    override val offScreen = true
    override val concurrency = Concurrency.ParallelSafe
    override val entry = Entry.Opens
    override val def = ToolDef("miniapp_open",
        Prompts.tool("miniapp_open"),
        mapOf(
            "id" to str("$ID_DESC Leave out to list all mini apps."),
            "file" to str("Path of one file in the app to read in full, e.g. ui/index.html or app.json. Needs id."),
        ))

    override fun available(ctx: ToolContext) = ctx[MiniAppCapability.KEY] != null

    override suspend fun execute(a: Args, ctx: ToolContext): ToolExecution {
        val cap = ctx[MiniAppCapability.KEY]!!
        val id = a.str("id", max = 80)
        val file = a.str("file", max = 200)
        if (id == null) {
            if (file != null) throw ArgError("file", "needs id")
            val apps = cap.port.list().also(cap::remember).filter { cap.spec.miniappScope == null || it.id == cap.spec.miniappScope }
            return ok {
                put("count", apps.size)
                put("apps", apps.joinToString("\n", transform = ::line))
                if (apps.isEmpty()) put("note", Feedback["miniapp.none"])
            }
        }
        outOfScope(cap, id)?.let { return it }
        if (file == null) {
            val card = cap.port.card(id) ?: return noApp(id)
            return ok { put("id", id); put("card", foreign(cap, id, card)) }
        }
        val text = cap.port.file(id, file) ?: return if (cap.port.card(id) == null) noApp(id)
        else fail("miniapp_no_file", Feedback.format("miniapp.no_file", "id" to id, "path" to file))
        val shown = clip(text)
        return ok {
            put("id", id)
            put("path", file)
            put("content", foreign(cap, id, shown))
            put("truncated", shown.length < text.length)
            if (shown.length < text.length) put("note", Feedback.format("miniapp.file_truncated", "shown" to shown.length, "total" to text.length))
        }
    }

    override fun logTarget(o: JsonObject, r: ToolExecution, ctx: ToolContext): String? = (o["id"] as? JsonPrimitive)?.content

    /**
     * 一个小应用一行：id · 名字 · forMika（截短）· 各表行数。
     * 别人写的标 imported，名字和 forMika 挪到下面套上不可信标记（设计稿 §4）。
     */
    private fun line(app: IndexApp): String {
        val forMika = app.forMika.takeIf { it.isNotBlank() }?.let { if (it.length > FOR_MIKA_CHARS) it.take(FOR_MIKA_CHARS) + "…" else it }
        val tables = app.tables.entries.joinToString(", ") { (t, n) -> "$t $n" }.takeIf { it.isNotEmpty() }
        if (!app.foreign) return listOfNotNull(app.id, app.name, forMika, tables).joinToString(" · ")
        return listOfNotNull(app.id, tables, "imported").joinToString(" · ") + "\n" +
            Untrusted.wrap(listOfNotNull(app.name, forMika).joinToString(" · "), "miniapp:${app.id}")
    }

    /** 别人写的小应用，它的名片、文件原文套上不可信标记；自己的原样给。 */
    private fun foreign(cap: MiniAppCapability, id: String, text: String): String =
        if (cap.foreign(id)) Untrusted.wrap(text, "miniapp:$id") else text

    /** 超过 [FILE_MAX_TOKENS] 时截到放得下的前一段（不劈开代理对）。 */
    private fun clip(text: String): String {
        val tokens = TokenEstimate.of(text)
        if (tokens <= FILE_MAX_TOKENS) return text
        var cut = (text.length.toLong() * FILE_MAX_TOKENS / tokens).toInt()
        while (cut > 0 && TokenEstimate.of(text.substring(0, cut)) > FILE_MAX_TOKENS) cut = cut * 9 / 10
        if (cut > 0 && text[cut - 1].isHighSurrogate()) cut--
        return text.substring(0, cut)
    }
}

/** 跑声明的 query/aggregate 动作，或一条只读 SQL；结果是不可信的紧凑表格。 */
internal object MiniAppQuery : AgentTool {
    override val capability: String get() = MINIAPP
    override val verb = Verb.MiniAppQuery
    override val label = "查小应用"
    override val risk = Risk.Read
    override val offScreen = true
    override val concurrency = Concurrency.ParallelSafe
    override val def = ToolDef("miniapp_query",
        Prompts.tool("miniapp_query"),
        mapOf(
            "id" to str(ID_DESC),
            "action" to str("A declared query or aggregate action. Give action or sql, not both."),
            "sql" to str("One read-only SELECT (or WITH … SELECT) on this app's tables. Give action or sql, not both."),
            "params" to obj("With action: the action's filter parameters. With sql: {\"args\": [values for each ?]}."),
        ), listOf("id"))

    override fun available(ctx: ToolContext) = ctx[MiniAppCapability.KEY] != null

    override suspend fun execute(a: Args, ctx: ToolContext): ToolExecution {
        val cap = ctx[MiniAppCapability.KEY]!!
        val id = a.str("id", max = 80)!!
        val action = a.str("action", max = 40)
        val sql = a.str("sql", max = 4_000)
        if ((action == null) == (sql == null)) throw ArgError("action", "give either action or sql")
        val params = a.obj("params") ?: JsonObject(emptyMap())
        outOfScope(cap, id)?.let { return it }
        if (sql != null) cap.note(id, "raw_sql")
        return when (val r = cap.port.query(id, action, sql, params, forModel = true)) {
            is ActionResult.Rows -> rows(id, r)
            is ActionResult.Rejected -> rejected(id, r)
            else -> error("query returned $r")
        }
    }

    override fun logTarget(o: JsonObject, r: ToolExecution, ctx: ToolContext): String? = (o["id"] as? JsonPrimitive)?.content
}

/** 跑一个声明的动作；写了的返回撤销编号。 */
internal object MiniAppRun : AgentTool {
    override val capability: String get() = MINIAPP
    override val verb = Verb.MiniAppRun
    override val label = "用小应用"
    override val risk = Risk.Write
    override val offScreen = true
    override val logged = true
    override val def = ToolDef("miniapp_run",
        Prompts.tool("miniapp_run"),
        mapOf(
            "id" to str(ID_DESC),
            "action" to str("Name of a declared action, as listed in the app's card."),
            "params" to obj("The action's parameters by name, e.g. {\"amount\": 30, \"note\": \"lunch\"}. Money in yuan."),
        ), listOf("id", "action"))

    override fun available(ctx: ToolContext) = ctx[MiniAppCapability.KEY] != null && ctx.config.runSpec?.readOnly != true

    override suspend fun execute(a: Args, ctx: ToolContext): ToolExecution {
        val cap = ctx[MiniAppCapability.KEY]!!
        val id = a.str("id", max = 80)!!
        val action = a.str("action", max = 40)!!
        val params = a.obj("params") ?: JsonObject(emptyMap())
        outOfScope(cap, id)?.let { return it }
        val r = cap.port.run(id, action, params, "mika:${cap.spec.id.value}", allowAsk = false)
        if (r is ActionResult.Rejected && r.code == "bad_params") cap.note(id, "rejected_params")
        return outcome(cap, id, r)
    }

    override fun logTarget(o: JsonObject, r: ToolExecution, ctx: ToolContext): String? = target(o)
}

/** 按撤销编号撤销一批；撤销本身也是一批。 */
internal object MiniAppUndo : AgentTool {
    override val capability: String get() = MINIAPP
    override val verb = Verb.MiniAppUndo
    override val label = "撤销小应用里的改动"
    override val risk = Risk.Write
    override val offScreen = true
    override val logged = true
    override val def = ToolDef("miniapp_undo",
        Prompts.tool("miniapp_undo"),
        mapOf(
            "id" to str(ID_DESC),
            "batch" to int("Undo number (batch) returned by the write to undo.", 1),
        ), listOf("id", "batch"))

    override fun available(ctx: ToolContext) = ctx[MiniAppCapability.KEY] != null && ctx.config.runSpec?.readOnly != true

    override suspend fun execute(a: Args, ctx: ToolContext): ToolExecution {
        val cap = ctx[MiniAppCapability.KEY]!!
        val id = a.str("id", max = 80)!!
        val batch = a.int("batch", 1, Int.MAX_VALUE)!!
        outOfScope(cap, id)?.let { return it }
        return outcome(cap, id, cap.port.undo(id, batch.toLong(), "mika:${cap.spec.id.value}"))
    }

    override fun logTarget(o: JsonObject, r: ToolExecution, ctx: ToolContext): String? = target(o)
}

/** 新建小应用，或给已有的存一个新版本（设计稿 §11）；数据来源的 Run 里不提供。 */
internal object MiniAppSave : AgentTool {
    override val capability: String get() = MINIAPP
    override val verb = Verb.MiniAppSave
    override val label = "保存小应用"
    override val risk = Risk.Write
    override val offScreen = true
    override val logged = true
    override val def = ToolDef("miniapp_save",
        Prompts.tool("miniapp_save"),
        mapOf(
            "id" to str("Id of the mini app to change. Leave out to create a new one."),
            "baseVersion" to int("The version you opened (from the card); required when changing an app.", 1),
            "manifest" to obj("The whole app.json manifest. Required when creating; when changing, give this or manifestPatch."),
            "manifestPatch" to objArray("JSON Patch ops (add, replace, remove, move) on the opened app.json.", 200),
            "files" to objArray("File changes: {path, content} for a new or rewritten file, {path, edits: [{find, replace, expect}]} for find-and-replace, {path, delete: true}.", 200),
            "note" to str("One line saying what changed, shown in the version list."),
            "confirmDestructive" to bool("true only after the user agreed (via ask_user) to the data loss the previous save reported."),
        ), listOf("note"))

    override fun available(ctx: ToolContext): Boolean {
        val cap = ctx[MiniAppCapability.KEY] ?: return false
        return ctx.config.runSpec?.readOnly != true && cap.spec.miniappScope == null
    }

    override suspend fun execute(a: Args, ctx: ToolContext): ToolExecution {
        val cap = ctx[MiniAppCapability.KEY]!!
        val req = SaveRequest(
            id = a.str("id", max = 80),
            baseVersion = a.int("baseVersion", 1, Int.MAX_VALUE),
            manifest = a.obj("manifest"),
            manifestPatch = a.arr("manifestPatch"),
            files = a.arr("files")?.let(::fileChanges).orEmpty(),
            note = a.str("note", max = 500)!!,
            confirmDestructive = a.bool("confirmDestructive", false),
            conversationId = cap.spec.threadId,
        )
        return when (val r = cap.port.save(req)) {
            is SaveOutcome.Saved -> ok {
                put("id", r.entry.id)
                put("app", r.entry.name)
                put("version", r.entry.version)
                put("created", r.created)
                if (r.steps.isNotEmpty()) putJsonArray("steps") { r.steps.forEach { add(JsonPrimitive(it)) } }
                // 界面按这一项在回答下面画出小应用卡片
                put("card", "miniapp:${r.entry.id}")
            }.also { cap.named(r.entry.id, r.entry.name, foreign = r.entry.origin != AppOrigin.Own) }
            is SaveOutcome.NeedsConfirm -> fail("miniapp_needs_confirm", Feedback.format("miniapp.needs_confirm",
                "items" to r.destructive.joinToString("\n") { Feedback.format("miniapp.destructive_item", "what" to it.what, "rows" to it.rowsWithValue) }))
            is SaveOutcome.Invalid -> fail("miniapp_invalid", Feedback.format("miniapp.invalid", "issues" to items(r.issues)))
            is SaveOutcome.Conflict -> fail("miniapp_conflict", Feedback.format("miniapp.conflict", "current" to r.current))
            is SaveOutcome.ProbeFailed -> fail("miniapp_probe_failed", Feedback.format("miniapp.probe_failed", "errors" to items(r.errors)))
        }
    }

    override fun logTarget(o: JsonObject, r: ToolExecution, ctx: ToolContext): String? =
        target(o) ?: (r.content["id"] as? JsonPrimitive)?.content

    /** files 的每一项按 [FileChange] 读；写错了字段名、类型时点名是第几项。 */
    private fun fileChanges(arr: JsonArray): List<FileChange> = arr.mapIndexed { i, e ->
        try {
            MiniAppJson.decodeFromJsonElement(FileChange.serializer(), e)
        } catch (x: IllegalArgumentException) {
            // SerializationException 也是 IllegalArgumentException
            throw ArgError("files", "item $i: " + (x.message?.lineSequence()?.first() ?: "cannot be read"))
        }
    }
}

// ---- 几个工具共用 ----

/** 数据来源的 Run 只认它自己那个小应用。 */
private fun outOfScope(cap: MiniAppCapability, id: String): ToolExecution? =
    cap.spec.miniappScope?.takeIf { it != id }?.let { scope ->
        fail("miniapp_out_of_scope", Feedback.format("miniapp.out_of_scope", "scope" to scope, "id" to id))
    }

/** 写入、查询的结果给模型的样子。 */
private fun outcome(cap: MiniAppCapability, id: String, r: ActionResult): ToolExecution = when (r) {
    is ActionResult.Wrote -> ok {
        put("app", cap.nameOf(id))
        put("batch", r.batch)
        put("op", r.op)
        putJsonArray("rows") { r.rows.forEach { add(JsonPrimitive(it)) } }
        r.note?.let { put("note", it) }
    }
    is ActionResult.Rows -> rows(id, r, cap.nameOf(id))
    is ActionResult.Rejected -> rejected(id, r)
    is ActionResult.Deferred -> error("deferred action ${r.action} was not carried out")
}

/** 紧凑表格（[ReadOnlySql.render]），包进带出处的不可信标记。 */
private fun rows(id: String, r: ActionResult.Rows, app: String? = null): ToolExecution {
    val shown = ReadOnlySql.render(r, maxRows = QUERY_MAX_ROWS, maxTokens = QUERY_MAX_TOKENS)
    return ok {
        app?.let { put("app", it) }
        put("rows", shown.shown)
        put("total", shown.total)
        put("truncated", shown.truncated)
        put("table", Untrusted.wrap(shown.text, "miniapp:$id"))
    }
}

private fun noApp(id: String) = rejected(id, ActionResult.Rejected("no_app", id))

/** 端口的拒绝：错误码原样，说明按码取 `miniapp.<码>`（[detail] 是端口的英文原话）。 */
private fun rejected(id: String, r: ActionResult.Rejected): ToolExecution =
    fail(r.code, Feedback.format(REJECTIONS[r.code] ?: "miniapp.rejected", "id" to id, "detail" to r.message))

private fun items(lines: List<String>): String = lines.joinToString("\n") { Feedback.format("miniapp.item", "text" to it) }

private fun target(o: JsonObject): String? = (o["id"] as? JsonPrimitive)?.content

/** 端口、引擎、只读 SQL 检查会给出的拒绝码 → 反馈键。 */
private val REJECTIONS = mapOf(
    "no_app" to "miniapp.no_app",
    "no_action" to "miniapp.no_action",
    "bad_params" to "miniapp.bad_params",
    "not_write" to "miniapp.not_write",
    "not_query" to "miniapp.not_query",
    "no_row" to "miniapp.no_row",
    "no_batch" to "miniapp.no_batch",
    "already_undone" to "miniapp.already_undone",
    "nothing_to_undo" to "miniapp.nothing_to_undo",
    "bad_manifest" to "miniapp.bad_manifest",
    "sql_error" to "miniapp.sql_error",
    "timeout" to "miniapp.timeout",
    "multiple_statements" to "miniapp.multiple_statements",
    "not_select" to "miniapp.not_select",
    "forbidden_keyword" to "miniapp.forbidden_keyword",
    "internal_table" to "miniapp.internal_table",
    "paused" to "miniapp.paused",
    "ask_from_mika" to "miniapp.ask_from_mika",
    "ask_failed" to "miniapp.ask_failed",
    "ai_failed" to "miniapp.ai_failed",
    "ai_bad_output" to "miniapp.ai_bad_output",
    "no_sandbox" to "miniapp.no_sandbox",
    "script_failed" to "miniapp.script_failed",
    "script_bad_output" to "miniapp.script_bad_output",
    "script_undeclared_write" to "miniapp.script_undeclared_write",
)
