package com.wangzan101.mika.memory.ui

import com.wangzan101.mika.ChineseUi
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wangzan101.mika.core.learn.memory.MemoryItem
import com.wangzan101.mika.core.learn.memory.MemoryKind
import com.wangzan101.mika.core.learn.memory.MemoryPersistence
import com.wangzan101.mika.core.learn.memory.MemorySource
import com.wangzan101.mika.core.learn.memory.MemoryStatus
import com.wangzan101.mika.core.learn.memory.MemoryStore
import com.wangzan101.mika.skills.PersonalSkillFiles
import com.wangzan101.mika.settings.MemorySettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import com.wangzan101.mika.settings.ui.models.use

@RunWith(AndroidJUnit4::class)
class MemoryScreenTest {
    @get:Rule(order = Int.MIN_VALUE) val chinese = ChineseUi()

    @get:Rule val compose = createComposeRule()

    private val store = MemoryStore(object : MemoryPersistence {
        override fun load() = emptyList<MemoryItem>()
        override fun save(items: List<MemoryItem>) {}
    }, System::currentTimeMillis, { java.util.UUID.randomUUID().toString() })

    private fun vm(skills: PersonalSkillFiles? = null): MemoryViewModel {
        val dir = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        return MemoryViewModel(store, MemorySettings(File(dir, "memory-screen-test.json").apply { delete() }), skills,
            CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))
    }

    /** 记忆页。 */
    private fun show(opened: MutableList<String>? = null) {
        val vm = vm()
        compose.setContent {
            MemoryScreen(vm, onBack = {}, webSitesCount = opened?.let { 3 }, onOpenWebSites = { opened?.add("web") })
        }
    }

    /** 技能页。 */
    private fun showSkills(opened: MutableList<String>? = null, skills: PersonalSkillFiles? = null) {
        val vm = vm(skills)
        compose.setContent {
            SkillsScreen(vm, onBack = {}, routes = opened?.let { 8 }, onOpenRoutes = { opened?.add("routes") })
        }
    }

    @Test fun addEditDeleteRoundTrip() {
        show()
        compose.onNodeWithText("手写一条").performClick()
        compose.onNodeWithTag("memory-content").performTextInput("用户住在张江")
        compose.onNodeWithTag("memory-save").performClick()
        // 点一行升起操作面板,选「改一改」
        compose.onNodeWithText("用户住在张江").performClick()
        compose.onNodeWithText("改一改").performClick()
        compose.onNodeWithTag("memory-content").performTextClearance()
        compose.onNodeWithTag("memory-content").performTextInput("用户住在张江高科")
        compose.onNodeWithTag("memory-save").performClick()
        compose.waitForIdle()
        assertEquals("用户住在张江高科", store.items.value.single().content)
        compose.onNodeWithText("用户住在张江高科").performClick()
        compose.onNodeWithText("删除").performClick()
        compose.waitForIdle()
        assertTrue(store.items.value.isEmpty())
    }

    /** 存不进去时框还开着、打的字还在、原因写在框里;改对了才存进去并关掉。 */
    @Test fun invalidSaveKeepsDialogOpenWithText() {
        show()
        compose.onNodeWithText("手写一条").performClick()
        compose.onNodeWithTag("memory-content").performTextInput("字".repeat(205))
        // 还没点保存,超长就已经在输入框下面报字数
        compose.onNodeWithTag("memory-length").assertTextContains("205 / 200", substring = true)
        compose.onNodeWithTag("memory-save").performClick()
        compose.waitForIdle()
        // 页面上不另弹提示:原因只在框里出现一次
        compose.onNodeWithTag("memory-problem").assertExists()
        compose.onNodeWithTag("memory-content").assertTextContains("字".repeat(205))
        compose.onNodeWithTag("memory-keywords").performTextInput("家")
        assertTrue(store.items.value.isEmpty())
        // 删到 200 字以内再存:存进去、框关掉
        compose.onNodeWithTag("memory-content").performTextClearance()
        compose.onNodeWithTag("memory-content").performTextInput("用户住在张江")
        compose.onNodeWithTag("memory-save").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("memory-content").assertDoesNotExist()
        assertEquals(listOf("家"), store.items.value.single().keywords)
    }

    /** 空白存不进去:框还开着、字不丢、原内容不动;用户自己手写的照存,不按敏感词拦。 */
    @Test fun blankSaveKeepsDialogOpenAndOwnTextSavesAsWritten() {
        store.add(MemoryKind.fact, "用户住在张江", emptyList(), MemorySource("manual", atMs = 1)).getOrThrow()
        show()
        compose.onNodeWithText("用户住在张江").performClick()
        compose.onNodeWithText("改一改").performClick()
        compose.onNodeWithTag("memory-content").performTextClearance()
        compose.onNodeWithTag("memory-content").performTextInput("   ")
        compose.onNodeWithTag("memory-save").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("memory-problem").assertTextContains("一条记忆要写 1 到 200 个字")
        compose.onNodeWithTag("memory-content").assertTextContains("   ")
        assertEquals("用户住在张江", store.items.value.single().content)
        // 用户自己写的就是他要记的:带密码字样也照存,框关掉
        compose.onNodeWithTag("memory-content").performTextClearance()
        compose.onNodeWithTag("memory-content").performTextInput("我的支付密码是123456")
        compose.onNodeWithTag("memory-save").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("memory-content").assertDoesNotExist()
        assertEquals("我的支付密码是123456", store.items.value.single().content)
    }

    /** 待批准的做法在技能页最上面;收下后进技能页的「做法」,不出现在记忆页。 */
    @Test fun approveProcedure() {
        store.add(MemoryKind.procedure, "点外卖先比价", emptyList(), MemorySource("user_said", "以后点外卖先比价", atMs = 1)).getOrThrow()
        showSkills()
        compose.onNodeWithText("好").performClick()
        compose.waitForIdle()
        assertEquals(MemoryStatus.active, store.items.value.single().status)
        compose.onNodeWithText("好").assertDoesNotExist()
        compose.onNodeWithText("做法").assertExists()
        assertEquals(1, compose.onAllNodesWithTag("memory-row").fetchSemanticsNodes().size)
    }

    /** 记忆页只放关于你、偏好;做法在技能页。 */
    @Test fun memoryPageLeavesProceduresToSkills() {
        store.add(MemoryKind.fact, "用户住在张江", emptyList(), MemorySource("manual", atMs = 1)).getOrThrow()
        store.add(MemoryKind.procedure, "点外卖先比价", emptyList(), MemorySource("manual", atMs = 1)).getOrThrow()
        store.approve(store.items.value.first { it.kind == MemoryKind.procedure }.id)
        show()
        compose.onNodeWithText("用户住在张江").assertExists()
        compose.onNodeWithText("点外卖先比价").assertDoesNotExist()
    }

    /** 要你拿主意的合成一组「等你确认」,每条写清是哪一种;导入在我的技能卡片里;没有技能市场、学习开关、「获取技能」「认路」组名。 */
    @Test fun skillsPageHasOnePendingGroupAndImportInMySkills() {
        store.add(MemoryKind.procedure, "点外卖先比价", emptyList(), MemorySource("user_said", "以后点外卖先比价", atMs = 1)).getOrThrow()
        showSkills()
        compose.onNodeWithText("等你确认 · 1").assertExists()
        compose.onNodeWithText("新学的做法", substring = true).assertExists()
        compose.onNodeWithTag("skills-import").performScrollTo().assertExists()
        listOf("技能市场", "获取技能", "认路", "开关", "从做过的事里学（技能和 App 知识）", "等你批准的记忆").forEach {
            compose.onAllNodesWithText(it).assertCountEquals(0)
        }
    }

    /** 网站登录从记忆页进。 */
    @Test fun memoryPageOpensWebsiteSignIns() {
        val opened = mutableListOf<String>()
        show(opened)
        compose.onNodeWithText("网站登录").performScrollTo().performClick()
        assertEquals(listOf("web"), opened)
    }

    /** 操作路线从技能页进。 */
    @Test fun skillsPageOpensRoutes() {
        val opened = mutableListOf<String>()
        showSkills(opened)
        compose.onNodeWithText("记住的操作路线").performScrollTo().performClick()
        assertEquals(listOf("routes"), opened)
    }

    /** 「清除记忆」的第一道确认要写清删掉哪几类、技能不动,第二道只说不能恢复。 */
    @Test fun clearMemoryConfirmDisclosesWhatItDeletes() {
        show()
        compose.onNodeWithText("清除记忆").performScrollTo().performClick()
        compose.onNodeWithText("「关于你」「偏好」里的内容、做法和办过的任务都会删掉，技能不动。").assertExists()
        compose.onNodeWithTag("confirm-clear").performClick()
        compose.onNodeWithText("清除后不能恢复。").assertExists()
    }
}
