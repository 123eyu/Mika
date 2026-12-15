package com.wangzan101.mika.settings.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.wangzan101.mika.ChineseUi
import com.wangzan101.mika.core.remote.RelayState
import com.wangzan101.mika.settings.RelayConfig
import com.wangzan101.mika.settings.TailscaleConfig
import com.wangzan101.mika.core.remote.TailscaleNode
import com.wangzan101.mika.ui.components.PageScaffold
import com.wangzan101.mika.ui.theme.MikaTheme
import android.graphics.Bitmap
import androidx.test.platform.app.InstrumentationRegistry
import com.wangzan101.mika.core.remote.OAuthClientInfo
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class RelaySectionTest {
    @get:Rule(order = Int.MIN_VALUE) val chinese = ChineseUi()
    @get:Rule val compose = createComposeRule()
    private val config = mutableStateOf(RelayConfig())
    private val state = mutableStateOf(RelayState.Off)
    private val failure = mutableStateOf<RelayFailure?>(null)
    private val changes = mutableListOf<Boolean>()
    private val deviceChanges = mutableListOf<Boolean>()
    private var paired: Pair<String, String>? = null
    private var unpaired = 0
    private var copied = 0

    private fun page() {
        compose.setContent { MikaTheme {
            PageScaffold("远程", {}) {
                RelayControls(config.value, state.value, false, failure.value,
                    { url, code -> paired = url to code }, changes::add, { unpaired++ }, { copied++ }, { copied++ },
                    onDeviceAccess = deviceChanges::add)
            }
        } }
    }

    @Test fun pairingRequiresHttpsAndClearsCodeWithoutEnablingAccess() {
        page()
        compose.onNodeWithTag("relay-pair").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("relay-code").performTextInput("example-pairing-code")
        compose.onNodeWithTag("relay-pair").assertIsNotEnabled()
        compose.onNodeWithTag("relay-gateway").performTextInput("https://relay.example")
        compose.onNodeWithTag("relay-pair").performScrollTo().performClick()
        assertEquals("https://relay.example" to "example-pairing-code", paired)
        assertTrue(changes.isEmpty())
        compose.onNodeWithTag("relay-code").assertTextEquals("")
    }

    @Test fun pairedSettingsKeepTokensHiddenAndRequireExplicitEnableAndUnpair() {
        config.value = RelayConfig(gateway = "https://relay.example/")
        page()
        compose.onNodeWithText("已配对，远程访问未开启").assertIsDisplayed()
        compose.onNodeWithTag("relay-code").assertDoesNotExist()
        compose.onNodeWithTag("relay-enabled").performClick()
        assertEquals(listOf(true), changes)
        compose.onNodeWithTag("relay-device-access").performScrollTo().assertIsOff().performClick()
        assertEquals(listOf(true), deviceChanges)
        compose.onNodeWithText("复制 MCP 地址").performScrollTo().performClick()
        assertEquals(1, copied)
        compose.onNodeWithText("解除网关配对").performScrollTo().performClick()
        assertEquals(0, unpaired)
        compose.onNodeWithText("取消").performClick()
        assertEquals(0, unpaired)
    }

    @Test fun onlineAndRevokedStateAreShownAsObserved() {
        config.value = RelayConfig(true, "https://relay.example/")
        state.value = RelayState.Online
        page()
        compose.onNodeWithText("网关已连接，等待 CLI / MCP 请求").assertIsDisplayed()
        compose.runOnIdle { state.value = RelayState.Unauthorized }
        compose.onNodeWithText("配对已失效或被撤销，请重新配对网关").assertIsDisplayed()
        compose.runOnIdle { state.value = RelayState.Incompatible }
        compose.onNodeWithText("请将 Mika 与网关更新到匹配的版本").assertIsDisplayed()
    }

    @Test fun rejectedPairingCodeAndOtherFailuresAreToldApart() {
        page()
        compose.runOnIdle { failure.value = RelayFailure.PairingRejected }
        compose.onNodeWithText("网关拒绝了该配对码：可能填错、已过期或已被使用。请在网关重新生成配对码后再试。").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("未能完成，请检查网关地址、网络和配对码。解除配对失败时，远程访问已关闭；请重试或在网关撤销这台手机。").assertDoesNotExist()
        compose.runOnIdle { failure.value = RelayFailure.Generic }
        compose.onNodeWithText("未能完成，请检查网关地址、网络和配对码。解除配对失败时，远程访问已关闭；请重试或在网关撤销这台手机。").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("网关拒绝了该配对码：可能填错、已过期或已被使用。请在网关重新生成配对码后再试。").assertDoesNotExist()
    }

    /** 网关限流:只提示等一分钟,不说配对码被拒,也不让人去查地址、网络和配对码。 */
    @Test fun rateLimitedPairingAsksToWaitInstead() {
        page()
        compose.runOnIdle { failure.value = RelayFailure.PairingRateLimited }
        compose.onNodeWithText("网关收到的配对请求太多，拒绝了这一次。请等一分钟后再试。").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("网关拒绝了该配对码：可能填错、已过期或已被使用。请在网关重新生成配对码后再试。").assertDoesNotExist()
        compose.onNodeWithText("未能完成，请检查网关地址、网络和配对码。解除配对失败时，远程访问已关闭；请重试或在网关撤销这台手机。").assertDoesNotExist()
    }

    @Test fun webAiGroupShowsCodeAndAuthorizedClientsOnlyOnMcpPage() {
        config.value = RelayConfig(enabled = true, gateway = "https://relay.example/")
        val removed = mutableListOf<String>()
        var newCodes = 0
        val now = 1_800_000_000_000L
        compose.setContent { MikaTheme {
            PageScaffold("连接电脑", {}) {
                RelayControls(config.value, RelayState.Online, false, null, { _, _ -> }, {}, {}, {}, {}, webAi = {
                    RelayWebAi(true, "482913",
                        listOf(OAuthClientInfo("c1", "Claude", "claude.ai", now - 3_600_000, now - 180_000),
                            OAuthClientInfo("c2", "ChatGPT", "chatgpt.com", now - 2 * 86_400_000, null)), now,
                        { newCodes++ }, removed::add, {})
                })
            }
        } }
        compose.onNodeWithTag("relay-web-code").performScrollTo().assertTextEquals("482 913")
        compose.onNodeWithText("复制连接地址").assertDoesNotExist()
        compose.onNodeWithText("换一个").performScrollTo().performClick()
        compose.onNodeWithText("Claude").performScrollTo()
        compose.onAllNodesWithText("移除")[0].performClick()
        assertEquals(listOf("c1"), removed)
        assertEquals(1, newCodes)
    }

    /** 用 Tailscale:开关下面那一行随状态变(去登录 → 去开启公网 → 地址),就绪时才有网页版 AI 一组。 */
    @Test fun tailscaleWalksFromSignInToPublicAddress() {
        val ts = mutableStateOf<TailscaleNode.State>(TailscaleNode.State.Login("https://login.tailscale.com/a/x"))
        val tsConfig = mutableStateOf(TailscaleConfig(mode = "tailscale", enabled = true))
        val opened = mutableListOf<String>()
        var mode = "tailscale"
        var loggedOut = 0
        compose.setContent { MikaTheme {
            PageScaffold("远程", {}) {
                RemoteModePicker(mode) { mode = it }
                TailscaleControls(tsConfig.value, ts.value, false, mcp = true,
                    onEnabled = {}, onDeviceAccess = { tsConfig.value = tsConfig.value.copy(deviceAccess = it) }, onOpen = opened::add,
                    onCopyAddress = { copied++ }, onCopyConfig = {}, onCopyToken = {}, onLogout = { loggedOut++ },
                    webAi = { androidx.compose.material3.Text("WEB-AI") })
            }
        } }
        compose.onNodeWithText("用 Tailscale").assertIsDisplayed()
        compose.onNodeWithText("等你登录 Tailscale").assertIsDisplayed()
        compose.onNodeWithTag("ts-login").performClick()
        compose.onNodeWithText("WEB-AI").assertDoesNotExist()

        ts.value = TailscaleNode.State.Funnel("https://login.tailscale.com/f/funnel?node=n", "me@github")
        compose.onNodeWithText("已登录 me@github，还差公网访问").assertIsDisplayed()
        compose.onNodeWithTag("ts-funnel").performClick()
        assertEquals(listOf("https://login.tailscale.com/a/x", "https://login.tailscale.com/f/funnel?node=n"), opened)

        ts.value = TailscaleNode.State.Ready("https://mika.tail1.ts.net", "me@github")
        compose.onNodeWithText("已连上，等待请求").assertIsDisplayed()
        compose.onNodeWithText("https://mika.tail1.ts.net/mcp").assertIsDisplayed()
        compose.onNodeWithText("WEB-AI").performScrollTo()
        compose.onNodeWithTag("ts-device-access").performScrollTo().performClick()
        assertFalse(tsConfig.value.deviceAccess)
        compose.onNodeWithText("复制 MCP 地址").performScrollTo().performClick()
        assertEquals(1, copied)
        InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()?.let { bitmap ->
            val dir = InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null)
            File(dir, "relay-tailscale.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
        compose.onNodeWithTag("ts-logout").performScrollTo().performClick()
        compose.onAllNodes(hasText("退出 Tailscale") and hasClickAction()).onLast().performClick()
        assertEquals(1, loggedOut)

        compose.onNodeWithText("自建网关").performScrollTo().performClick()
        assertEquals("gateway", mode)
    }
}
