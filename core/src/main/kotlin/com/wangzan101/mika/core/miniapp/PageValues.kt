package com.wangzan101.mika.core.miniapp

import com.wangzan101.mika.core.screen.observation.Untrusted

/**
 * 小应用页面填进派活目标（ask_mika 的 goal 模板）的值。不管哪个小应用，一律包成不可信的数据（出处 `miniapp:<id>`）：
 * 模板原文是清单里写好、导入时给用户看过的；填进来的是页面给的，用户没看过，可能是网页、通知里抄来的字。
 * 包好的目标原样存进对话、交给任务，模型看到的就是这样；给人看（气泡、标题、搜索、导出、胶囊）时用 [shown] 去掉标记；
 * 算「用户自己说的话」（语言提示、记忆和技能的引文）时用 [ownWords] 连值一起去掉。
 */
object PageValues {
    private const val PREFIX = "miniapp:"

    /** 包好的一段：出处是小应用，值里的结束标记已转义成 `<\/untrusted>`。 */
    private val BLOCK = Regex("""<untrusted source="miniapp:[a-z0-9-]+">\n(.*?)\n</untrusted>""", RegexOption.DOT_MATCHES_ALL)

    /** 包一个填进目标的值；空的原样返回（和 [Untrusted.wrap] 一样）。 */
    fun wrap(appId: String, value: String): String = Untrusted.wrap(value, PREFIX + appId)

    /** 给人看的目标：每段包好的值换回原来的字。没有包过的原样返回。 */
    fun shown(text: String): String =
        if ("<untrusted" !in text) text else BLOCK.replace(text) { it.groupValues[1].replace("<\\/untrusted>", Untrusted.CLOSE) }

    /** 用户自己的话：去掉页面填进来的值，只留模板原文。没有包过的原样返回。 */
    fun ownWords(text: String): String = if ("<untrusted" !in text) text else BLOCK.replace(text, "")
}
