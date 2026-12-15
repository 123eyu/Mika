package com.wangzan101.mika.mcp.ui

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wangzan101.mika.R
import com.wangzan101.mika.core.remote.OAuthClientInfo
import com.wangzan101.mika.core.remote.RelayState
import com.wangzan101.mika.core.remote.TailscaleNode
import com.wangzan101.mika.mcp.McpRuntime
import com.wangzan101.mika.mcp.McpServerState
import com.wangzan101.mika.ui.components.ButtonKind
import com.wangzan101.mika.ui.components.ButtonSize
import com.wangzan101.mika.ui.components.FooterNote
import com.wangzan101.mika.ui.components.GroupCard
import com.wangzan101.mika.ui.components.GroupLabel
import com.wangzan101.mika.ui.components.ListRow
import com.wangzan101.mika.ui.components.MikaButton
import com.wangzan101.mika.ui.components.MikaDialog
import com.wangzan101.mika.ui.components.MikaSwitch
import com.wangzan101.mika.ui.components.RowActions
import com.wangzan101.mika.ui.components.RowChevron
import com.wangzan101.mika.ui.components.RowValue
import com.wangzan101.mika.ui.components.TileTone
import com.wangzan101.mika.ui.theme.MikaIcons
import com.wangzan101.mika.ui.theme.MikaTheme
import com.wangzan101.mika.ui.theme.MikaType

/*
 * 「连接 AI」各页。别的 AI 都经 MCP 连 Mika,路默认是远程连接(Tailscale),别的路(USB、Wi-Fi、自建网关)收在「其他连接方式」。
 * 一层一页:主页只说能不能连、地址是什么,下面「已接入的 AI」「接一个新的 AI」「其他连接方式」各一行。
 * 这里只是展示和用户动作回调,连法、鉴权都在 McpRuntime,页面不碰。
 */

/** 页内的几页;主页之外都从主页点进去,返回一层一层回来。 */
internal enum class ConnectPage { Home, Remote, Ais, Conversations, Add, Other, Gateway, Cli }

/** 一份只读的页面快照。 */
internal data class ConnectAiUi(
    val server: McpServerState,
    val usb: Boolean,
    val wifi: Boolean,
    val port: Int,
    val addresses: List<String> = emptyList(),
    val token: String? = null,
    /** 远程用 Tailscale(这台手机带了它、没改用自建网关);否则远程是自建网关。 */
    val tailscaleMode: Boolean = true,
    /** 点过「登录 Tailscale」、还没退出。 */
    val tailscaleOn: Boolean = false,
    val tailscale: TailscaleNode.State = TailscaleNode.State.Off,
    val relayPaired: Boolean = false,
    val relayEnabled: Boolean = false,
    val relayState: RelayState = RelayState.Off,
    /** 远程的公网地址(不带结尾斜杠),还没有时为空。 */
    val publicBase: String? = null,
    /** 经授权接入的 AI(网页版 AI 走授权码那一路)。 */
    val clients: List<OAuthClientInfo> = emptyList(),
    val code: String = "",
    /** 「别的 AI 的对话」有几段。 */
    val conversations: Int = 0,
    /** 「发一段话」复制的那段说明。 */
    val prompt: String = "",
) {
    val remoteOn: Boolean get() = if (tailscaleMode) tailscaleOn else relayPaired && relayEnabled
    val remoteReady: Boolean get() = remoteOn && (if (tailscaleMode) tailscale is TailscaleNode.State.Ready else relayState == RelayState.Online)
    /** 远程就绪时别的 AI 连的地址。 */
    val remoteMcp: String? get() = publicBase?.takeIf { remoteReady }?.let { it.trimEnd('/') + "/mcp" }
    val local: Boolean get() = usb || wifi
    private val localFailure: String? get() = (server as? McpServerState.Failed)?.message?.takeIf { local }
    /** 只在身边时的地址:USB 是本机回环(电脑上 adb forward 过来),Wi-Fi 是第一个本机地址。 */
    val localMcp: String? get() = when {
        wifi -> addresses.firstOrNull()?.let { McpRuntime.url(it, port) }
        usb -> McpRuntime.url("127.0.0.1", port)
        else -> null
    }
    /** 「填配置」用的地址:远程就绪用远程,否则开了 Wi-Fi 用本机地址;USB 要先在电脑上转端口,不给。 */
    val configUrl: String? get() = remoteMcp ?: if (wifi) addresses.firstOrNull()?.let { McpRuntime.url(it, port) } else null

    /** 主页顶上那张卡说什么。 */
    val hero: ConnectHero get() {
        val ts = tailscale
        return when {
            remoteReady -> ConnectHero.Ready(remoteMcp!!, (ts as? TailscaleNode.State.Ready)?.user.takeIf { tailscaleMode })
            remoteOn && tailscaleMode -> when (ts) {
                is TailscaleNode.State.Login -> ConnectHero.Login(ts.url)
                is TailscaleNode.State.Funnel -> ConnectHero.Funnel(ts.user, ts.url)
                is TailscaleNode.State.Failed -> ConnectHero.TailscaleFailed
                else -> ConnectHero.Starting
            }
            remoteOn -> ConnectHero.Gateway(relayState)
            localFailure != null -> ConnectHero.LocalFailed(localFailure!!)
            local -> ConnectHero.Local(localMcp.takeIf { server is McpServerState.Listening })
            else -> ConnectHero.Off
        }
    }
}

internal sealed interface ConnectHero {
    /** 远程就绪;[user] 是 Tailscale 账号(用自建网关时为空)。 */
    data class Ready(val address: String, val user: String?) : ConnectHero
    data object Starting : ConnectHero
    data class Login(val url: String) : ConnectHero
    data class Funnel(val user: String, val url: String) : ConnectHero
    data object TailscaleFailed : ConnectHero
    /** 用自建网关、开着但还没连上。 */
    data class Gateway(val state: RelayState) : ConnectHero
    /** 远程没开,只开了 USB 或 Wi-Fi;地址为空时还在开。 */
    data class Local(val address: String?) : ConnectHero
    data class LocalFailed(val message: String) : ConnectHero
    data object Off : ConnectHero
}

/** 页面上的用户动作。 */
internal class ConnectActions(
    val go: (ConnectPage) -> Unit = {},
    val home: () -> Unit = {},
    val copy: (String) -> Unit = {},
    val openUrl: (String) -> Unit = {},
    val startTailscale: () -> Unit = {},
    val cancelTailscale: () -> Unit = {},
    val logoutTailscale: () -> Unit = {},
    val usb: (Boolean) -> Unit = {},
    val wifi: (Boolean) -> Unit = {},
    val fixPort: () -> Unit = {},
    val regenerateToken: () -> Unit = {},
    val copyConfig: () -> Unit = {},
    val newCode: () -> Unit = {},
    val removeClient: (String) -> Unit = {},
    val revokeAll: () -> Unit = {},
    val openConversation: ((String) -> Unit)? = null,
    val openDocs: () -> Unit = {},
)

/** 页标题。 */
@Composable
internal fun ConnectPage.title(): String = stringResource(when (this) {
    ConnectPage.Home -> R.string.mcp_title
    ConnectPage.Remote -> R.string.mcp_relay_row
    ConnectPage.Ais -> R.string.connect_ais
    ConnectPage.Conversations -> R.string.mcp_external_title
    ConnectPage.Add -> R.string.connect_add
    ConnectPage.Other -> R.string.connect_other
    ConnectPage.Gateway -> R.string.connect_gateway
    ConnectPage.Cli -> R.string.connect_cli
})

// ---- 主页 ----

@Composable
internal fun ColumnScope.ConnectHome(ui: ConnectAiUi, a: ConnectActions, busy: Boolean = false) {
    Hero(ui, a, busy)
    Spacer(Modifier.height(4.dp))
    GroupCard {
        ListRow(MikaIcons.Person, stringResource(R.string.connect_ais), first = true, onClick = { a.go(ConnectPage.Ais) },
            modifier = Modifier.testTag("connect-ais")) {
            RowValue(if (ui.clients.isEmpty()) stringResource(R.string.connect_ais_none) else stringResource(R.string.connect_ais_count, ui.clients.size))
            RowChevron()
        }
        ListRow(MikaIcons.Plus, stringResource(R.string.connect_add), stringResource(R.string.connect_add_sub),
            onClick = { a.go(ConnectPage.Add) }, modifier = Modifier.testTag("connect-add")) { RowChevron() }
    }
    Spacer(Modifier.height(12.dp))
    GroupCard {
        ListRow(MikaIcons.Link, stringResource(R.string.connect_other), stringResource(R.string.connect_other_sub), first = true,
            onClick = { a.go(ConnectPage.Other) }, modifier = Modifier.testTag("connect-other")) { RowChevron() }
    }
}

@Composable
private fun Hero(ui: ConnectAiUi, a: ConnectActions, busy: Boolean) {
    val h = ui.hero
    val open = if (ui.tailscaleMode) a.startTailscale else ({ a.go(ConnectPage.Gateway) })
    GroupCard(Modifier.testTag("connect-hero")) {
        when (h) {
            is ConnectHero.Ready -> {
                ListRow(MikaIcons.Globe, stringResource(R.string.connect_ready_title),
                    if (h.user != null) stringResource(R.string.ts_ready_sub, h.user) else stringResource(R.string.connect_ready_gateway),
                    first = true, tone = TileTone.Ok,
                    onClick = { a.go(if (ui.tailscaleMode) ConnectPage.Remote else ConnectPage.Gateway) },
                    modifier = Modifier.testTag("connect-remote")) { RowChevron() }
                HeroBody { CopyField(h.address, stringResource(R.string.mcp_copy), { a.copy(h.address) }, mono = true, tag = "connect-address") }
            }
            is ConnectHero.Login -> {
                ListRow(MikaIcons.Globe, stringResource(R.string.ts_login_title), first = true, tone = TileTone.Warn)
                HeroBody(stringResource(R.string.ts_login_sub)) {
                    MikaButton(stringResource(R.string.ts_login), { a.openUrl(h.url) }, Modifier.fillMaxWidth().testTag("ts-login"))
                    Cancel(busy, a.cancelTailscale)
                }
            }
            is ConnectHero.Funnel -> {
                ListRow(MikaIcons.Globe, stringResource(R.string.ts_funnel_pending), first = true, tone = TileTone.Warn)
                HeroBody(stringResource(R.string.ts_funnel_body, h.user)) {
                    if (h.url.isNotEmpty()) MikaButton(stringResource(R.string.ts_funnel), { a.openUrl(h.url) }, Modifier.fillMaxWidth().testTag("ts-funnel"))
                }
            }
            ConnectHero.Starting -> {
                ListRow(MikaIcons.Globe, stringResource(R.string.ts_starting), first = true)
                HeroBody { Cancel(busy, a.cancelTailscale) }
            }
            ConnectHero.TailscaleFailed -> {
                ListRow(MikaIcons.Globe, stringResource(R.string.ts_failed), first = true, tone = TileTone.Bad)
                HeroBody(stringResource(R.string.connect_down_body)) {
                    MikaButton(stringResource(R.string.connect_check), { a.go(ConnectPage.Remote) }, kind = ButtonKind.Tonal, size = ButtonSize.Small)
                }
            }
            is ConnectHero.Gateway -> {
                ListRow(MikaIcons.Globe, stringResource(relayStatus(h.state)), first = true,
                    tone = if (h.state == RelayState.Unauthorized || h.state == RelayState.Incompatible) TileTone.Bad else TileTone.Neutral)
                HeroBody {
                    MikaButton(stringResource(R.string.connect_check), { a.go(ConnectPage.Gateway) }, kind = ButtonKind.Tonal, size = ButtonSize.Small)
                }
            }
            is ConnectHero.LocalFailed -> {
                ListRow(MikaIcons.Exclaim, stringResource(R.string.mcp_failed, h.message), first = true, tone = TileTone.Bad)
                HeroBody {
                    MikaButton(stringResource(R.string.mcp_change_port), a.fixPort, kind = ButtonKind.Tonal, size = ButtonSize.Small)
                }
            }
            is ConnectHero.Local -> {
                ListRow(MikaIcons.Usb, stringResource(if (h.address == null) R.string.mcp_starting else R.string.connect_local_title), first = true)
                HeroBody(stringResource(R.string.connect_local_sub)) {
                    if (h.address != null) CopyField(h.address, stringResource(R.string.mcp_copy), { a.copy(h.address) }, mono = true, tag = "connect-address")
                    MikaButton(stringResource(R.string.connect_open_remote), open, kind = ButtonKind.Tonal, size = ButtonSize.Small,
                        enabled = !busy, modifier = Modifier.testTag("connect-open-remote"))
                }
            }
            ConnectHero.Off -> {
                ListRow(MikaIcons.Globe, stringResource(R.string.connect_intro_title), first = true)
                HeroBody(stringResource(if (ui.tailscaleMode) R.string.connect_intro_body else R.string.connect_intro_body_gateway)) {
                    if (ui.tailscaleMode) MikaButton(stringResource(R.string.ts_login_title), a.startTailscale,
                        Modifier.fillMaxWidth().testTag("ts-start"), enabled = !busy)
                    else MikaButton(stringResource(R.string.connect_setup_remote), { a.go(ConnectPage.Gateway) },
                        Modifier.fillMaxWidth().testTag("connect-setup-gateway"))
                }
            }
        }
    }
}

private fun relayStatus(state: RelayState): Int = when (state) {
    RelayState.Online -> R.string.relay_online
    RelayState.Unauthorized -> R.string.relay_unauthorized
    RelayState.Incompatible -> R.string.relay_incompatible
    RelayState.Offline -> R.string.relay_offline
    else -> R.string.relay_connecting
}

@Composable
private fun HeroBody(text: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (text != null) Text(text, style = MikaType.Body, color = MikaTheme.colors.ink2)
        content()
    }
}

@Composable
private fun Cancel(busy: Boolean, onCancel: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        MikaButton(stringResource(R.string.ts_cancel), onCancel, kind = ButtonKind.Text, size = ButtonSize.Small, enabled = !busy,
            modifier = Modifier.testTag("ts-cancel"))
    }
}

/** 浅底的一条:左边内容,右边一个文字按钮(复制、换一个)。 */
@Composable
private fun CopyField(text: String, action: String, onAction: () -> Unit, mono: Boolean = false, tag: String? = null,
    label: String? = null, big: Boolean = false, enabled: Boolean = true) {
    val c = MikaTheme.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(11.dp)).background(c.fill)
        .padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (label != null) Text(label, Modifier.padding(end = 10.dp), style = MikaType.Hint, color = c.ink3)
        Text(text, Modifier.weight(1f).then(if (tag != null) Modifier.testTag(tag) else Modifier),
            style = if (big) MikaType.Title.copy(fontSize = 19.sp, letterSpacing = 3.sp, fontWeight = FontWeight.SemiBold) else MikaType.Caption,
            color = if (big) c.ink else c.ink2,
            fontFamily = if (mono) FontFamily.Monospace else null, maxLines = 1, overflow = TextOverflow.Ellipsis)
        MikaButton(action, onAction, kind = ButtonKind.Text, size = ButtonSize.Small, enabled = enabled,
            modifier = if (tag != null) Modifier.testTag("$tag-action") else Modifier)
    }
}

// ---- 远程连接(Tailscale) ----

@Composable
internal fun ColumnScope.ConnectRemote(ui: ConnectAiUi, a: ConnectActions, busy: Boolean = false) {
    var confirm by remember { mutableStateOf(false) }
    val ts = ui.tailscale
    GroupCard {
        when (ts) {
            is TailscaleNode.State.Ready -> {
                ListRow(MikaIcons.Globe, stringResource(R.string.ts_ready_title), stringResource(R.string.ts_ready_sub, ts.user), first = true, tone = TileTone.Ok)
                HeroBody { CopyField("${ts.url}/mcp", stringResource(R.string.mcp_copy), { a.copy("${ts.url}/mcp") }, mono = true, tag = "ts-address") }
            }
            is TailscaleNode.State.Failed -> ListRow(MikaIcons.Globe, stringResource(R.string.ts_failed), first = true, tone = TileTone.Bad)
            is TailscaleNode.State.Funnel -> ListRow(MikaIcons.Globe, stringResource(R.string.ts_wait_funnel, ts.user), first = true, tone = TileTone.Warn)
            else -> ListRow(MikaIcons.Globe, stringResource(R.string.ts_starting), first = true)
        }
    }
    if (ui.tailscaleOn) {
        Spacer(Modifier.height(12.dp))
        GroupCard {
            ListRow(null, stringResource(R.string.ts_logout), stringResource(R.string.ts_logout_sub), first = true,
                onClick = if (busy) null else ({ confirm = true }), modifier = Modifier.testTag("ts-logout"))
        }
    }
    if (confirm) MikaDialog(onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.ts_logout)) }, text = { Text(stringResource(R.string.ts_logout_body)) },
        confirmButton = { TextButton({ confirm = false; a.logoutTailscale() }) { Text(stringResource(R.string.ts_logout)) } },
        dismissButton = { TextButton({ confirm = false }) { Text(stringResource(R.string.cancel)) } })
}

// ---- 已接入的 AI ----

@Composable
internal fun ColumnScope.ConnectAis(ui: ConnectAiUi, a: ConnectActions, now: Long = System.currentTimeMillis()) {
    val context = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    GroupLabel(stringResource(R.string.connect_ais_authorized))
    GroupCard(Modifier.testTag("connect-clients")) {
        if (ui.clients.isEmpty()) ListRow(null, stringResource(R.string.connect_ais_empty), first = true)
        ui.clients.forEachIndexed { i, c ->
            val approved = DateUtils.formatDateTime(context, c.approvedAt, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH)
            val parts = listOfNotNull(c.host.takeIf { it.isNotEmpty() }, stringResource(R.string.relay_web_approved, approved),
                c.lastUsedAt?.let { stringResource(R.string.relay_web_used, DateUtils.getRelativeTimeSpanString(it, now, DateUtils.MINUTE_IN_MILLIS)) })
            ListRow(null, c.name, subtitle = parts.joinToString(" · "), first = i == 0, titleMaxLines = 1) {
                MikaButton(stringResource(R.string.relay_web_remove), { a.removeClient(c.id) }, kind = ButtonKind.Text, size = ButtonSize.Small)
            }
        }
        if (ui.clients.isNotEmpty()) RowActions {
            MikaButton(stringResource(R.string.relay_web_revoke_all), a.revokeAll, kind = ButtonKind.Text, size = ButtonSize.Small)
        }
    }
    if (ui.clients.isNotEmpty()) FooterNote(stringResource(R.string.relay_web_remove_note))

    GroupLabel(stringResource(R.string.connect_ais_token_group))
    GroupCard {
        ListRow(MikaIcons.Key, stringResource(R.string.mcp_token), ui.token?.let { it.take(6) + "…" + it.takeLast(4) } ?: "…", first = true)
        RowActions {
            MikaButton(stringResource(R.string.mcp_copy), { ui.token?.let(a.copy) }, size = ButtonSize.Small, enabled = ui.token != null,
                modifier = Modifier.testTag("connect-token-copy"))
            MikaButton(stringResource(R.string.mcp_regenerate), { confirm = true }, kind = ButtonKind.Tonal, size = ButtonSize.Small,
                modifier = Modifier.testTag("connect-token-new"))
        }
    }
    FooterNote(stringResource(R.string.connect_token_foot))

    Spacer(Modifier.height(12.dp))
    GroupCard {
        ListRow(MikaIcons.ListChecks, stringResource(R.string.mcp_external_title), first = true,
            onClick = { a.go(ConnectPage.Conversations) }, modifier = Modifier.testTag("external-conversations-open")) {
            if (ui.conversations > 0) RowValue(stringResource(R.string.mcp_external_count, ui.conversations))
            RowChevron()
        }
    }
    if (confirm) MikaDialog(
        onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.mcp_regenerate_title)) },
        text = { Text(stringResource(R.string.mcp_regenerate_body)) },
        confirmButton = { TextButton({ confirm = false; a.regenerateToken() }) { Text(stringResource(R.string.mcp_regenerate_confirm)) } },
        dismissButton = { TextButton({ confirm = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

// ---- 接一个新的 AI ----

/** 各种接法下列的产品名:用户认得的是名字,不是分类。名字是品牌,不翻译。 */
private val URL_PRODUCTS = listOf("claude.ai", "ChatGPT", "Today", "Manus")
private val TEXT_PRODUCTS = listOf("Claude Code", "Codex", "OpenClaw")
private val CONFIG_PRODUCTS = listOf("Claude Desktop", "Cursor", "Cherry Studio")

@Composable
internal fun ColumnScope.ConnectAdd(ui: ConnectAiUi, a: ConnectActions) {
    GroupLabel(stringResource(R.string.connect_add_find))
    Way(stringResource(R.string.connect_way_url), URL_PRODUCTS, stringResource(R.string.connect_way_url_how), "connect-way-url") {
        val mcp = ui.remoteMcp
        if (mcp != null) {
            CopyField(mcp, stringResource(R.string.mcp_copy), { a.copy(mcp) }, mono = true, tag = "connect-web-address")
            CopyField(ui.code.chunked(3).joinToString(" "), stringResource(R.string.relay_web_new_code), a.newCode,
                tag = "relay-web-code", label = stringResource(R.string.relay_web_code), big = true)
        } else NeedRemote(a)
    }
    Way(stringResource(R.string.connect_way_text), TEXT_PRODUCTS, stringResource(R.string.connect_way_text_how), "connect-way-text") {
        CopyField(stringResource(R.string.connect_way_text_field), stringResource(R.string.mcp_copy), { a.copy(ui.prompt) }, tag = "computer-copy-ai")
        val token = ui.token
        if (token != null) CopyField(token.take(6) + "…" + token.takeLast(4), stringResource(R.string.mcp_copy), { a.copy(token) },
            mono = true, label = stringResource(R.string.mcp_token), tag = "connect-text-token")
    }
    Way(stringResource(R.string.connect_way_config), CONFIG_PRODUCTS, stringResource(R.string.connect_way_config_how), "connect-way-config") {
        if (ui.configUrl != null && ui.token != null)
            CopyField(stringResource(R.string.connect_way_config_field), stringResource(R.string.mcp_copy), a.copyConfig, tag = "connect-copy-config")
        else NeedRemote(a)
    }
    FooterNote(stringResource(R.string.connect_add_foot))
}

@Composable
private fun NeedRemote(a: ConnectActions) {
    CopyField(stringResource(R.string.connect_need_remote), stringResource(R.string.connect_go_open), a.home)
}

/** 一种接法:一行小字是做什么,一行产品名,一句怎么做,下面一两条能复制的。 */
@Composable
private fun Way(kind: String, products: List<String>, how: String, tag: String, content: @Composable ColumnScope.() -> Unit) {
    val c = MikaTheme.colors
    GroupCard(Modifier.testTag(tag)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(kind, style = MikaType.Hint, color = c.ink3)
            // 名字里的空格换成不断行空格:换行只在名字之间
            Text(products.joinToString("  ·  ") { it.replace(' ', ' ') }, style = MikaType.BodyStrong, color = c.ink)
            Text(how, style = MikaType.Caption, color = c.ink2, modifier = Modifier.padding(bottom = 4.dp))
            content()
        }
    }
}

// ---- 其他连接方式 ----

@Composable
internal fun ColumnScope.ConnectOther(ui: ConnectAiUi, a: ConnectActions) {
    GroupLabel(stringResource(R.string.connect_near_group))
    GroupCard(note = if (ui.wifi) stringResource(R.string.mcp_wifi_foot) else null) {
        ListRow(MikaIcons.Usb, stringResource(R.string.mcp_usb_title), stringResource(R.string.mcp_usb_sub), first = true,
            onClick = { a.usb(!ui.usb) }) { MikaSwitch(ui.usb, a.usb, Modifier.testTag("mcp-usb")) }
        ListRow(MikaIcons.Wifi, stringResource(R.string.mcp_network_title), stringResource(R.string.mcp_wifi_sub),
            onClick = { a.wifi(!ui.wifi) }) { MikaSwitch(ui.wifi, a.wifi, Modifier.testTag("mcp-enabled")) }
        (ui.server as? McpServerState.Failed)?.takeIf { ui.local }?.let { f ->
            ListRow(MikaIcons.Exclaim, stringResource(R.string.mcp_failed, f.message), tone = TileTone.Bad)
            RowActions { MikaButton(stringResource(R.string.mcp_change_port), a.fixPort, kind = ButtonKind.Tonal, size = ButtonSize.Small) }
        }
        // 开了 Wi-Fi:本机地址列在开关下面,点一下复制
        if (ui.wifi) {
            if (ui.addresses.isEmpty()) ListRow(MikaIcons.Link, stringResource(R.string.mcp_no_address))
            ui.addresses.forEach { address ->
                val url = "http://$address:${ui.port}"
                ListRow(MikaIcons.Link, url, stringResource(R.string.mcp_address_copy), onClick = { a.copy(url) },
                    modifier = Modifier.testTag("computer-address"))
            }
        }
    }
    GroupLabel(stringResource(R.string.connect_far_group))
    GroupCard {
        ListRow(MikaIcons.Cloud, stringResource(R.string.connect_gateway), stringResource(R.string.connect_gateway_sub), first = true,
            onClick = { a.go(ConnectPage.Gateway) }, modifier = Modifier.testTag("connect-gateway")) {
            if (!ui.tailscaleMode && ui.relayPaired) RowValue(stringResource(R.string.connect_in_use))
            RowChevron()
        }
    }
    Spacer(Modifier.height(12.dp))
    GroupCard {
        ListRow(MikaIcons.Terminal, stringResource(R.string.connect_cli), stringResource(R.string.connect_cli_sub), first = true,
            onClick = { a.go(ConnectPage.Cli) }, modifier = Modifier.testTag("connect-cli")) { RowChevron() }
    }
}

// ---- 命令行和 Skill ----

@Composable
internal fun ColumnScope.ConnectCli(ui: ConnectAiUi, a: ConnectActions) {
    GroupCard {
        Text(stringResource(R.string.connect_cli_body), Modifier.fillMaxWidth().padding(16.dp), style = MikaType.Body, color = MikaTheme.colors.ink2)
    }
    Spacer(Modifier.height(12.dp))
    GroupCard {
        ListRow(MikaIcons.Key, stringResource(R.string.mcp_token), ui.token?.let { it.take(6) + "…" + it.takeLast(4) } ?: "…", first = true) {
            MikaButton(stringResource(R.string.mcp_copy), { ui.token?.let(a.copy) }, kind = ButtonKind.Text, size = ButtonSize.Small,
                enabled = ui.token != null, modifier = Modifier.testTag("connect-cli-token"))
        }
        ListRow(MikaIcons.Book, stringResource(R.string.connect_cli_docs), onClick = a.openDocs,
            modifier = Modifier.testTag("computer-manual")) { RowChevron() }
    }
}
