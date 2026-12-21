/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.core.logic

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * 假期校历（规格 v1.1 §2.17）：放假区间不计入教学周。
 *
 * 折抵规则：假期吞掉的**周一~周五教学日**每满 5 天折抵 1 个教学周——
 * 国庆 7 天连休恰好吞 5 个教学日 → 跳 1 周；元旦 1~3 天小假 → 不跳。
 * date 落在假期内 [weekOf] 返回 null（上层显示「假期中」横幅）。
 *
 * 注意：本推算只作周次三级兜底的第三级与翻周日期修正——
 * 首页权威周次（WeekResolver 第一级）永远优先；若与教务实际行为有出入，以教务为准。
 */
class TermCalendar(private val holidays: List<Holiday>) {

    data class Holiday(val name: String, val start: LocalDate, val end: LocalDate)

    /** date 所处的假期；不在假期中返回 null。 */
    fun holidayAt(date: LocalDate): Holiday? =
        holidays.firstOrNull { !date.isBefore(it.start) && !date.isAfter(it.end) }

    fun isHoliday(date: LocalDate): Boolean = holidayAt(date) != null

    /**
     * date 属于第几教学周。开学前/假期中返回 null。
     * 教学周序号 = 自然周序号 − 假期折抵周数（每吞 5 个教学日折 1 周）。
     */
    fun weekOf(date: LocalDate, week1Monday: LocalDate): Int? {
        if (date.isBefore(week1Monday) || isHoliday(date)) return null
        val naturalWeek = ChronoUnit.DAYS.between(week1Monday, date).toInt() / 7 + 1
        val workdaysSwallowed = holidays.sumOf { h ->
            val s = maxOf(h.start, week1Monday)
            val e = minOf(h.end, date)
            if (s.isAfter(e)) 0 else workdaysBetween(s, e)
        }
        return (naturalWeek - workdaysSwallowed / 5).coerceAtLeast(1)
    }

    /** 距下一个假期的开始天数（当天开始 = 0）；已在假期中/假期已过/无假期返回 null。 */
    fun daysUntilHoliday(from: LocalDate): Int? =
        holidays.map { it.start }
            .filter { it.isAfter(from) }
            .minOrNull()
            ?.let { ChronoUnit.DAYS.between(from, it).toInt() }

    /** [s, e] 闭区间内的周一~周五天数。 */
    private fun workdaysBetween(s: LocalDate, e: LocalDate): Int =
        generateSequence(s) { it.plusDays(1) }
            .takeWhile { !it.isAfter(e) }
            .count { it.dayOfWeek !in listOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY) }
}
