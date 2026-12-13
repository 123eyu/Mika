package com.wangzan101.mika.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class MemorySettingsTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun learnSkillsOnByDefault() {
        assertTrue(MemorySettings(File(tmp.root, "memory.json")).switches.value.learnSkills)
    }

    /** 「从做过的事里学」不再给开关:以前存成关的也按开着,存别的开关时不会把它写回去。 */
    @Test fun learnSkillsIgnoresOldSavedOff() {
        val file = File(tmp.root, "memory.json")
        file.writeText("""{"useMemory":true,"autoRemember":false,"learnSkills":false,"learnDefaultApplied":true}""")
        val settings = MemorySettings(file)
        assertTrue(settings.switches.value.learnSkills)
        assertFalse(settings.switches.value.autoRemember)
        settings.update { it.copy(learnSkills = false) }
        assertTrue(MemorySettings(file).switches.value.learnSkills)
    }

    // 「让 Mika 自己归纳着记」默认关;旧文件里没有这一项也是关;打开后记得住
    @Test fun inferMemoriesOffByDefaultAndSticks() {
        val file = File(tmp.root, "memory.json")
        assertFalse(MemorySettings(file).switches.value.inferMemories)
        file.writeText("""{"useMemory":true,"autoRemember":true,"learnSkills":true}""")
        val settings = MemorySettings(file)
        assertFalse(settings.switches.value.inferMemories)
        settings.update { it.copy(inferMemories = true) }
        assertTrue(MemorySettings(file).switches.value.inferMemories)
        // 别的开关不受影响
        assertTrue(MemorySettings(file).switches.value.autoRemember)
    }

    @Test fun rememberTasksOnByDefaultAndSticks() {
        val file = File(tmp.root, "memory.json")
        // 没存过 rememberTasks 的旧文件:默认开
        file.writeText("""{"useMemory":true,"autoRemember":true,"learnSkills":true}""")
        assertTrue(MemorySettings(file).switches.value.rememberTasks)
        // 用户关掉后保持关
        val settings = MemorySettings(file)
        settings.update { it.copy(rememberTasks = false) }
        assertFalse(MemorySettings(file).switches.value.rememberTasks)
    }

    @Test fun taskMemoryRequiresBothSwitchesAndKeepsTheStoredPreference() {
        val file = File(tmp.root, "memory.json")
        file.writeText("""{"useMemory":false}""")
        val settings = MemorySettings(file)
        assertTrue(settings.switches.value.rememberTasks)
        assertFalse(settings.switches.value.taskMemoryEnabled)

        settings.update { it.copy(useMemory = true) }
        assertTrue(settings.switches.value.taskMemoryEnabled)
        settings.update { it.copy(rememberTasks = false) }
        assertFalse(MemorySettings(file).switches.value.taskMemoryEnabled)
    }
}
