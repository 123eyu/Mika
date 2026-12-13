package com.wangzan101.mika.settings

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File

/**
 * 「记忆与技能」的开关:[useMemory] 总开关(关 = 不检索、不注入、不提取、不提供记忆工具);
 * [autoRemember]「自动记住我说过的事」;[learnSkills] 从办成的任务里学技能和 App 知识:一直开、不再给开关(学到的要用户收下才用),
 * 只有访客模式和评测按次关掉。
 */
data class MemorySwitches(
    val useMemory: Boolean = true,
    val autoRemember: Boolean = true,
    val learnSkills: Boolean = true,
    /** 任务结束时自动记一条跨会话摘要,供下次同类任务检索;关掉就既不记、也不提供检索工具。 */
    val rememberTasks: Boolean = true,
    /**
     * 「让 Mika 自己归纳着记」:用户让它记的时候,内容里有用户没亲口说过的具体值(它自己总结、推断出来的)也存,
     * 来源另标成 Mika 归纳的。默认关:只记用户亲口说的,别的不收。
     */
    val inferMemories: Boolean = false,
) {
    val taskMemoryEnabled: Boolean get() = useMemory && rememberTasks
}

/**
 * 开关存成一个小 JSON 文件;读不懂按默认值。[MemorySwitches.learnSkills] 不存也不读:以前关掉过的也按开着。
 */
class MemorySettings(private val file: File) {
    private val _switches = MutableStateFlow(read())
    val switches: StateFlow<MemorySwitches> = _switches.asStateFlow()

    @Synchronized fun update(transform: (MemorySwitches) -> MemorySwitches) {
        val next = transform(_switches.value)
        file.parentFile?.mkdirs()
        file.writeText(buildJsonObject {
            put("useMemory", next.useMemory); put("autoRemember", next.autoRemember)
            put("rememberTasks", next.rememberTasks); put("inferMemories", next.inferMemories)
        }.toString())
        _switches.value = next
    }

    private fun read(): MemorySwitches {
        val o = runCatching { Json.parseToJsonElement(file.readText()) as? JsonObject }.getOrNull() ?: return MemorySwitches()
        fun b(k: String, d: Boolean) = (o[k] as? JsonPrimitive)?.booleanOrNull ?: d
        val def = MemorySwitches()
        return MemorySwitches(b("useMemory", def.useMemory), b("autoRemember", def.autoRemember),
            rememberTasks = b("rememberTasks", def.rememberTasks), inferMemories = b("inferMemories", def.inferMemories))
    }
}
