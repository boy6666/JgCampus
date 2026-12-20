/*
 * 派生自 GzmtuView（https://github.com/HZzzHe/GzmtuView），Copyright 2026 HZzzHe，
 * 以 Apache License 2.0 授权。本文件已按本项目需要修改（嘉庚 /pub/ 免登录空教室
 * 数据源适配、节次多选与默认值策略等）。完整许可见根目录 LICENSE 与 NOTICE。
 */
package com.jgcampus.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jgcampus.core.model.PubRoom
import com.jgcampus.core.net.PubClient
import com.jgcampus.core.parser.PubParser
import com.jgcampus.data.model.kDefaultSectionTimes
import com.jgcampus.data.model.sectionLabel
import com.jgcampus.ui.schedule.SchedulePageCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime

/**
 * 空教室查询（PRD 空教室，Task 4.2）：教学楼 × 星期 × 周次 × 节次 → 整段空闲教室列表。
 * 数据源 = 教务 /pub/ 免登录全校课表（PubClient，GBK）；失败给出明确提示可重试。
 * 默认值取当下：今天星期 / 当前教学周（课表页缓存）/ 下一个未开始的节次。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FreeRoomScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme

    val today = remember { LocalDate.now() }
    val todayDayName = remember { PubClient.DAYS[today.dayOfWeek.value - 1] }
    val defaultWeek = remember {
        val wd = SchedulePageCache.weekDatesState.value
        val w = wd?.weekOf(today) ?: 1
        w.coerceIn(1, 20)
    }

    var building by remember { mutableStateOf("主楼群1#") }
    var day by remember { mutableStateOf(todayDayName) }
    var week by remember { mutableStateOf(defaultWeek) }
    var sections by remember { mutableStateOf(defaultSections()) }
    var expanded by remember { mutableStateOf<String?>(null) }

    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<List<PubRoom>?>(null) }

    fun query() {
        scope.launch {
            loading = true
            error = null
            val rooms = withContext(Dispatchers.IO) {
                PubClient().fetchRoomMatrix(building, day, week.toString())
            }
            loading = false
            if (rooms == null) {
                error = "查询失败：教务查询页暂不可达，稍后再试"
                result = null
            } else {
                result = PubParser.freeRooms(rooms, sections)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("空教室") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = scheme.surface,
                ),
            )
        },
    ) { inner ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(inner)
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(10.dp))
            DropdownPicker(
                label = "教学楼",
                value = building,
                options = PubClient.BUILDINGS,
                expanded = expanded == "jxl",
                onExpand = { expanded = if (it) "jxl" else null },
                onPick = { building = it },
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DropdownPicker(
                    label = "星期",
                    value = day,
                    options = PubClient.DAYS,
                    expanded = expanded == "xq",
                    onExpand = { expanded = if (it) "xq" else null },
                    onPick = { day = it },
                    modifier = Modifier.weight(1f),
                )
                DropdownPicker(
                    label = "周次",
                    value = "第 $week 周",
                    options = PubClient.WEEKS.map { "第 $it 周" },
                    expanded = expanded == "qzz",
                    onExpand = { expanded = if (it) "qzz" else null },
                    onPick = { week = it.removePrefix("第 ").removeSuffix(" 周").toIntOrNull() ?: week },
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text("需要的空闲节次（多选）", fontSize = 13.sp, color = scheme.onSurfaceVariant)
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PubParser.COLUMN_SECTIONS.forEach { sec ->
                    FilterChip(
                        selected = sec in sections,
                        onClick = {
                            sections = if (sec in sections) sections - sec else sections + sec
                        },
                        label = { Text(sectionLabel(sec), fontSize = 13.sp) },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            FilledTonalButton(
                onClick = { query() },
                enabled = !loading && sections.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (loading) "查询中…" else "查询空教室") }
            Spacer(Modifier.height(10.dp))

            when {
                error != null -> Text(error!!, color = scheme.error, fontSize = 14.sp)
                result != null -> {
                    Text(
                        "共 ${result!!.size} 间教室在所选节次整段空闲",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(bottom = 24.dp),
                    ) {
                        items(result!!, key = { it.name }) { room ->
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(room.name, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    buildString {
                                        append(room.type)
                                        if (room.seats > 0) append(" · ${room.seats} 座")
                                    },
                                    fontSize = 13.sp,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 默认节次：下一个未开始的课节（当前节进行中则取下一节）；21:10 后取第 9 节（晚课）。 */
private fun defaultSections(): Set<Int> {
    val now = LocalTime.now()
    val next = kDefaultSectionTimes
        .sortedBy { it.start }
        .firstOrNull { LocalTime.parse(it.start).isAfter(now.plusMinutes(10)) }
        ?: kDefaultSectionTimes.first { it.section == 9 }
    return setOf(next.section)
}

/** 下拉选择器：稳定版 material3 DropdownMenu（该 BOM 的 ExposedDropdownMenuBox 为 alpha 且 API 变动频繁）。 */
@Composable
private fun DropdownPicker(
    label: String,
    value: String,
    options: List<String>,
    expanded: Boolean,
    onExpand: (Boolean) -> Unit,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Box(modifier) {
        Column(Modifier.fillMaxWidth()) {
            Text(label, fontSize = 12.sp, color = scheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Surface(
                onClick = { onExpand(!expanded) },
                shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                color = scheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        value,
                        fontSize = 14.sp,
                        color = scheme.onSurface,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                    Text(if (expanded) "▲" else "▼", fontSize = 11.sp, color = scheme.onSurfaceVariant)
                }
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpand(false) },
        ) {
            options.forEach { opt ->
                DropdownMenuItem(
                    text = { Text(opt, fontSize = 14.sp) },
                    onClick = {
                        onPick(opt)
                        onExpand(false)
                    },
                )
            }
        }
    }
}
