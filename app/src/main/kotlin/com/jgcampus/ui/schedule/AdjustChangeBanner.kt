/* Copyright (c) 2026 JgCampus（嘉庚校园） */

package com.jgcampus.ui.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jgcampus.ui.wallpaper.Wallpaper

/**
 * 调课变化提示条（规格 v1.1 Task 3.3）：DailySync.syncAdjust 的 diff 摘要，
 * 点按展开明细（对话框由调用方 overlay 渲染）；关闭后 [com.jgcampus.ui.sync.DailySync.adjustSummaries] 清空。
 */
@Composable
fun AdjustChangeBanner(
    count: Int,
    onClick: () -> Unit,
) {
    val ink = Wallpaper.adaptiveInk(MaterialTheme.colorScheme.onSurfaceVariant)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.EventRepeat,
            contentDescription = null,
            modifier = Modifier.padding(end = 8.dp),
            tint = ink,
        )
        Text(
            "调课变化 $count 条 · 点按查看",
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = ink,
        )
    }
}
