package com.wangzan101.mika.settings.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.wangzan101.mika.R
import com.wangzan101.mika.core.remote.TailscaleNode
import com.wangzan101.mika.diag.MikaLog
import com.wangzan101.mika.mcp.McpRuntime
import com.wangzan101.mika.mcp.ui.CommandText
import com.wangzan101.mika.settings.TailscaleConfig
import com.wangzan101.mika.ui.components.ButtonKind
import com.wangzan101.mika.ui.components.ButtonSize
import com.wangzan101.mika.ui.components.FooterNote
import com.wangzan101.mika.ui.components.GroupCard
import com.wangzan101.mika.ui.components.ListRow
import com.wangzan101.mika.ui.components.MikaButton
import com.wangzan101.mika.ui.components.MikaDialog
import com.wangzan101.mika.ui.components.MikaSwitch
import com.wangzan101.mika.ui.components.RowActions
import com.wangzan101.mika.ui.theme.MikaIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun TailscaleSection(runtime: McpRuntime, node: TailscaleNode, mcp: Boolean, onCopy: (String) -> Unit) {
    val config by runtime.tailscaleSettings.config.collectAsState()
    val state by node.state.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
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
    // 默认允许远程访问:第一次进远程页就打开(没进过的人不会在后台连 Tailscale)
    LaunchedEffect(Unit) { if (config.enabled == null) change { runtime.setTailscaleEnabled(true) } }
    val base = (state as? TailscaleNode.State.Ready)?.url
    TailscaleControls(config, state, busy, mcp,
        onEnabled = { on -> change { runtime.setTailscaleEnabled(on) } },
        onDeviceAccess = { on -> change { runtime.setTailscaleDeviceAccess(on) } },
        onOpen = { url -> runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } },
        onCopyAddress = { base?.let { onCopy(if (mcp) "$it/mcp" else it) } },
        onCopyConfig = { base?.let { b -> change {
            val text = if (mcp) McpRuntime.clientConfig("$b/mcp", runtime.settings.token()) else "mika connect --url $b --token-file /path/to/token"
            withContext(Dispatchers.Main) { onCopy(text) }
        } } },
        onCopyToken = { change { val token = runtime.settings.token(); withContext(Dispatchers.Main) { onCopy(token) } } },
        onLogout = { change { runtime.logoutTailscale() } },
        webAi = {
            val code by runtime.oauth.code.collectAsState()
            val clients by runtime.oauth.clients.collectAsState()
            RelayWebAi(base != null && config.on, code, clients, System.currentTimeMillis(), onNewCode = runtime.oauth::newCode,
                onRemove = { id -> change { runtime.oauth.remove(id) } }, onRevokeAll = { change { runtime.oauth.revokeAll() } })
        })
}

/** 纯展示与用户动作回调,测试不依赖真的 Tailscale。开关下面那一行随状态变:去登录、去开启公网、地址。 */
@Composable
internal fun TailscaleControls(config: TailscaleConfig, state: TailscaleNode.State, busy: Boolean, mcp: Boolean,
    onEnabled: (Boolean) -> Unit, onDeviceAccess: (Boolean) -> Unit, onOpen: (String) -> Unit,
    onCopyAddress: () -> Unit, onCopyConfig: () -> Unit, onCopyToken: () -> Unit, onLogout: () -> Unit,
    webAi: @Composable () -> Unit = {}) {
    var confirm by remember { mutableStateOf(false) }
    val on = config.on
    val status = when {
        !on -> stringResource(R.string.ts_off)
        state is TailscaleNode.State.Login -> stringResource(R.string.ts_wait_login)
        state is TailscaleNode.State.Funnel -> stringResource(R.string.ts_wait_funnel, state.user)
        state is TailscaleNode.State.Ready -> stringResource(R.string.ts_ready)
        state is TailscaleNode.State.Failed -> stringResource(R.string.ts_failed)
        else -> stringResource(R.string.ts_starting)
    }
    GroupCard {
        ListRow(MikaIcons.Link, stringResource(R.string.relay_enable), status, first = true) {
            MikaSwitch(on, onEnabled, Modifier.testTag("ts-enabled"), enabled = !busy)
        }
        if (on) when (state) {
            is TailscaleNode.State.Login -> {
                ListRow(MikaIcons.Person, stringResource(R.string.ts_login_title), stringResource(R.string.ts_login_sub))
                RowActions { MikaButton(stringResource(R.string.ts_login), { onOpen(state.url) }, size = ButtonSize.Small, modifier = Modifier.testTag("ts-login")) }
            }
            is TailscaleNode.State.Funnel -> {
                ListRow(MikaIcons.Globe, stringResource(R.string.ts_funnel_title), stringResource(R.string.ts_funnel_sub))
                if (state.url.isNotEmpty()) RowActions {
                    MikaButton(stringResource(R.string.ts_funnel), { onOpen(state.url) }, size = ButtonSize.Small, modifier = Modifier.testTag("ts-funnel"))
                }
            }
            is TailscaleNode.State.Ready -> {
                ListRow(null, stringResource(R.string.ts_device_access), stringResource(R.string.ts_device_access_sub)) {
                    MikaSwitch(config.deviceAccess, onDeviceAccess, Modifier.testTag("ts-device-access"), enabled = !busy)
                }
                ListRow(null, stringResource(R.string.ts_address), if (mcp) "${state.url}/mcp" else state.url, modifier = Modifier.testTag("ts-address"))
                RowActions {
                    MikaButton(stringResource(if (mcp) R.string.relay_copy_address else R.string.ts_copy_address), onCopyAddress, size = ButtonSize.Small, enabled = !busy)
                    MikaButton(stringResource(if (mcp) R.string.mcp_copy_config else R.string.mcp_copy_command), onCopyConfig, kind = ButtonKind.Tonal, size = ButtonSize.Small, enabled = !busy)
                }
                if (!mcp) RowActions {
                    MikaButton(stringResource(R.string.mcp_copy_token), onCopyToken, kind = ButtonKind.Tonal, size = ButtonSize.Small, enabled = !busy)
                }
                RowActions {
                    MikaButton(stringResource(R.string.ts_logout), { confirm = true }, kind = ButtonKind.Text, size = ButtonSize.Small, enabled = !busy,
                        modifier = Modifier.testTag("ts-logout"))
                }
            }
            else -> {}
        }
    }
    val ready = on && state is TailscaleNode.State.Ready
    if (ready && !mcp) CommandText("mika connect --url ${(state as TailscaleNode.State.Ready).url} --token-file /path/to/token")
    if (ready) FooterNote(stringResource(if (mcp) R.string.relay_client_help else R.string.relay_cli_help))
    FooterNote(stringResource(R.string.ts_intro))
    if (ready && mcp) webAi()
    if (confirm) MikaDialog(onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.ts_logout)) }, text = { Text(stringResource(R.string.ts_logout_body)) },
        confirmButton = { TextButton({ confirm = false; onLogout() }) { Text(stringResource(R.string.ts_logout)) } },
        dismissButton = { TextButton({ confirm = false }) { Text(stringResource(R.string.cancel)) } })
}
