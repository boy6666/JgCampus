/* Copyright (c) 2026 JgCampus（嘉庚校园） */

package com.jgcampus.ui.xk

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jgcampus.core.model.XkCourseClass

/**
 * 筛选结果行（Task 15A.5，PRD §2.20）：课程班名 + 考核摘要徽标
 * （[无闭卷]绿 / [期末闭卷50%]橙）+ 老师/时间/学分 + 添加。
 * 点击行进详情（Task 15A.6）；「添加」直接进候选（冲突预检也随 15A.6）。
 */
@Composable
fun XkResultRow(
    cls: XkCourseClass,
    badge: XkExamBadge?,
    noSyllabus: Boolean = false,
    alreadySelected: Boolean,
    onTap: () -> Unit,
    onAdd: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onTap)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                cls.baseName,
                fontSize = 14.sp, fontWeight = FontWeight.Medium,
                color = scheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (badge == null && noSyllabus) {
                Text(
                    "[未匹配大纲]",
                    fontSize = 11.sp, fontWeight = FontWeight.Medium,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier
                        .background(scheme.onSurfaceVariant.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            badge?.let {
                Text(
                    "[${it.label}]",
                    fontSize = 11.sp, fontWeight = FontWeight.Medium,
                    color = if (it.closed) Color(0xFFFF9500) else Color(0xFF34C759),
                    modifier = Modifier
                        .background(
                            (if (it.closed) Color(0xFFFF9500) else Color(0xFF34C759)).copy(alpha = 0.12f),
                            RoundedCornerShape(6.dp),
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                if (alreadySelected) "已选" else "添加",
                fontSize = 13.sp, fontWeight = FontWeight.Medium,
                color = if (alreadySelected) scheme.onSurfaceVariant else scheme.primary,
                modifier = Modifier.clickable(enabled = !alreadySelected, onClick = onAdd),
            )
        }
        Text(
            buildString {
                append(cls.teacher.ifEmpty { "教师待定" })
                append(" · ")
                append(cls.timeText.ifEmpty { "时间待定" })
                append(" · ")
                append(cls.credit)
                append(" 学分")
                if (cls.enrolled >= 0) {
                    append(" · 已报 ")
                    append(cls.enrolled)
                    append("/")
                    append(cls.limit)
                }
            },
            fontSize = 12.sp, color = scheme.onSurfaceVariant,
        )
    }
}
