package com.wangzan101.mika.settings.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wangzan101.mika.R
import com.wangzan101.mika.core.remote.TailscaleNode
import com.wangzan101.mika.diag.MikaLog
import com.wangzan101.mika.mcp.McpRuntime
import com.wangzan101.mika.settings.TailscaleConfig
import com.wangzan101.mika.ui.components.ButtonKind
import com.wangzan101.mika.ui.components.ButtonSize
import com.wangzan101.mika.ui.components.GroupCard
import com.wangzan101.mika.ui.components.ListRow
import com.wangzan101.mika.ui.components.MikaButton
import com.wangzan101.mika.ui.components.MikaDialog
import com.wangzan101.mika.ui.components.TileTone
import com.wangzan101.mika.ui.theme.MikaIcons
import com.wangzan101.mika.ui.theme.MikaTheme
import com.wangzan101.mika.ui.theme.MikaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 「远程连接 › 用 Tailscale」。没点「登录 Tailscale」之前不碰 Tailscale;点了才打开节点,拿到登录网址就直接打开浏览器。
 * 登录就是要用,没有另外的「允许远程访问」开关;不用了就「退出 Tailscale」。
 */
@Composable
internal fun TailscaleSection(runtime: McpRuntime, node: TailscaleNode, onCopy: (String) -> Unit, onUseGateway: () -> Unit) {
    val config by runtime.tailscaleSettings.config.collectAsState()
    val state by node.state.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    // 点了「登录 Tailscale」、还在等登录网址:网址一到就替用户打开
    var openLogin by rememberSaveable { mutableStateOf(false) }
    fun open(url: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    fun change(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try { withContext(Dispatchers.IO) { action() } }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { MikaLog.w("RelayTailscale", "remote change failed", e) }
            finally { busy = false }
        }
    }
    LaunchedEffect(openLogin, state) {
        val s = state
        if (openLogin && s is TailscaleNode.State.Login) { openLogin = false; open(s.url) }
        else if (openLogin && (s is TailscaleNode.State.Funnel || s is TailscaleNode.State.Ready)) openLogin = false
    }
    val base = (state as? TailscaleNode.State.Ready)?.url
    TailscaleControls(config, state, busy,
        onStart = { openLogin = true; change { runtime.setTailscaleEnabled(true) } },
        onCancel = { openLogin = false; change { runtime.setTailscaleEnabled(false) } },
        onOpen = { open(it) },
        onUseGateway = onUseGateway,
        onCopyAddress = { base?.let { onCopy("$it/mcp") } },
        onCopyConfig = { base?.let { b -> change {
            val text = McpRuntime.clientConfig("$b/mcp", runtime.settings.token())
            withContext(Dispatchers.Main) { onCopy(text) }
        } } },
        onLogout = { change { runtime.logoutTailscale() } },
        webAi = {
            val code by runtime.oauth.code.collectAsState()
            val clients by runtime.oauth.clients.collectAsState()
            RelayWebAi(true, code, clients, System.currentTimeMillis(), onNewCode = runtime.oauth::newCode,
                onRemove = { id -> change { runtime.oauth.remove(id) } }, onRevokeAll = { change { runtime.oauth.revokeAll() } })
        })
}

/** 纯展示与用户动作回调,测试不依赖真的 Tailscale。一张主卡随状态变:还没开、登录、开公网、就绪。 */
@Composable
internal fun TailscaleControls(config: TailscaleConfig, state: TailscaleNode.State, busy: Boolean,
    onStart: () -> Unit, onCancel: () -> Unit, onOpen: (String) -> Unit, onUseGateway: () -> Unit,
    onCopyAddress: () -> Unit, onCopyConfig: () -> Unit, onLogout: () -> Unit,
    webAi: @Composable () -> Unit = {}) {
    var confirm by remember { mutableStateOf(false) }
    if (!config.on) {
        Hero(stringResource(R.string.ts_intro_title), stringResource(R.string.ts_intro_body)) {
            MikaButton(stringResource(R.string.ts_login_title), onStart, Modifier.fillMaxWidth().testTag("ts-start"), enabled = !busy)
        }
        Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
            MikaButton(stringResource(R.string.relay_use_gateway), onUseGateway, kind = ButtonKind.Text, size = ButtonSize.Small,
                modifier = Modifier.testTag("remote-use-gateway"))
        }
        return
    }
    when (state) {
        is TailscaleNode.State.Login -> Hero(stringResource(R.string.ts_login_title), stringResource(R.string.ts_login_sub), TileTone.Warn) {
            MikaButton(stringResource(R.string.ts_login), { onOpen(state.url) }, Modifier.fillMaxWidth().testTag("ts-login"))
            Cancel(busy, onCancel)
        }
        is TailscaleNode.State.Funnel -> Hero(stringResource(R.string.ts_funnel_pending), stringResource(R.string.ts_funnel_body, state.user), TileTone.Warn) {
            if (state.url.isNotEmpty()) MikaButton(stringResource(R.string.ts_funnel), { onOpen(state.url) }, Modifier.fillMaxWidth().testTag("ts-funnel"))
        }
        is TailscaleNode.State.Ready -> {
            Hero(stringResource(R.string.ts_ready_title), stringResource(R.string.ts_ready_sub, state.user), TileTone.Ok) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(MikaTheme.colors.fill)
                    .padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${state.url}/mcp", Modifier.weight(1f).testTag("ts-address"), style = MikaType.Hint, color = MikaTheme.colors.ink2,
                        fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    MikaButton(stringResource(R.string.mcp_copy), onCopyAddress, kind = ButtonKind.Text, size = ButtonSize.Small, enabled = !busy,
                        modifier = Modifier.testTag("ts-copy-address"))
                }
                MikaButton(stringResource(R.string.mcp_copy_config), onCopyConfig, Modifier.fillMaxWidth(), kind = ButtonKind.Tonal, enabled = !busy)
                Text(stringResource(R.string.ts_ready_hint), Modifier.fillMaxWidth().padding(top = 8.dp),
                    style = MikaType.Hint, color = MikaTheme.colors.ink3, textAlign = TextAlign.Center)
            }
            webAi()
        }
        is TailscaleNode.State.Failed -> Hero(stringResource(R.string.ts_failed), null, TileTone.Bad) {}
        else -> Hero(stringResource(R.string.ts_starting), null) { Cancel(busy, onCancel) }
    }
    if (state !is TailscaleNode.State.Login && state !is TailscaleNode.State.Starting && state !is TailscaleNode.State.Off) {
        Spacer(Modifier.height(12.dp))
        GroupCard {
            ListRow(null, stringResource(R.string.ts_logout), stringResource(R.string.ts_logout_sub), first = true,
                onClick = if (busy) null else ({ confirm = true }), modifier = Modifier.testTag("ts-logout"))
        }
    }
    if (confirm) MikaDialog(onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.ts_logout)) }, text = { Text(stringResource(R.string.ts_logout_body)) },
        confirmButton = { TextButton({ confirm = false; onLogout() }) { Text(stringResource(R.string.ts_logout)) } },
        dismissButton = { TextButton({ confirm = false }) { Text(stringResource(R.string.cancel)) } })
}

/** 远程页的主卡:一行标题(带状态色),一段说明,下面是这一步要点的按钮。 */
@Composable
private fun Hero(title: String, body: String?, tone: TileTone = TileTone.Neutral, actions: @Composable () -> Unit) {
    GroupCard(Modifier.testTag("remote-hero")) {
        ListRow(MikaIcons.Globe, title, first = true, tone = tone)
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (body != null) Text(body, style = MikaType.Body, color = MikaTheme.colors.ink2)
            actions()
        }
    }
}

@Composable
private fun Cancel(busy: Boolean, onCancel: () -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        MikaButton(stringResource(R.string.ts_cancel), onCancel, kind = ButtonKind.Text, size = ButtonSize.Small, enabled = !busy,
            modifier = Modifier.testTag("ts-cancel"))
    }
}
