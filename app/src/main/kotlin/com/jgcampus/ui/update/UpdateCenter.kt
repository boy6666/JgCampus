/* Copyright (c) 2026 JgCampus（嘉庚校园） */

package com.jgcampus.ui.update

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 更新中心桩：嘉庚版暂无应用内更新分发渠道（排期待定）。
 * 保持既定调用形状：checking 恒 false，check/autoCheck no-op。
 */
object UpdateCenter {
    var checking by mutableStateOf(false)
        private set

    fun autoCheck(context: Context) {}

    fun check(context: Context, manual: Boolean) {}
}

/** 更新对话框宿主：桩实现不渲染任何内容。 */
@Composable
fun UpdateDialogHost() {
}
