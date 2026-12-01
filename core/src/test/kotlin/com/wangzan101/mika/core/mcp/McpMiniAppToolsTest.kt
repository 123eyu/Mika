package com.wangzan101.mika.core.mcp

import com.wangzan101.mika.core.miniapp.ActionResult
import com.wangzan101.mika.core.miniapp.AppOrigin
import com.wangzan101.mika.core.miniapp.JdbcOpener
import com.wangzan101.mika.core.miniapp.LocalMiniAppPort
import com.wangzan101.mika.core.miniapp.MiniAppHost
import com.wangzan101.mika.core.miniapp.MiniAppSamples.LEDGER_HTML
import com.wangzan101.mika.core.miniapp.MiniAppSamples.LEDGER_JSON
import com.wangzan101.mika.core.miniapp.MiniAppSaver
import com.wangzan101.mika.core.miniapp.MiniAppStore
import com.wangzan101.mika.core.miniapp.parseManifest
import com.wangzan101.mika.core.remote.RemoteTaskService
import com.wangzan101.mika.core.run.PauseFlag
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.ZoneOffset
import kotlin.random.Random

/** 电脑经 MCP 直接用小应用：真的存储和库，只假宿主。 */
class McpMiniAppToolsTest {
    @get:Rule val tmp = TemporaryFolder()

    private val store by lazy { MiniAppStore(tmp.root.resolve("miniapps"), JdbcOpener, { 1_800_000_000_000L }, Random(7)) }
    private val saver by lazy { MiniAppSaver(store, { _, _ -> emptyList() }, ZoneOffset.UTC) }
    private val port by lazy { LocalMiniAppPort(store, saver, NoHost, ZoneOffset.UTC) { _, _ -> } }
    private val tools by lazy { McpTaskTools(RemoteTaskService(FakeRemoteTasks()), miniapps = port) }

    @After fun closeAll() = store.list().forEach { store.delete(it.id) }

    private object NoHost : MiniAppHost {
        override fun paused() = false
        override fun scriptsAvailable() = false
        override suspend fun askMika(appId: String, goal: String) = error("not used")
        override suspend fun ai(appId: String, prompt: String) = error("not used")
        override suspend fun script(appId: String, file: File, input: String) = error("not used")
    }

    private fun ledger(origin: AppOrigin = AppOrigin.Own) =
        store.create(parseManifest(LEDGER_JSON).getOrThrow(), mapOf("ui/index.html" to LEDGER_HTML.toByteArray()), origin, "conv-x").id

    private fun args(text: String) = Json.parseToJsonElement(text).jsonObject
    private fun JsonObject.s(k: String) = this[k]!!.jsonPrimitive.content
    private val none = JsonObject(emptyMap())

    @Test fun listsApps() = runTest {
        val l = ledger()
        port.run(l, "add", args("""{"amount":30}"""), "user", allowAsk = true)
        assertTrue(tools.has(McpMiniAppTools.LIST))
        val r = tools.call(McpMiniAppTools.LIST, none)
        assertEquals("true", r.s("ok"))
        assertEquals("1", r.s("count"))
        val app = r["apps"]!!.jsonArray.single().jsonObject
        assertEquals(l, app.s("id"))
        assertEquals("账本", app.s("name"))
        assertTrue(app.s("for_mika").isNotBlank())
        assertEquals("1", app["tables"]!!.jsonObject.s("entries"))
        assertTrue("used_at_ms" in app && "updated_at_ms" in app)
        assertEquals("false", app.s("imported"))
        // 对话绑定、改进建议是本机的事，不给电脑
        assertFalse(r.toString().contains("conv-x"))

        // 只读、不改手机：annotations 照 readOnly
        val defs = tools.definitions().associateBy { it.jsonObject.s("name") }
        fun readOnly(n: String) = defs.getValue(n).jsonObject["annotations"]!!.jsonObject.s("readOnlyHint")
        assertEquals("true", readOnly(McpMiniAppTools.LIST))
        assertEquals("true", readOnly(McpMiniAppTools.QUERY))
        assertEquals("false", readOnly(McpMiniAppTools.RUN))
    }

    @Test fun listMarksImportedAndSaysWhenEmpty() = runTest {
        val empty = tools.call(McpMiniAppTools.LIST, none)
        assertEquals("0", empty.s("count"))
        assertTrue(empty.s("note").isNotBlank())
        ledger(AppOrigin.Imported)
        assertEquals("true", tools.call(McpMiniAppTools.LIST, none)["apps"]!!.jsonArray.single().jsonObject.s("imported"))
    }

    @Test fun runWritesWithMcpSource() = runTest {
        val l = ledger()
        val r = tools.call(McpMiniAppTools.RUN, args("""{"id":"$l","action":"add","params":{"amount":30,"note":"午饭"}}"""))
        // 和 miniapp_run 一样的样子
        assertEquals("true", r.s("ok"))
        assertEquals("账本", r.s("app"))
        assertEquals("insert", r.s("op"))
        assertEquals(listOf("1"), r["rows"]!!.jsonArray.map { it.jsonPrimitive.content })
        assertTrue(r.s("batch").toLong() > 0)
        val src = port.query(l, null, "SELECT _source FROM entries", none, forModel = true) as ActionResult.Rows
        assertEquals(JsonPrimitive("mcp"), src.rows.single().single())

        // 参数不对：端口的拒绝原样给，不抛
        val bad = tools.call(McpMiniAppTools.RUN, args("""{"id":"$l","action":"add"}"""))
        assertEquals("false", bad.s("ok"))
        assertEquals("bad_params", bad.s("error"))
    }

    @Test fun queryMatchesMiniAppShapeWithoutUntrustedWrapping() = runTest {
        val l = ledger()
        tools.call(McpMiniAppTools.RUN, args("""{"id":"$l","action":"add","params":{"amount":12.5,"note":"午饭"}}"""))
        val r = tools.call(McpMiniAppTools.QUERY, args("""{"id":"$l","sql":"SELECT amount, note FROM entries WHERE amount > ?","params":{"args":[100]}}"""))
        assertEquals("true", r.s("ok"))
        assertEquals("1", r.s("rows"))
        assertEquals("1", r.s("total"))
        assertEquals("false", r.s("truncated"))
        assertEquals("amount | note\n1250 | 午饭", r.s("table"))

        assertEquals("true", tools.call(McpMiniAppTools.QUERY, args("""{"id":"$l","action":"summary"}""")).s("ok"))
        assertEquals("not_select", tools.call(McpMiniAppTools.QUERY, args("""{"id":"$l","sql":"DELETE FROM entries"}""")).s("error"))
        assertEquals("not_query", tools.call(McpMiniAppTools.QUERY, args("""{"id":"$l","action":"add"}""")).s("error"))
    }

    @Test fun queryCapsAtFiftyRows() = runTest {
        val l = ledger()
        repeat(60) { port.run(l, "add", args("""{"amount":$it}"""), "user", allowAsk = true) }
        val r = tools.call(McpMiniAppTools.QUERY, args("""{"id":"$l","sql":"SELECT _id, amount FROM entries"}"""))
        assertEquals("50", r.s("rows"))
        assertEquals("60", r.s("total"))
        assertEquals("true", r.s("truncated"))
    }

    @Test fun unknownIdIsNoApp() = runTest {
        for ((name, a) in listOf(
            McpMiniAppTools.QUERY to """{"id":"nope-0000","sql":"SELECT 1"}""",
            McpMiniAppTools.RUN to """{"id":"nope-0000","action":"add"}""",
        )) {
            val r = tools.call(name, args(a))
            assertEquals(name, "false", r.s("ok"))
            assertEquals(name, "no_app", r.s("error"))
            assertTrue(name, r.s("message").contains("nope-0000"))
        }
    }

    @Test fun badArgumentsAreToolErrors() = runTest {
        val l = ledger()
        for ((name, a) in listOf(
            McpMiniAppTools.QUERY to """{"id":"$l"}""",
            McpMiniAppTools.QUERY to """{"id":"$l","action":"summary","sql":"SELECT 1"}""",
            McpMiniAppTools.QUERY to """{"sql":"SELECT 1"}""",
            McpMiniAppTools.QUERY to """{"id":"$l","sql":"SELECT 1","params":[1]}""",
            McpMiniAppTools.RUN to """{"id":"$l"}""",
            McpMiniAppTools.RUN to """{"id":7,"action":"add"}""",
            McpMiniAppTools.RUN to """{"id":"$l","action":"add","extra":1}""",
            McpMiniAppTools.LIST to """{"limit":1}""",
        )) {
            try {
                tools.call(name, args(a))
                fail("$name $a should be refused")
            } catch (_: McpTaskTools.ToolError) {
            }
        }
        val rows = port.query(l, null, "SELECT count(*) FROM entries", none, forModel = false) as ActionResult.Rows
        assertEquals("0", rows.rows.single().single().jsonPrimitive.content)
    }

    @Test fun pausedRefusesRunButStillListsAndQueries() = runTest {
        val l = ledger()
        // 暂停 Mika：电脑是远程的 Agent，不是用户自己在手机上手动记，写入和其他会动手机的工具一样拒
        val pausedTools = McpTaskTools(RemoteTaskService(FakeRemoteTasks(), paused = PauseFlag { true }), miniapps = port)
        try {
            pausedTools.call(McpMiniAppTools.RUN, args("""{"id":"$l","action":"add","params":{"amount":30}}"""))
            fail("run should be refused while paused")
        } catch (e: McpTaskTools.ToolError) {
            assertEquals(PauseFlag.REMOTE_MESSAGE, e.message)
        }
        assertEquals("1", pausedTools.call(McpMiniAppTools.LIST, none).s("count"))
        val q = pausedTools.call(McpMiniAppTools.QUERY, args("""{"id":"$l","sql":"SELECT count(*) AS n FROM entries"}"""))
        assertEquals("true", q.s("ok"))
        assertEquals("n\n0", q.s("table"))
    }

    @Test fun absentWhenNoPort() {
        val bare = McpTaskTools(RemoteTaskService(FakeRemoteTasks()), miniapps = null)
        for (n in listOf(McpMiniAppTools.LIST, McpMiniAppTools.QUERY, McpMiniAppTools.RUN)) assertFalse(n, bare.has(n))
        assertEquals(McpTaskTools(FakeRemoteTasks()).tools.size, bare.tools.size)
        assertEquals(bare.tools.size + 3, tools.tools.size)
    }
    /** 服务端每次请求现问一次端口：总开关关着（给 null）时这三个工具不出现，开了马上出现。 */
    @Test fun endpointsOfferTheToolsOnlyWhileThePortIsThere() {
        var on = false
        val endpoints = com.wangzan101.mika.core.remote.RemoteEndpoints(FakeRemoteTasks(), "test", miniapps = { port.takeIf { on } })
        fun list() = endpoints.handle(com.wangzan101.mika.core.remote.HttpRequest("POST", "/mcp",
            mapOf("content-type" to "application/json"), """{"jsonrpc":"2.0","id":1,"method":"tools/list"}""".toByteArray(),
            java.net.InetAddress.getLoopbackAddress())).body.toString(Charsets.UTF_8)
        val off = list()
        assertTrue(off.contains("mika_run_task"))
        assertFalse(off.contains(McpMiniAppTools.LIST))
        on = true
        val listed = list()
        for (n in listOf(McpMiniAppTools.LIST, McpMiniAppTools.QUERY, McpMiniAppTools.RUN)) assertTrue(n, listed.contains(n))
    }
}
