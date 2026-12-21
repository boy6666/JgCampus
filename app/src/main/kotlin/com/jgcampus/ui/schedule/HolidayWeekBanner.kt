/* Copyright (c) 2026 JgCampus（嘉庚校园） */

package com.jgcampus.ui.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jgcampus.JgApplication
import com.jgcampus.data.model.HolidayAdjustCalendar
import com.jgcampus.data.net.JgClient
import com.jgcampus.ui.wallpaper.Wallpaper
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * 课表页顶栏下方的假期/周次条（规格 v1.1 §2.17）。
 *
 * 数据全部离线可得，不联网：
 * - 假期中（HolidayAdjustCalendar.holidayName，含学校停课段）→「放假中 · 假期周不计入教学周」；
 * - 否则距下一个假期倒数（nextHoliday）；
 * - 权威周次（首页免登录「本学期第N周」，DailySync.syncCurrentWeek 每日校正）→
 *   「本周为教学周第 X 周 · 校正于 M 月 D 日」，假期周不标注周次（weekOf 语义为 null）。
 *
 * 两行信息合占一个小圆角条；无可显示内容时不占任何空间。
 */
@Composable
fun HolidayWeekBanner(app: JgApplication) {
    val today = remember { LocalDate.now() }
    val holidayNow = remember(today) { HolidayAdjustCalendar.holidayName(today) }
    val next = remember(today) { HolidayAdjustCalendar.nextHoliday(today) }
    var authWeek by remember { mutableStateOf<Pair<Int, LocalDate>?>(null) }
    LaunchedEffect(Unit) {
        // 学期校验：别的学期/旧版无标记的周次缓存不用（防跨学期错位展示）
        val cached = runCatching { app.store.loadCurrentWeek() }.getOrNull()
        val usable = runCatching {
            JgClient.usableAuthWeek(cached?.first, app.store.loadCurrentWeekTmId())
        }.getOrNull()
        authWeek = if (usable != null) cached else null
    }

    val daysToNext = next?.let { ChronoUnit.DAYS.between(today, it.start).toInt() }
    val ink = Wallpaper.adaptiveInk(MaterialTheme.colorScheme.onSurfaceVariant)
    val showCountdown = holidayNow == null && next != null && daysToNext != null

    if (holidayNow == null && !showCountdown && authWeek == null) return

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        if (holidayNow != null) {
            Text(
                "$holidayNow 放假中 · 假期周不计入教学周",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = ink,
            )
        } else if (showCountdown && next != null) {
            Text(
                "距 ${next.name} 放假还有 $daysToNext 天",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = ink,
            )
        }
        authWeek?.let { (week, correctedOn) ->
            Text(
                if (holidayNow != null) "周次校正于 ${correctedOn.monthValue} 月 ${correctedOn.dayOfMonth} 日"
                else "本周为教学周第 $week 周 · 校正于 ${correctedOn.monthValue} 月 ${correctedOn.dayOfMonth} 日",
                fontSize = 11.sp,
                color = ink.copy(alpha = 0.75f),
                modifier = Modifier.padding(top = if (holidayNow != null || showCountdown) 3.dp else 0.dp),
            )
        }
    }
}
