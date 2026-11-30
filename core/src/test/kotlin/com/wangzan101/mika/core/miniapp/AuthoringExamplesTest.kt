package com.wangzan101.mika.core.miniapp

import com.wangzan101.mika.core.assembly.toolDispatcher
import com.wangzan101.mika.core.model.Part
import com.wangzan101.mika.core.run.RunId
import com.wangzan101.mika.core.run.RunOrigin
import com.wangzan101.mika.core.run.RunProvenance
import com.wangzan101.mika.core.run.RunSpec
import com.wangzan101.mika.core.screen.vision.LocScreen
import com.wangzan101.mika.core.tool.ActionPass
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.ZoneOffset
import kotlin.random.Random

/**
 * 内置技能 miniapp-authoring 的三个例子：每份都是一次新建用的 miniapp_save 完整参数，清单过检查、
 * 界面只用组件库认得的标签、照原样交给 miniapp_save 能建成；技能正文讲到了每个组件和每个例子。
 */
class AuthoringExamplesTest {
    @get:Rule val tmp = TemporaryFolder()

    private val names = listOf("ledger", "price-watch", "parcel-codes")
    private val dir = "skills/miniapp-authoring"

    private fun resource(path: String): String =
        javaClass.classLoader.getResourceAsStream("$dir/$path")!!.use { it.readBytes().toString(Charsets.UTF_8) }

    private fun example(name: String): JsonObject = Json.parseToJsonElement(resource("examples/$name.json")).jsonObject

    private fun files(e: JsonObject): Map<String, String> =
        e.getValue("files").jsonArray.associate { it.jsonObject.getValue("path").jsonPrimitive.content to it.jsonObject.getValue("content").jsonPrimitive.content }

    private val store by lazy { MiniAppStore(tmp.root.resolve("miniapps"), JdbcOpener, { 1_800_000_000_000L }, Random(3)) }

    @After fun closeAll() = store.list().forEach { store.delete(it.id) }

    private object NoHost : MiniAppHost {
        override fun paused() = false
        override fun scriptsAvailable() = false
        override suspend fun askMika(appId: String, goal: String) = error("not used")
        override suspend fun ai(appId: String, prompt: String) = error("not used")
        override suspend fun script(appId: String, file: File, input: String) = error("not used")
    }

    @Test fun examplesPassCheck() = names.forEach { name ->
        val e = example(name)
        val m = MiniAppJson.decodeFromJsonElement(MiniAppManifest.serializer(), e.getValue("manifest"))
        assertEquals(name, emptyList<String>(), ManifestCheck.issues(m, files(e).keys))
    }

    @Test fun examplesUseOnlyKnownTags() = names.forEach { name ->
        val tags = files(example(name)).filterKeys { it.endsWith(".html") }.values
            .flatMap { html -> Regex("<(mika-[a-z0-9-]+)").findAll(html).map { it.groupValues[1] } }.toSet()
        assertTrue(name, tags.isNotEmpty())
        assertTrue("$name: ${tags - ComponentLib.TAGS}", ComponentLib.TAGS.containsAll(tags))
    }

    @Test fun examplesLoadOnlyTheLibrary() = names.forEach { name ->
        val urls = files(example(name)).values.flatMap { text -> Regex("https?://[^\"'\\s)]+").findAll(text).map { it.value } }
        assertTrue("$name: $urls", urls.all { it.startsWith("https://lib.mika.local/${ComponentLib.VERSION}/") })
    }

    /**
     * 例子原样当作模型发来的 miniapp_save 参数：真的存储和库，只假宿主和试跑。
     * 建好后界面里每个组件的 query 都当桥上的只读 SQL 跑一遍，不能被拒。
     */
    @Test fun examplesSaveAsNewAppsAndTheirQueriesRun() = runTest {
        val saver = MiniAppSaver(store, { _, _ -> emptyList() }, ZoneOffset.UTC)
        val port = LocalMiniAppPort(store, saver, NoHost, ZoneOffset.UTC) { _, _ -> }
        val spec = RunSpec(RunId("r1"), "做小应用", "conv-1", provenance = RunProvenance(RunOrigin.Ui))
        val d = toolDispatcher(LocScreen(), runSpec = spec, miniapps = port)
        for (name in names) {
            val r = d.execute(Part.ToolCall("c", "miniapp_save", resource("examples/$name.json")), ActionPass()).content
            assertEquals("$name: $r", "true", r.getValue("ok").jsonPrimitive.content)
            val id = r.getValue("id").jsonPrimitive.content
            val queries = files(example(name)).values.flatMap { html -> Regex("query=\"([^\"]*)\"").findAll(html).map { it.groupValues[1] } }
            assertTrue(name, queries.isNotEmpty())
            queries.forEach { sql ->
                val q = port.query(id, null, unescape(sql), JsonObject(emptyMap()), forModel = false)
                assertTrue("$name: $sql → $q", q is ActionResult.Rows)
            }
        }
        assertEquals(3, store.list().size)
    }

    private fun unescape(attr: String) =
        attr.replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")

    @Test fun skillCoversEveryComponentAndExample() {
        val skill = resource("SKILL.md")
        ComponentLib.TAGS.forEach { assertTrue(it, "<$it" in skill) }
        names.forEach { assertTrue(it, "examples/$it.json" in skill) }
        assertTrue("<script src=\"https://lib.mika.local/${ComponentLib.VERSION}/mika-ui.js\">" in skill)
    }

    @Test fun samplesAreTheExamples() {
        val ledger = example("ledger")
        assertEquals(ledger.getValue("manifest"), Json.parseToJsonElement(MiniAppSamples.LEDGER_JSON))
        assertEquals(files(ledger).getValue("ui/index.html"), MiniAppSamples.LEDGER_HTML)
        assertEquals(files(example("price-watch")).getValue("ui/index.html"), MiniAppSamples.PRICE_WATCH_HTML)
        assertEquals(files(example("parcel-codes")).getValue("ui/index.html"), MiniAppSamples.PARCEL_HTML)
    }
}
