package com.wangzan101.mika.core.miniapp

import com.wangzan101.mika.core.capability.Capability
import com.wangzan101.mika.core.capability.CapabilityKey
import com.wangzan101.mika.core.capability.CapabilityStatus
import com.wangzan101.mika.core.capability.PromptEnv
import com.wangzan101.mika.core.prompt.Prompts
import com.wangzan101.mika.core.run.RunOrigin
import com.wangzan101.mika.core.run.RunSpec
import com.wangzan101.mika.core.tool.AgentTool
import com.wangzan101.mika.core.tool.ToolContext

/** 小应用能力（设计稿 §10.1）：一组固定的工具，不随小应用的数量变；没有端口时不装。 */
const val MINIAPP = "miniapp"

/**
 * 一个任务的小应用能力。工具只经 [port]；[spec] 给出运行编号、对话、只读与 [RunSpec.miniappScope]。
 * [mentioned] 判断这次的话里有没有提到某个小应用的名字（开局是否展开这一组）。
 */
internal class MiniAppCapability(
    val port: MiniAppPort,
    val spec: RunSpec,
    private val mentioned: (String) -> Boolean,
) : Capability {
    // 小应用 id → 这次任务里出现的改进信号（设计稿 §11.5），任务结束时交给端口
    private val signals = LinkedHashMap<String, MutableSet<String>>()

    /** 工具记下一个改进信号：`rejected_params`（参数被拒）、`raw_sql`（用了只读 SQL）。 */
    @Synchronized fun note(id: String, signal: String) {
        signals.getOrPut(id) { linkedSetOf() } += signal
    }

    @Synchronized private fun drain(): Map<String, Set<String>> = signals.mapValues { it.value.toSet() }.also { signals.clear() }

    // 小应用 id → 名字：写入结果里要说写进了哪个小应用，不必每次都列一遍（列表会数各表行数）
    private val names = HashMap<String, String>()

    /** 小应用的名字；本任务里没见过时重新列一遍，还没有就用 id。 */
    @Synchronized fun nameOf(id: String): String = names[id] ?: run {
        port.list().forEach { names[it.id] = it.name }
        names[id] ?: id
    }

    /** 存过之后名字可能变了：记下新的。 */
    @Synchronized fun named(id: String, name: String) {
        names[id] = name
    }

    override val id = MINIAPP
    override val folds = true

    override fun status(): CapabilityStatus = CapabilityStatus.Available

    override fun tools(): List<AgentTool> = MiniAppGroup.tools

    override fun sections(env: PromptEnv): List<String> =
        if (env.isOpen(id) && tools().any { it.name in env.offered }) listOf(env.gate(Prompts.capability(MINIAPP))) else emptyList()

    /** 开局就展开：数据来源的 Run、绑定了小应用的对话、这次的话提到了某个小应用的名字（设计稿 §10.1）。 */
    override fun preload(task: String): Boolean =
        spec.miniappScope != null || runCatching { port.boundTo(spec.threadId) != null || port.list().any { mentioned(it.name) } }.getOrDefault(false)

    override fun onTaskStart(ctx: ToolContext) {
        ctx[KEY] = this
    }

    /** 只有用户在界面上发起的任务才起草改进建议。 */
    override fun onTaskEnd(ctx: ToolContext) {
        val found = drain()
        if (spec.provenance.origin != RunOrigin.Ui) return
        found.forEach { (app, s) -> runCatching { port.signals(app, s) } }
    }

    companion object {
        val KEY = CapabilityKey<MiniAppCapability>(MINIAPP)
    }
}
