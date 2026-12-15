package com.wangzan101.mika.settings.ui

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.wangzan101.mika.R
import com.wangzan101.mika.core.remote.OAuthClientInfo
import com.wangzan101.mika.ui.components.ButtonKind
import com.wangzan101.mika.ui.components.ButtonSize
import com.wangzan101.mika.ui.components.FooterNote
import com.wangzan101.mika.ui.components.GroupCard
import com.wangzan101.mika.ui.components.GroupLabel
import com.wangzan101.mika.ui.components.ListRow
import com.wangzan101.mika.ui.components.MikaButton
import com.wangzan101.mika.ui.components.RowActions
import com.wangzan101.mika.ui.theme.MikaIcons
import com.wangzan101.mika.ui.theme.MikaTheme
import com.wangzan101.mika.ui.theme.MikaType

/**
 * 远程页里给网页版 AI(claude.ai、ChatGPT 等)的一组:授权码、已授权的 AI。连接地址就是上面那组的 MCP 地址,不再重复。
 * 远程访问关着时整组变淡、按钮不可点:那时授权页打不开,授权码也用不上。
 */
@Composable
internal fun RelayWebAi(enabled: Boolean, code: String, clients: List<OAuthClientInfo>, now: Long,
    onNewCode: () -> Unit, onRemove: (String) -> Unit, onRevokeAll: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.alpha(if (enabled) 1f else 0.45f)) {
        GroupLabel(stringResource(R.string.relay_web_title))
        GroupCard {
            ListRow(MikaIcons.Key, stringResource(R.string.relay_web_code), subtitle = stringResource(R.string.relay_web_code_sub), first = true) {
                Text(code.chunked(3).joinToString(" "), Modifier.testTag("relay-web-code"),
                    style = MikaType.Title.copy(fontSize = 24.sp, letterSpacing = 2.sp, fontWeight = FontWeight.SemiBold),
                    color = MikaTheme.colors.ink)
            }
            RowActions { MikaButton(stringResource(R.string.relay_web_new_code), onNewCode, kind = ButtonKind.Tonal, size = ButtonSize.Small, enabled = enabled) }
        }
        FooterNote(stringResource(if (enabled) R.string.relay_web_help else R.string.relay_web_off))
        if (clients.isNotEmpty()) {
            GroupLabel(stringResource(R.string.relay_web_clients))
            GroupCard {
                clients.forEachIndexed { i, c ->
                    val approved = DateUtils.formatDateTime(context, c.approvedAt, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH)
                    val parts = listOfNotNull(c.host.takeIf { it.isNotEmpty() }, stringResource(R.string.relay_web_approved, approved),
                        c.lastUsedAt?.let { stringResource(R.string.relay_web_used, DateUtils.getRelativeTimeSpanString(it, now, DateUtils.MINUTE_IN_MILLIS)) })
                    ListRow(null, c.name, subtitle = parts.joinToString(" · "), first = i == 0, titleMaxLines = 1) {
                        MikaButton(stringResource(R.string.relay_web_remove), { onRemove(c.id) }, kind = ButtonKind.Text, size = ButtonSize.Small)
                    }
                }
                RowActions { MikaButton(stringResource(R.string.relay_web_revoke_all), onRevokeAll, kind = ButtonKind.Text, size = ButtonSize.Small) }
            }
            FooterNote(stringResource(R.string.relay_web_remove_note))
        }
    }
}
