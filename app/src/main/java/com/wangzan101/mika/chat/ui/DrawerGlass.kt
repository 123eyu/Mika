package com.wangzan101.mika.chat.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.wangzan101.mika.R
import com.wangzan101.mika.ui.theme.MikaIcons
import com.wangzan101.mika.ui.theme.MikaTheme
import com.wangzan101.mika.ui.theme.MikaType
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

private val PillShape = RoundedCornerShape(25.dp)

/** 浅色玻璃的底色:一点点灰。 */
private val LightGlass = Color(0xFFF1F1F4)

/**
 * 侧栏最底下的一条:搜索框和新对话两块玻璃,悬在对话列表上面,对话从下面滚过时透过玻璃模糊可见。
 * 正在搜索([searching])时键盘在下面,换成普通浅灰底的搜索框,右边是「取消」。
 * 还没有对话([canSearch] 为假)时只留新对话,靠右。
 */
@Composable
internal fun DrawerBottomBar(
    haze: HazeState,
    searching: Boolean,
    canSearch: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    onFocusChange: (Boolean) -> Unit,
    onCancel: () -> Unit,
    onNew: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = MikaTheme.colors
    Row(
        modifier.fillMaxWidth()
            .then(if (searching) Modifier.background(c.bg) else Modifier)
            // 搜索框和新对话的外沿和当前对话的浅灰底一样宽
            .padding(start = DrawerRowOuter, end = DrawerRowOuter, top = 8.dp, bottom = 12.dp)
            .testTag("drawer-bottom"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
    ) {
        if (canSearch) {
            val source = remember { MutableInteractionSource() }
            DrawerSearchField(
                query, onQueryChange,
                Modifier.weight(1f).then(
                    if (searching) Modifier.clip(PillShape).background(c.fill) else Modifier.glass(haze, PillShape, source),
                ),
                onFocusChange = onFocusChange,
                interactionSource = source,
            )
        }
        if (searching) {
            TextButton(onClick = onCancel, modifier = Modifier.testTag("drawer-search-cancel")) {
                Text(stringResource(R.string.cancel), style = MikaType.Body, color = c.ink)
            }
        } else {
            val source = remember { MutableInteractionSource() }
            Box(
                Modifier.size(DrawerBottomHeight).glass(haze, CircleShape, source)
                    .clickable(source, indication = null, role = Role.Button, onClickLabel = stringResource(R.string.chat_new), onClick = onNew)
                    .testTag("drawer-new"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(MikaIcons.New, stringResource(R.string.chat_new), Modifier.size(20.dp), tint = c.ink)
            }
        }
    }
}

/**
 * 一块玻璃:后面的内容模糊、提亮(安卓 12 起;更早的系统没有这种模糊,退回成几乎不透明的底)。
 * 浅色时玻璃带一点灰,不然白玻璃放在白底上分不出边;上边一道白高光、下边一圈极细的暗边,下面一层阴影让它浮起来。
 * 按下缩一点,松手带回弹。
 */
@Composable
private fun Modifier.glass(haze: HazeState, shape: Shape, interaction: InteractionSource): Modifier {
    val c = MikaTheme.colors
    val dark = c.bg.luminance() < 0.5f
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.955f else 1f, spring(dampingRatio = 0.5f, stiffness = 600f), label = "glass-press")
    val style = remember(c.bg, c.surface, dark) {
        HazeStyle(
            backgroundColor = c.bg,
            tints = listOf(HazeTint(if (dark) c.surface.copy(alpha = 0.55f) else LightGlass.copy(alpha = 0.8f))),
            blurRadius = 10.dp,
            noiseFactor = 0f,
            fallbackTint = HazeTint(if (dark) c.surface.copy(alpha = 0.94f) else LightGlass.copy(alpha = 0.96f)),
        )
    }
    val glow = Color.White.copy(alpha = if (dark) 0.10f else 0.35f)
    val rim = if (dark) {
        Brush.linearGradient(0f to Color.White.copy(alpha = 0.32f), 0.4f to Color.White.copy(alpha = 0.06f), 0.65f to Color.White.copy(alpha = 0.02f), 1f to Color.White.copy(alpha = 0.22f))
    } else {
        Brush.verticalGradient(0f to Color.White.copy(alpha = 0.95f), 0.45f to Color.Black.copy(alpha = 0.05f), 1f to Color.Black.copy(alpha = 0.075f))
    }
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .shadow(
            if (dark) 14.dp else 18.dp, shape,
            ambientColor = Color.Black.copy(alpha = if (dark) 0.5f else 0.16f),
            spotColor = Color.Black.copy(alpha = if (dark) 0.6f else 0.26f),
        )
        .clip(shape)
        .hazeEffect(haze, style)
        .drawBehind {
            drawRect(
                Brush.radialGradient(
                    listOf(glow, Color.Transparent),
                    center = Offset(size.width * 0.28f, -size.height * 0.1f),
                    radius = maxOf(size.width * 0.6f, size.height),
                ),
            )
        }
        .border(1.dp, rim, shape)
}
