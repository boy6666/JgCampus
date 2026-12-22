/* Copyright (c) 2026 JgCampus（嘉庚校园） */

package com.jgcampus.ui.xk

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.jgcampus.core.model.AssessmentComponent
import com.jgcampus.core.model.XkCourseClass
import com.jgcampus.data.store.SyllabusEntry
import com.jgcampus.ui.glass.GlassDialog
import com.jgcampus.ui.theme.semanticColors
import java.time.format.DateTimeFormatter

/**
 * 课程班详情（Task 15A.6，PRD §2.20）：班级信息 + 多版本执行大纲 tabs
 * （考核要求表：构成/方式/比例/时长/标准）+ 冲突预检卡（双源求交，只提示不代提交）
 * + 添加/移除/换班操作。
 */
@Composable
fun CourseClassDetailDialog(
    cls: XkCourseClass,
    syllabusEntries: List<SyllabusEntry>,
    clashTexts: List<String>,
    alreadySelected: Boolean,
    /** 同课名其他班（换班候选，含本班用于高亮）。 */
    siblings: List<XkCourseClass>,
    onDismiss: () -> Unit,
    onToggleSelect: () -> Unit,
    onSwapTo: (XkCourseClass) -> Unit,
) {
    // remember(cls.id)：同一个调用点换课程班时必须复位，否则会带着上一个班的页签/待确认状态
    var showSiblings by remember(cls.id) { mutableIntStateOf(0) } // 0=详情 1=换班列表
    // 换班二次确认：点其他班只挂起候选，确认后才真的换（避免误触把已选班换掉）
    var pendingSwap by remember(cls.id) { mutableStateOf<XkCourseClass?>(null) }
    val swapTarget = pendingSwap
    if (swapTarget != null) {
        // 与详情共用同一对话框位（GlassDialog 必须挂在主窗口坐标，不能嵌套）
        GlassDialog(
            visible = true,
            onDismissRequest = { pendingSwap = null },
            title = "确认换班",
            textString = buildString {
                append("将从《${cls.name}》换到《${swapTarget.name}》。\n\n")
                append("上课时间：${cls.timeText.ifEmpty { "待定" }} → ${swapTarget.timeText.ifEmpty { "待定" }}\n")
                append("教师：${cls.teacher.ifEmpty { "待定" }} → ${swapTarget.teacher.ifEmpty { "待定" }}\n\n")
                append("仅调整本页的选课计划，正式选课仍在教务系统完成。")
            },
            confirmText = "换班",
            onConfirm = {
                pendingSwap = null
                onSwapTo(swapTarget)
            },
            dismissText = "取消",
            onDismiss = { pendingSwap = null },
        )
        return
    }
    // lessons：GlassDialog 尾参是 textMaxHeight: Dp，正文必须具名 text = {}
    GlassDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = cls.baseName,
        text = {
            if (showSiblings == 1) {
                SiblingListBody(siblings, cls.id, onPick = { pendingSwap = it })
            } else {
                DetailBody(cls, syllabusEntries, clashTexts)
            }
        },
        confirmText = if (showSiblings == 1) null else if (alreadySelected) "移除" else "添加",
        onConfirm = { if (showSiblings == 0) onToggleSelect() },
        dismissText = if (showSiblings == 1) "返回详情" else "关闭",
        onDismiss = {
            if (showSiblings == 1) showSiblings = 0 else onDismiss()
        },
        neutralText = if (showSiblings == 0 && siblings.size > 1) "换班" else null,
        onNeutral = { showSiblings = 1 },
    )
}

@Composable
private fun DetailBody(cls: XkCourseClass, entries: List<SyllabusEntry>, clashTexts: List<String>) {
    val scheme = MaterialTheme.colorScheme
    val sem = semanticColors()
    Column(Modifier.verticalScroll(rememberScrollState())) {
        InfoLine("老师", cls.teacher.ifEmpty { "待定" })
        InfoLine("时间地点", cls.timeText.ifEmpty { "待定" })
        InfoLine("学分/学时", "${cls.credit} 学分 / ${cls.hours} 学时")
        InfoLine("起止周", cls.weeksText)
        InfoLine("限选人数", "${cls.limit}")
        if (cls.preKnowledge.isNotBlank()) InfoLine("预前知识", cls.preKnowledge)
        if (cls.limitDesc.isNotBlank()) InfoLine("限制描述", cls.limitDesc)
        if (cls.note.isNotBlank()) InfoLine("备注", cls.note)
        Spacer(Modifier.height(10.dp))
        // 冲突预检卡：danger=有冲突 / success=无冲突（只读提示，App 无选课提交入口）
        Text(
            if (clashTexts.isEmpty()) "✓ 冲突预检通过：与已选课程和已有课表均无时间冲突"
            else clashTexts.joinToString("\n"),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = if (clashTexts.isEmpty()) sem.success else sem.danger,
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    if (clashTexts.isEmpty()) sem.successContainer else sem.dangerContainer,
                    RoundedCornerShape(10.dp),
                )
                .padding(10.dp),
        )
        Spacer(Modifier.height(10.dp))
        // 多版本执行大纲 tabs + 考核要求表
        if (entries.isEmpty()) {
            Text("暂无执行大纲数据（可刷新重拉）", fontSize = 12.sp, color = scheme.onSurfaceVariant)
        } else {
            var picked by remember { mutableIntStateOf(0) }
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                entries.forEachIndexed { i, e ->
                    val selected = i == picked
                    Text(
                        e.title,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (selected) scheme.primary else scheme.onSurfaceVariant,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                scheme.primary.copy(alpha = if (selected) 0.12f else 0.05f),
                            )
                            .clickable(role = Role.Tab) { picked = i }
                            .semantics { this.selected = selected }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            AssessmentTable(entries[picked.coerceIn(entries.indices)].assessments)
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(
            label,
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(64.dp),
        )
        Text(value, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** 考核要求表（构成/方式/比例/时长/标准）。 */
@Composable
private fun AssessmentTable(rows: List<AssessmentComponent>) {
    val scheme = MaterialTheme.colorScheme
    Text("考核要求", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = scheme.onSurface)
    Spacer(Modifier.height(4.dp))
    if (rows.isEmpty()) {
        Text("该版本无考核要求数据", fontSize = 12.sp, color = scheme.onSurfaceVariant)
        return
    }
    rows.forEach { r ->
        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
            Text(
                r.component,
                fontSize = 12.sp, fontWeight = FontWeight.Medium,
                color = scheme.onSurface,
                modifier = Modifier.width(44.dp),
            )
            Text(
                buildString {
                    append(r.mode.ifEmpty { "—" })
                    append(" · ")
                    append(r.percent)
                    append("%")
                    if (r.duration.isNotBlank()) append(" · ").append(r.duration)
                    if (r.standard.isNotBlank()) append(" · ").append(r.standard)
                },
                fontSize = 12.sp, color = scheme.onSurfaceVariant,
            )
        }
    }
}

/** 同课名多班换班列表（含本班高亮；点击只挂起候选，由外层二次确认后才换）。 */
@Composable
private fun SiblingListBody(
    siblings: List<XkCourseClass>,
    currentId: Int,
    onPick: (XkCourseClass) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Text("同课名班级（点击后需确认换班）", fontSize = 12.sp, color = scheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        siblings.forEach { s ->
            val current = s.id == currentId
            Row(
                Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(
                        enabled = !current,
                        role = Role.Button,
                        onClickLabel = if (current) null else "换到这个班（需确认）",
                    ) { onPick(s) }
                    .semantics {
                        contentDescription = buildString {
                            append(if (current) "当前班级 " else "换班候选 ")
                            append(s.name)
                            append("，")
                            append(s.timeText.ifEmpty { "时间待定" })
                        }
                    }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    buildString {
                        append(if (current) "● " else "○ ")
                        append(s.name)
                    },
                    fontSize = 12.sp,
                    fontWeight = if (current) FontWeight.Medium else FontWeight.Normal,
                    color = if (current) scheme.primary else scheme.onSurface,
                )
            }
        }
    }
}
