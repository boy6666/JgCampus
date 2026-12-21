/* Copyright (c) 2026 JgCampus（嘉庚校园） */

package com.jgcampus.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jgcampus.app.vm.AppViewModel
import com.jgcampus.core.model.Course

// 中文习惯配色：不同课程按名字哈希取色（低饱和）
private val palette = listOf(
    Color(0xFF8FB8DE), Color(0xFFA8D8B9), Color(0xFFF2C6A0), Color(0xFFD9B8E8),
    Color(0xFFBFD8A8), Color(0xFFF0A8B8), Color(0xFFA8C8E8), Color(0xFFE8D8A8)
)

@Composable
fun courseColor(name: String) = palette[name.hashCode().let { (it xor (it shr 8)) and 0x7fffffff } % palette.size]

/** 课表页：M1 为网格概览（周视图进阶版在二期做周切换/单双周） */
@Composable
fun ScheduleScreen(vm: AppViewModel) {
    val courses by vm.courses.collectAsState()
    val state by vm.state.collectAsState()
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text("我的课表 · 2026-2027-1", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { vm.loadTimetable() }) { Text("刷新") }
            TextButton(onClick = { vm.logout() }) { Text("退出") }
        }
        when (val s = state) {
            is com.jgcampus.app.vm.UiState.Error -> Text("⚠ ${s.message}")
            is com.jgcampus.app.vm.UiState.Loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
            else -> {}
        }
        Spacer(Modifier.height(8.dp))
        TimetableGrid(courses)
    }
}

/** 简单网格：行=节次(1..13)，列=星期(1..5)；每格显示该节首个课程 */
@Composable
fun TimetableGrid(courses: List<Course>) {
    val dayNames = listOf("一", "二", "三", "四", "五")
    Column {
        Row {
            Spacer(Modifier.width(34.dp))
            dayNames.forEach { Text(it, Modifier.weight(1f), fontSize = 14.sp) }
        }
        LazyVerticalGrid(columns = GridCells.Fixed(6), modifier = Modifier.fillMaxSize()) {
            for (sec in 1..13) {
                item { Text("$sec", Modifier.height(IntrinsicSize.Min).padding(2.dp), fontSize = 12.sp) }
                for (day in 1..5) {
                    val c = courses.firstOrNull { it.day == day && sec in it.startSection..it.endSection }
                    item {
                        Box(
                            Modifier
                                .height(46.dp)
                                .padding(1.dp)
                                .then(
                                    if (c != null) Modifier.background(courseColor(c.name))
                                    else Modifier
                                )
                                .then(
                                    if (c != null) Modifier.border(0.5.dp, Color.White)
                                    else Modifier
                                ),
                            contentAlignment = androidx.compose.ui.Alignment.Center
                        ) {
                            if (c != null) {
                                Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                                    Text(c.name.take(7), fontSize = 9.sp, lineHeight = 11.sp)
                                    Text("${c.room} ${c.teacher.take(2)}", fontSize = 8.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
