package com.jgcampus.ui.tools

import androidx.compose.runtime.Composable
import com.jgcampus.ui.LocalPageHost

/**
 * 嘉庚版工具箱（占位）：GzmtuView 的电费/体测工具绑定其正方接口，
 * 嘉庚版将逐个换成本校接口（xyfw 电费、tyxt 体测），先给空壳页保编译。
 */
@Composable
fun ToolsScreen(onBack: () -> Unit) {
    WipScaffold(title = "工具箱", onBack = onBack)
}
