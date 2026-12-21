/* Copyright (c) 2026 JgCampus（嘉庚校园） */

package com.jgcampus.ui.todo

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jgcampus.JgApplication
import com.jgcampus.core.logic.FreeSlot
import com.jgcampus.core.logic.FreeSlotSolver
import com.jgcampus.data.model.Course
import com.jgcampus.data.model.SectionTime
import com.jgcampus.data.model.kDefaultSectionTimes
import com.jgcampus.data.model.sectionLabel
import com.jgcampus.data.store.TodoItem
import com.jgcampus.data.store.TodoOps
import com.jgcampus.data.store.TodoPrefs
import com.jgcampus.ui.glass.GlassDialog
import com.jgcampus.ui.tools.WipScaffold
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * 每日待办（PRD §2.11）：本地待办清单 × 当天课表空档建议。
 * 今日/全部两视图；新建时可把待办挂到课表空档（FreeSlotSolver）。
 * 边界：不做跨端同步/子任务/协作——个人轻量待办。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TodoScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val app = JgApplication.deps(ctx)
    val scope = rememberCoroutineScope()
    val prefs = remember { TodoPrefs(ctx) }

    var todos by remember { mutableStateOf<List<TodoItem>>(emptyList()) }
    LaunchedEffect(Unit) {
        prefs.flow().collect { todos = it }
    }

    // 当天课程与空档建议（学期取磁盘缓存里数据最新的一份；无缓存时只有普通表单）
    var todayCourses by remember { mutableStateOf<List<Course>>(emptyList()) }
    var slots by remember { mutableStateOf<List<FreeSlot>>(emptyList()) }
    LaunchedEffect(Unit) {
        val sem = runCatching { app.cache.loadCachedSemestersWithData().maxByOrNull { it.tmId } }
            .getOrNull()
        val cached = sem?.let { runCatching { app.cache.load(it) }.getOrNull() }
        val today = LocalDate.now()
        val week = cached?.weekDates?.weekOf(today)
        val list = cached?.result?.courses
            ?.filter { it.dayOfWeek == today.dayOfWeek.value && (week == null || it.inWeek(week)) }
            ?: emptyList()
        todayCourses = list
        slots = FreeSlotSolver.solve(list.flatMap { it.sections }.toSet())
    }

    var tabToday by remember { mutableStateOf(true) }
    var showForm by remember { mutableStateOf(false) }

    val now = LocalDateTime.now()
    val todayList = TodoOrdering.todayItems(todos, now)
    val allList = TodoOps.sortByDue(todos)
    val shown = if (tabToday) todayList else allList

    WipScaffoldFrame(
        title = "待办",
        onBack = onBack,
        fabText = "新建待办",
        onFab = { showForm = true },
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
            // 视图切换：今日（含过期未完成）/ 全部
            Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = tabToday,
                    onClick = { tabToday = true },
                    label = { Text("今日 ${todayList.size}") },
                )
                FilterChip(
                    selected = !tabToday,
                    onClick = { tabToday = false },
                    label = { Text("全部 ${allList.size}") },
                )
            }
            if (shown.isEmpty()) {
                Column(
                    Modifier.fillMaxSize().padding(top = 96.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        if (tabToday) "今天没有待办，空档时间去飞翔吧" else "还没有待办，点右下角新建",
                        color = MaterialTheme.colorScheme.outline,
                        fontSize = 14.sp,
                    )
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(shown, key = { it.id }) { t ->
                        val urgent = TodoOrdering.isUrgent(t, now)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (urgent) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                            else MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                Modifier.padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = t.done,
                                    onCheckedChange = {
                                        scope.launch { prefs.save(TodoOps.toggleDone(todos, t.id)) }
                                    },
                                )
                                Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                                    Text(
                                        t.title,
                                        fontSize = 15.sp,
                                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                                        textDecoration = if (t.done) TextDecoration.LineThrough else null,
                                        color = when {
                                            t.done -> MaterialTheme.colorScheme.outline
                                            urgent -> MaterialTheme.colorScheme.error
                                            else -> MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                    val meta = buildString {
                                        t.due?.let {
                                            append("截止 ")
                                            append(shortDue(it, now))
                                        }
                                        if (t.courseName.isNotBlank()) {
                                            if (isNotEmpty()) append(" · ")
                                            append(t.courseName)
                                        }
                                    }
                                    if (meta.isNotBlank()) {
                                        Text(
                                            meta,
                                            fontSize = 12.sp,
                                            color = if (urgent && !t.done) MaterialTheme.colorScheme.error
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (t.note.isNotBlank()) {
                                        Text(
                                            t.note,
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                        )
                                    }
                                }
                                IconButton(onClick = {
                                    scope.launch { prefs.save(TodoOps.remove(todos, t.id)) }
                                }) {
                                    Icon(
                                        Icons.Outlined.Delete,
                                        "删除",
                                        tint = MaterialTheme.colorScheme.outline,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showForm) {
        var title by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        var dueDate by remember { mutableStateOf<LocalDate?>(null) }
        var dueTime by remember { mutableStateOf<LocalTime?>(null) }
        var courseName by remember { mutableStateOf("") }
        GlassDialog(
            visible = true,
            onDismissRequest = { showForm = false },
            title = "新建待办",
            text = {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("标题") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注（可选）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                // 空档建议：把待办挂到今天课表的连续空闲段（终点时刻=截止）
                if (slots.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text("挂到今天空档", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        slots.forEach { s ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    dueDate = LocalDate.now()
                                    dueTime = sectionEnd(s.endSection)
                                },
                                label = {
                                    Text(
                                        "${s.segment} ${sectionLabel(s.startSection)}-${sectionLabel(s.endSection)} 节",
                                        fontSize = 12.sp,
                                    )
                                },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("截止日期", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val today = LocalDate.now()
                    listOf("今天" to today, "明天" to today.plusDays(1), "后天" to today.plusDays(2)).forEach { (label, d) ->
                        FilterChip(
                            selected = dueDate == d,
                            onClick = { dueDate = if (dueDate == d) null else d },
                            label = { Text(label, fontSize = 12.sp) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("截止时刻（节次结束）", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    kDefaultSectionTimes.forEach { st ->
                        FilterChip(
                            selected = dueTime == LocalTime.parse(st.end),
                            onClick = { dueTime = LocalTime.parse(st.end) },
                            label = { Text("${sectionLabel(st.section)}节 ${st.end}", fontSize = 12.sp) },
                        )
                    }
                }
                if (todayCourses.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("关联课程（可选）", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        todayCourses.map { it.name }.distinct().forEach { name ->
                            FilterChip(
                                selected = courseName == name,
                                onClick = { courseName = if (courseName == name) "" else name },
                                label = { Text(name, fontSize = 12.sp) },
                            )
                        }
                    }
                }
            },
            confirmText = "保存",
            onConfirm = {
                if (title.isNotBlank()) {
                    val due = dueDate?.atTime(dueTime ?: LocalTime.of(21, 10))
                    scope.launch {
                        prefs.save(TodoOps.add(todos, title.trim(), note.trim(), due, courseName))
                    }
                    showForm = false
                }
            },
            dismissText = "取消",
            onDismiss = { showForm = false },
        )
    }
}

/** 待办页脚手架：同 WipScaffold 顶栏风格 + FAB + 内容槽。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WipScaffoldFrame(
    title: String,
    onBack: () -> Unit,
    fabText: String,
    onFab: () -> Unit,
    content: @Composable () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onFab) {
                Icon(Icons.Filled.Add, fabText)
            }
        },
    ) { inner ->
        Column(Modifier.fillMaxSize().padding(inner)) {
            content()
        }
    }
}

/** 节次结束时刻（SectionTime.end 是 "HH:mm" 文本）。 */
private fun sectionEnd(section: Int): LocalTime? =
    kDefaultSectionTimes.firstOrNull { it.section == section }?.let { LocalTime.parse(it.end) }

/** 截止显示：今天/明天/M/d + HH:mm。 */
private fun shortDue(due: java.time.LocalDateTime, now: java.time.LocalDateTime): String {
    val hm = due.format(DateTimeFormatter.ofPattern("HH:mm"))
    return when (due.toLocalDate()) {
        now.toLocalDate() -> "今天 $hm"
        now.toLocalDate().plusDays(1) -> "明天 $hm"
        else -> "${due.monthValue}/${due.dayOfMonth} $hm"
    }
}
