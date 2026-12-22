/* Copyright (c) 2026 JgCampus（嘉庚校园） */

package com.jgcampus.ui.xk

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jgcampus.ui.theme.RadiusTokens
import com.jgcampus.ui.theme.TypeTokens
import com.jgcampus.ui.theme.semanticColors

/**
 * 选课筛选面板（Task 15A.5，PRD §2.20）：搜索（本地即搜）+ 星期 chips +
 * 节次 chips + 老师 chips（本地聚合）+ 有无闭卷三态。
 * 实现为选课页内联可折叠面板（lessons：material3 alpha 期 BottomSheet API 不稳，
 * 项目无 ModalBottomSheet 先例——语义等同 bottom sheet，形态真机验收时再调）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun XkFilterPanel(
    filter: XkFilter,
    teachers: List<String>,
    onChanged: (XkFilter) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        OutlinedTextField(
            value = filter.query,
            onValueChange = { onChanged(filter.copy(query = it)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("搜课程名 / 老师", fontSize = 13.sp) },
            textStyle = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(8.dp))
        ChipRow(
            title = "星期",
            chips = listOf("一" to 1, "二" to 2, "三" to 3, "四" to 4, "五" to 5, "六" to 6, "日" to 7),
            selected = filter.days,
            onToggle = { d ->
                val next = filter.days.toMutableSet().apply { if (!add(d)) remove(d) }
                onChanged(filter.copy(days = next))
            },
        )
        ChipRow(
            title = "节次",
            chips = listOf(
                "1" to 1, "2" to 2, "3" to 3, "4" to 4,
                "午1" to 51, "午2" to 52,
                "5" to 5, "6" to 6, "7" to 7, "8" to 8, "9" to 9, "10" to 10, "11" to 11,
            ),
            selected = filter.sections,
            onToggle = { s ->
                val next = filter.sections.toMutableSet().apply { if (!add(s)) remove(s) }
                onChanged(filter.copy(sections = next))
            },
        )
        if (teachers.isNotEmpty()) {
            ChipRow(
                title = "老师",
                chips = teachers.map { it to it },
                selected = filter.teachers,
                onToggle = { t ->
                    val next = filter.teachers.toMutableSet().apply { if (!add(t)) remove(t) }
                    onChanged(filter.copy(teachers = next))
                },
            )
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("考核", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = scheme.onSurfaceVariant)
            Spacer(Modifier.width(4.dp))
            XkFilterChip(
                label = "不限",
                selected = filter.closedExam == null,
                onClick = { onChanged(filter.copy(closedExam = null)) },
            )
            XkFilterChip(
                label = "有闭卷",
                selected = filter.closedExam == true,
                onClick = { onChanged(filter.copy(closedExam = true)) },
            )
            XkFilterChip(
                label = "无闭卷",
                selected = filter.closedExam == false,
                onClick = { onChanged(filter.copy(closedExam = false)) },
            )
        }
    }
}

/** 一行 chips（标题 + 横向滚动）。 */
@Composable
private fun <T> ChipRow(
    title: String,
    chips: List<Pair<String, T>>,
    selected: Set<T>,
    onToggle: (T) -> Unit,
) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Text(title, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(4.dp))
        chips.forEach { (label, value) ->
            XkFilterChip(
                label = label,
                selected = value in selected,
                onClick = { onToggle(value) },
            )
        }
    }
}

/**
 * 自定义筛选 chip（视觉规范）：选中=primary 实底白字，未选中=灰底。
 * 热区：minimumInteractiveComponentSize 把布局撑到 48dp（视觉胶囊仍 34dp 高，
 * 居中绘制），触摸区由系统按 48dp 扩展，相邻 chip 8dp 间距不会互相打架。
 */
@Composable
fun XkFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val sem = semanticColors()
    val bg = if (selected) scheme.primary else sem.neutralContainer
    val fg = if (selected) scheme.onPrimary else scheme.onSurfaceVariant
    Box(
        modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(RadiusTokens.pill))
            .background(bg)
            .clickable(role = Role.Checkbox, onClick = onClick)
            .semantics {
                contentDescription = label
                this.selected = selected
            }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = TypeTokens.labelLarge,
            fontWeight = FontWeight.Medium,
            color = fg,
            maxLines = 1,
        )
    }
}

/** 筛选摘要文案（折叠态显示）：「已筛选 3 门 · 星期 周二/周四 · 有闭卷」。 */
fun filterSummary(filter: XkFilter, matchCount: Int): String? {
    if (!filter.isActive) return null
    val parts = mutableListOf<String>()
    if (filter.query.isNotBlank()) parts.add("「${filter.query.trim()}」")
    if (filter.days.isNotEmpty()) {
        val names = listOf("", "周一", "周二", "周三", "周四", "周五", "周六", "周日")
        parts.add(filter.days.sorted().joinToString("/") { names[it] })
    }
    if (filter.sections.isNotEmpty()) {
        val label = { s: Int -> when (s) { 51 -> "午1"; 52 -> "午2"; else -> "$s" } }
        parts.add("节次 " + filter.sections.sorted().joinToString("/") { label(it) })
    }
    if (filter.teachers.isNotEmpty()) parts.add("老师 " + filter.teachers.joinToString("/"))
    when (filter.closedExam) {
        true -> parts.add("有闭卷")
        false -> parts.add("无闭卷")
        null -> {}
    }
    return "已筛选 $matchCount 门 · " + parts.joinToString(" · ")
}
