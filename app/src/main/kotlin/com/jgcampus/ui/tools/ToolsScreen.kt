/* Copyright (c) 2026 JgCampus（嘉庚校园） */

package com.jgcampus.ui.tools

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable

/**
 * 工具箱主页：可用工具列表（点击进入二级页）。
 * 嘉庚版逐个换成本校接口：空教室（/pub/ 免登录）、宿舍用电（xyfw）已就绪；体测等后续接入。
 */
@Composable
fun ToolsScreen(onBack: () -> Unit) {
    var openFreeRoom by remember { mutableStateOf(false) }
    var openElectric by remember { mutableStateOf(false) }

    if (openFreeRoom) {
        FreeRoomScreen(onBack = { openFreeRoom = false })
        return
    }
    if (openElectric) {
        ElectricScreen(onBack = { openElectric = false })
        return
    }

    WipScaffold(title = "工具箱", onBack = onBack) {
        Column(Modifier.fillMaxWidth()) {
            ToolEntry(
                title = "空教室查询",
                subtitle = "按教学楼/星期/周次/节次查整段空闲教室（免登录）",
                onClick = { openFreeRoom = true },
            )
            HorizontalDivider(Modifier.padding(start = 16.dp))
            ToolEntry(
                title = "宿舍用电查询",
                subtitle = "电费余额与每日用量（校园服务在线，6h 低频刷新）",
                onClick = { openElectric = true },
            )
            HorizontalDivider(Modifier.padding(start = 16.dp))
        }
    }
}

@Composable
private fun ToolEntry(title: String, subtitle: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = scheme.onSurface)
        Text(subtitle, fontSize = 13.sp, color = scheme.onSurfaceVariant)
    }
}
