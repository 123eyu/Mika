package com.wangzan101.mika.settings.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.wangzan101.mika.R
import com.wangzan101.mika.core.model.usage.TokenBudgetLimits
import com.wangzan101.mika.settings.FeatureFlags
import com.wangzan101.mika.ui.components.ListRow
import com.wangzan101.mika.ui.components.MikaSwitch
import com.wangzan101.mika.ui.components.RowChevron
import com.wangzan101.mika.ui.components.RowValue
import com.wangzan101.mika.ui.theme.MikaIcons

/**
 * 模型页第一张卡里跟在「Token 用量」下面的两行:每个任务的 Token 预算、显示任务费用。
 * 用了多少、限多少、任务里要不要显示花了多少,都在模型页一处看。只画行,卡片由调用方给。
 */
@Composable
internal fun TaskCostRows() {
    val context = LocalContext.current
    val flags = remember { FeatureFlags.get(context) }
    var tokenBudget by remember { mutableStateOf(flags.taskTokenBudget()) }
    var showTaskCost by remember { mutableStateOf(flags.showTaskCost()) }
    var editing by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf("") }
    val onShowTaskCost: (Boolean) -> Unit = { flags.setShowTaskCost(it); showTaskCost = it }

    ListRow(
        MikaIcons.Data, stringResource(R.string.settings_task_token_budget),
        onClick = {
            custom = tokenBudget?.takeIf { it !in TokenBudgetLimits.PRESETS }?.toString().orEmpty()
            editing = true
        },
        modifier = Modifier.testTag("work-token-budget"),
    ) {
        RowValue(tokenBudget?.let(::tokenBudgetNumber) ?: stringResource(R.string.settings_token_budget_unlimited))
        RowChevron()
    }
    ListRow(
        MikaIcons.Eye, stringResource(R.string.settings_show_task_cost),
        onClick = { onShowTaskCost(!showTaskCost) },
    ) {
        MikaSwitch(showTaskCost, onShowTaskCost, Modifier.testTag("work-show-task-cost"))
    }

    if (editing) TokenBudgetDialog(
        title = stringResource(R.string.settings_task_token_budget),
        description = stringResource(R.string.settings_task_token_budget_sub),
        current = tokenBudget,
        custom = custom,
        onCustom = { custom = it.filter(Char::isDigit).take(9) },
        onPick = { flags.setTaskTokenBudget(it); tokenBudget = it; editing = false },
        onDismiss = { editing = false },
    )
}
