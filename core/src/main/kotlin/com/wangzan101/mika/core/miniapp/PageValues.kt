package com.wangzan101.mika.core.miniapp

import com.wangzan101.mika.core.model.ChatModel
import com.wangzan101.mika.core.model.Message
import com.wangzan101.mika.core.model.ModelReply
import com.wangzan101.mika.core.model.Part
import com.wangzan101.mika.core.model.StreamingChatModel
import com.wangzan101.mika.core.model.ToolSpec
import com.wangzan101.mika.core.screen.observation.Untrusted

/**
 * 小应用页面填进派活目标（ask_mika 的 goal 模板）的值。模板原文是清单里写好、导入时给用户看过的；填进来的是页面给的，
 * 用户没看过，可能是网页、通知里抄来的字，不能当用户的话。
 *
 * 存的、记的目标都是原字：每个值前后只多一对看不见的标记（[OPEN]…[CLOSE]，Unicode 的不可见格式字符，界面上不占位置），
 * 气泡、标题、任务记录、记忆、路线、中断提示……谁读都看到原字，新加的读者也不会漏出标记。
 * 只在交给模型的那一处（[forModel]，由 [rendering] 套在每个服务商适配器外面）把一对标记换成不可信数据的包装；
 * 算「用户自己说的话」（[UserWords]、语言提示、引文核对）时用 [ownWords] 连值一起去掉。
 */
object PageValues {
    const val OPEN = '⁤'  // INVISIBLE PLUS
    const val CLOSE = '⁢' // INVISIBLE TIMES

    /** 包成数据时写的出处。 */
    const val SOURCE = "miniapp page"

    private val MARK = Regex("[$OPEN$CLOSE]")
    private val SPAN = Regex("$OPEN([^$OPEN$CLOSE]*)$CLOSE")

    /** 给模型时按顺序认：已有的不可信块的开头、结尾，一对标记，落单的标记。 */
    private val TOKEN = Regex("""<untrusted(?: source="[^"]*")?>|</untrusted>|$OPEN([^$OPEN$CLOSE]*)$CLOSE|[$OPEN$CLOSE]""")

    private fun marked(text: String) = OPEN in text || CLOSE in text

    /** 标一个填进目标的值：值里本来的标记先去掉（页面合不上、也造不出一对），空的原样返回。 */
    fun mark(value: String): String {
        val v = plain(value)
        return if (v.isEmpty()) v else "$OPEN$v$CLOSE"
    }

    /** 去掉标记、只留原字（复制、导出、搜索摘要这类拿出 App 的字用；不去也看不见）。 */
    fun plain(text: String): String = if (marked(text)) MARK.replace(text, "") else text

    /** 用户自己的话：去掉页面填进来的值，只留模板原文。没有标记的原样返回。 */
    fun ownWords(text: String): String = if (marked(text)) MARK.replace(SPAN.replace(text, ""), "") else text

    /**
     * 交给模型的字：一对标记换成 `<untrusted source="miniapp page">`（值里的结束标记照 [Untrusted.wrap] 转义）。
     * 已经在不可信块里的（网页、屏幕上的字碰巧带着这对字符）只去掉标记、不再包，免得插进去的结束标记把外面那层提前合上；
     * 落单的标记去掉。
     */
    fun forModel(text: String): String {
        if (!marked(text)) return text
        var inside = false
        return TOKEN.replace(text) { m ->
            val v = m.value
            when {
                v.startsWith("</") -> { inside = false; v }
                v.startsWith("<") -> { inside = true; v }
                m.groups[1] == null -> ""
                inside -> m.groupValues[1]
                else -> Untrusted.wrap(m.groupValues[1], SOURCE)
            }
        }
    }

    /** 一条消息交给模型前：正文按 [forModel]；工具结果多是 JSON、本来就是数据，只去掉标记。模型自己写的部分不动。 */
    fun forModel(message: Message): Message {
        if (message.parts.none { it is Part.Text && marked(it.text) || it is Part.ToolResult && marked(it.content) }) return message
        return message.copy(parts = message.parts.map { p ->
            when (p) {
                is Part.Text -> p.copy(text = forModel(p.text))
                is Part.ToolResult -> p.copy(content = plain(p.content))
                else -> p
            }
        })
    }

    /** 套在服务商适配器外面：系统提示词和每条消息先按 [forModel] 换好再发。保留流式。 */
    fun rendering(model: ChatModel): ChatModel =
        if (model is StreamingChatModel) RenderingStreamingModel(model) else RenderingModel(model)

    private open class RenderingModel(private val inner: ChatModel) : ChatModel {
        override val capabilities get() = inner.capabilities
        override val name: String get() = inner.name
        override suspend fun complete(system: String, messages: List<Message>, tools: List<ToolSpec>): ModelReply =
            inner.complete(forModel(system), messages.map(::forModel), tools)
    }

    private class RenderingStreamingModel(private val inner: StreamingChatModel) : RenderingModel(inner), StreamingChatModel {
        override suspend fun completeStreaming(
            system: String, messages: List<Message>, tools: List<ToolSpec>, onText: (String) -> Unit,
        ): ModelReply = inner.completeStreaming(forModel(system), messages.map(::forModel), tools, onText)
    }
}
