package com.wangzan101.mika.core.miniapp

import com.wangzan101.mika.core.model.TokenEstimate
import com.wangzan101.mika.core.prompt.Feedback
import com.wangzan101.mika.core.screen.observation.Untrusted

/**
 * 开局上下文里的小应用索引（设计稿 §10.2）：每个小应用一行 `id · 名字 · forMika（截 60 字）· 表 行数, 表 行数`，
 * 让模型不调工具就知道有哪些小应用；动作和参数不列，要用时 miniapp_open。
 *
 * 排序：这次的话里提到了名字的 → 最近 7 天用过的（用得越近越前）→ 其余（更新得越近越前），同一档里按 id。
 * 别人写的（导入的）另起一段，段首标明只当参考，整段套不可信标记。整份不超过 [BUDGET_TOKENS]：
 * 按上面的次序一行行放，放不下就停，末尾写还有几个没列。
 */
object MiniAppIndex {
    const val BUDGET_TOKENS = 600
    const val FOR_MIKA_CHARS = 60
    private const val RECENT_MS = 7L * 24 * 3600 * 1000
    private val SPACES = Regex("\\s+")

    /**
     * 没有小应用为 null。[bound] 是这次对话绑定的小应用：它的名片由 App 侧接在索引后面，这里不管
     * （参数留着，和设计稿 §10.2 的接口一致）。
     */
    fun render(
        apps: List<IndexApp>,
        task: String,
        nowMs: Long,
        budgetTokens: Int = BUDGET_TOKENS,
        @Suppress("UNUSED_PARAMETER") bound: String? = null,
    ): String? {
        if (apps.isEmpty()) return null
        val ordered = apps.sortedWith(order(task, nowMs))
        val kept = mutableListOf<IndexApp>()
        // 超预算就不再加行（不跳过去找更短的）：放进去的始终是排在最前的那几个
        for (app in ordered) {
            val trial = kept + app
            if (TokenEstimate.of(text(trial, ordered.size - trial.size)) > budgetTokens) break
            kept += app
        }
        return text(kept, ordered.size - kept.size)
    }

    private fun order(task: String, nowMs: Long): Comparator<IndexApp> {
        fun rank(a: IndexApp) = when {
            a.name.isNotBlank() && task.contains(a.name.trim(), ignoreCase = true) -> 0
            a.usedMs > 0 && nowMs - a.usedMs <= RECENT_MS -> 1
            else -> 2
        }
        // 同一档里的先后：用过的按用的时间、其余按更新时间，越新越前；话里提到的之间不比时间
        fun recency(a: IndexApp) = when (rank(a)) {
            1 -> -a.usedMs
            2 -> -a.updatedMs
            else -> 0L
        }
        return compareBy<IndexApp>({ rank(it) }, { recency(it) }, { it.id })
    }

    /** 自己的在前；别人写的另起一段；[dropped] 是两段里一共没放下的个数。 */
    private fun text(kept: List<IndexApp>, dropped: Int): String {
        val foreign = kept.filter { it.foreign }.map(::line)
        return buildList {
            addAll(kept.filterNot { it.foreign }.map(::line))
            if (foreign.isNotEmpty()) {
                add(Feedback["miniapp.index_foreign"])
                add(Untrusted.wrap(foreign.joinToString("\n")))
            }
            if (dropped > 0) add(Feedback.format("miniapp.index_more", "count" to dropped))
        }.joinToString("\n")
    }

    /** 一个小应用一行：名字和 forMika 里的换行并成空格；空的段不写。 */
    private fun line(app: IndexApp): String {
        val tables = app.tables.entries.joinToString(", ") { (t, n) -> "$t $n" }
        return listOf(app.id, flat(app.name), clip(flat(app.forMika)), tables).filter { it.isNotEmpty() }.joinToString(" · ")
    }

    private fun flat(s: String) = s.replace(SPACES, " ").trim()

    /** 按字（码点）数截到 [FOR_MIKA_CHARS]，截了接省略号；不劈开代理对。 */
    private fun clip(s: String): String {
        if (s.codePointCount(0, s.length) <= FOR_MIKA_CHARS) return s
        return s.substring(0, s.offsetByCodePoints(0, FOR_MIKA_CHARS)) + "…"
    }
}
