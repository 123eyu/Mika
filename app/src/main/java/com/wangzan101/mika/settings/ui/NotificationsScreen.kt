package com.wangzan101.mika.settings.ui

import com.wangzan101.mika.task.ParallelLimit
import com.wangzan101.mika.ui.components.FooterNote
import com.wangzan101.mika.memory.ui.Link

// ---------- 任务运行 ----------

/** 并行任务的设置:用户设的上限 [max](1–3),和设备此刻允许的 [limit]。 */
data class ParallelSetting(val max: Int, val limit: ParallelLimit)
