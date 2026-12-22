/* Copyright (c) 2026 JgCampus（嘉庚校园） */

package com.jgcampus.ui.xk

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jgcampus.core.model.XkCourseClass
import com.jgcampus.ui.theme.RadiusTokens
import com.jgcampus.ui.theme.TypeTokens
import com.jgcampus.ui.theme.appCardBase
import com.jgcampus.ui.theme.semanticColors

/**
 * 筛选结果卡（Task 15A.5，PRD §2.20）：radius-md 实色卡，第一行课程名 + 考核徽标 +
 * 添加/已选胶囊按钮，第二行老师/时间/学分等元数据。
 * 已选态加 1dp primary 描边。点击卡进详情（Task 15A.6）；「添加」直接进候选。
 *
 * 无障碍（第二轮）：卡片与「添加」胶囊是两个**互不重叠**的可点区域（中间 8dp 间隔，
 * 卡区 ≥48dp）——「添加」不再嵌在卡的可点区里，避免误触进详情；
 * 卡节点读出「《课程名》，教师，时间，学分」，胶囊读「添加《课程名》/已选《课程名》」
 * （已选为 disabled，读屏会念「已停用」）。
 */
@Composable
fun XkResultRow(
    cls: XkCourseClass,
    badge: XkExamBadge?,
    alreadySelected: Boolean,
    onTap: () -> Unit,
    onAdd: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(RadiusTokens.md)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(shape)
            .background(appCardBase())
            .then(
                if (alreadySelected) {
                    Modifier.border(1.dp, scheme.primary, shape)
                } else {
                    Modifier
                },
            )
            .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 卡区（课程名 + 徽标 + 元数据）：独立可点，最小 48dp
        Column(
            Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(RadiusTokens.sm))
                .clickable(role = Role.Button, onClickLabel = "查看课程班详情", onClick = onTap)
                .semantics(mergeDescendants = true) {
                    contentDescription = buildString {
                        append("《${cls.baseName}》")
                        badge?.let { append("，${it.label}") }
                        append("，${cls.teacher.ifEmpty { "教师待定" }}")
                        append("，${cls.timeText.ifEmpty { "时间待定" }}")
                        append("，${cls.credit} 学分")
                    }
                }
                .padding(start = 4.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    cls.baseName,
                    fontSize = TypeTokens.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                badge?.let {
                    Spacer(Modifier.width(6.dp))
                    ExamBadgeChip(it)
                }
            }
            Spacer(Modifier.height(4.dp))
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
                fontSize = TypeTokens.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
        }
        // 与卡区隔开 8dp：两个可点区域不重叠，误触不会进详情
        Spacer(Modifier.width(8.dp))
        AddPill(
            alreadySelected = alreadySelected,
            courseName = cls.baseName,
            onAdd = onAdd,
        )
    }
}

/** 考核徽标：无闭卷 success / 有闭卷 warning（去掉方括号，浅底 + 深色文字）。 */
@Composable
private fun ExamBadgeChip(badge: XkExamBadge) {
    val sem = semanticColors()
    val bg = if (badge.closed) sem.warningContainer else sem.successContainer
    val fg = if (badge.closed) sem.onWarningContainer else sem.onSuccessContainer
    Text(
        badge.label,
        fontSize = TypeTokens.micro,
        fontWeight = FontWeight.Medium,
        color = fg,
        modifier = Modifier
            .clip(RoundedCornerShape(RadiusTokens.xs))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/**
 * 添加/已选胶囊：添加=primaryContainer 底，已选=neutral 灰底；热区 ≥48dp。
 * 语义：「添加《课程名》」/「已选《课程名》」（已选为 disabled，读屏会念「已停用」）。
 */
@Composable
private fun AddPill(alreadySelected: Boolean, courseName: String, onAdd: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val sem = semanticColors()
    val bg = if (alreadySelected) sem.neutralContainer else scheme.primaryContainer
    val fg = if (alreadySelected) sem.onNeutralContainer else scheme.onPrimaryContainer
    Box(
        Modifier
            .clip(RoundedCornerShape(RadiusTokens.pill))
            .background(bg)
            .clickable(
                enabled = !alreadySelected,
                role = Role.Button,
                onClickLabel = "加入已选",
                onClick = onAdd,
            )
            .semantics {
                contentDescription = if (alreadySelected) {
                    "已选《$courseName》"
                } else {
                    "添加《$courseName》"
                }
            }
            .heightIn(min = 48.dp)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (alreadySelected) "已选" else "添加",
            fontSize = TypeTokens.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = fg,
            maxLines = 1,
        )
    }
}
