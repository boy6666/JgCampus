/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.notify

import com.jgcampus.core.logic.Digest
import com.jgcampus.core.logic.DigestBuilder
import com.jgcampus.core.logic.DigestLesson
import com.jgcampus.data.cache.CachedSchedule
import com.jgcampus.data.model.Course
import com.jgcampus.data.model.HolidayAdjustCalendar
import com.jgcampus.data.model.WeekDates
import com.jgcampus.data.model.kDefaultSectionTimes
import com.jgcampus.data.model.skipKey
import java.time.LocalDate
import java.time.LocalTime

/**
 * 每日课程摘要的今日装配（PRD §2.13）：缓存课表 → 今天要上的课 → 通知文案。
 * 周次缺失/学期数据缺失返回 null（宁可少推一次，不推错课——lessons.md 2026-12-17 教训）。
 */
object MorningDigest {

    /** 节次 → 首节上课时刻（嘉庚作息表）；未知节次返回 null（该段不参与摘要）。 */
    fun sectionStart(section: Int): LocalTime? =
        kDefaultSectionTimes.firstOrNull { it.section == section }
            ?.let { runCatching { LocalTime.parse(it.start) }.getOrNull() }

    /**
     * 今天要上的课（已按星期 + 周次 + 「不上了」标记过滤，按上课时刻排序）。
     * - [weekDates] 为 null（周次数据缺失）→ 返回 null，调用方放弃本次推送；
     * - 今天不在学期范围内（寒暑假）→ 返回空表，产出「今天没有课」文案，绝不按第 1 周兜底。
     */
    fun lessonsForToday(
        courses: List<Course>,
        today: LocalDate,
        weekDates: WeekDates?,
        skippedKeys: Set<String>,
    ): List<DigestLesson>? {
        if (weekDates == null) return null
        val inTerm = !today.isBefore(weekDates.week1Monday) &&
            today.isBefore(weekDates.mondayOf(weekDates.weekCount).plusWeeks(1))
        if (!inTerm) return emptyList()
        val week = weekDates.weekOf(today)
        val day = today.dayOfWeek.value // Course.dayOfWeek：1=周一..7=周日
        return courses
            .filter { it.dayOfWeek == day && it.inWeek(week) && it.skipKey(today) !in skippedKeys }
            .mapNotNull { c ->
                val first = c.sections.minOrNull() ?: return@mapNotNull null
                val start = sectionStart(first) ?: return@mapNotNull null
                DigestLesson(
                    name = c.name,
                    room = c.location,
                    start = start,
                    startSection = first,
                    endSection = c.sections.maxOrNull() ?: first,
                )
            }
            .sortedBy { it.start }
    }

    /** 组装摘要文案；假期（校历放假日）用假期文案。周次缺失返回 null。 */
    fun build(
        courses: List<Course>,
        today: LocalDate,
        weekDates: WeekDates?,
        skippedKeys: Set<String>,
    ): Digest? {
        val lessons = lessonsForToday(courses, today, weekDates, skippedKeys) ?: return null
        val isSchoolOff = HolidayAdjustCalendar.holidayName(today) != null
        return DigestBuilder.build(lessons, isSchoolOff)
    }

    /**
     * 从本地缓存里挑出今天适用的课表：weekDates 覆盖今天的学期优先（取最新一次取回），
     * 都不覆盖（寒暑假）时退回最新缓存——跨学期旧课表在 lessonsForToday 里会被学期边界清空。
     */
    fun pickCache(caches: List<CachedSchedule>, today: LocalDate): CachedSchedule? {
        if (caches.isEmpty()) return null
        val covering = caches.filter { wd ->
            wd.weekDates != null && !today.isBefore(wd.weekDates.week1Monday) &&
                today.isBefore(wd.weekDates.mondayOf(wd.weekDates.weekCount).plusWeeks(1))
        }
        return (covering.ifEmpty { caches }).maxByOrNull { it.fetchedAt }
    }
}
