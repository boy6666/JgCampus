/* Copyright (c) 2026 JgCampus（嘉庚校园） */

package com.jgcampus.ui.xk

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 首次拉取引导卡（Task 15A.7，PRD §2.20）：未拉数据时引导全量拉取
 * （课程班 7 页 + 大纲 n/188 进度），完成后离线可用；刷新受 60s 节流门约束。
 */
@Composable
fun XkBootstrapCard(
    progressText: String?,
    throttleText: String?,
    errorText: String?,
    busy: Boolean,
    onStart: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(2.dp))
        Text(
            "搭建你的下学期课表",
            fontSize = 16.sp, fontWeight = FontWeight.Medium, color = scheme.onSurface,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "首次拉取会读取全部选课轮次的课程班（创新创业/通识/技能/专业，各约 7 页）" +
                "与执行大纲，之后离线可用；拉取一次即可，手动刷新限 60 秒一次。",
            fontSize = 13.sp, color = scheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            when {
                busy -> progressText ?: "拉取中…"
                throttleText != null -> throttleText
                else -> "拉取全部轮次数据"
            },
            fontSize = 15.sp, fontWeight = FontWeight.Medium,
            color = if (busy || throttleText != null) scheme.onSurfaceVariant else scheme.primary,
            modifier = Modifier
                .clickable(enabled = !busy && throttleText == null, onClick = onStart)
                .background(
                    scheme.primary.copy(alpha = if (busy || throttleText != null) 0.06f else 0.12f),
                    RoundedCornerShape(12.dp),
                )
                .padding(horizontal = 20.dp, vertical = 10.dp),
        )
        errorText?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, fontSize = 12.sp, color = scheme.error)
        }
    }
}
