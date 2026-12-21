/* Copyright (c) 2026 JgCampus（嘉庚校园） */

package com.jgcampus.ui.xk

import com.jgcampus.core.model.XkCourseClass
import com.jgcampus.data.model.Course
import org.json.JSONArray

/**
 * 课程班冲突预检与添加/换班纯逻辑（Task 15A.6，PRD §2.20）。
 * [checkClashes] 即规格 13C.3 CourseClashChecker 合同（学业规划反向复用）：
 * 候选 vs 已选课程班 vs 已有课表双源求交；星期×节次段×周次三重相交，
 * 周次缺失保守判冲突（宁可多提示不漏报）。App 无选课提交入口，仅预检提示。
 */

/** 双源冲突报告。 */
data class ClashReport(
    val withSelected: List<XkCourseClass>,
    val withTimetable: List<Course>,
)

private fun sectionsOverlap(aStart: Int, aEnd: Int, bStart: Int, bEnd: Int): Boolean =
    aStart <= bEnd && bStart <= aEnd

private fun weeksOverlap(a: List<Int>, b: List<Int>): Boolean =
    a.isEmpty() || b.isEmpty() || a.any { w -> b.contains(w) }

/**
 * 冲突预检：候选课程班与 [selected]（已选课程班）逐个、与 [timetable]（已有课表，
 * 课程网格行号语义）逐条求交。candidate 本身在 selected 中不与自己冲突。
 */
fun checkClashes(
    candidate: XkCourseClass,
    selected: List<XkCourseClass>,
    timetable: List<Course>,
): ClashReport {
    val withSelected = selected.filter { other ->
        other.id != candidate.id &&
            candidate.day > 0 &&
            candidate.day == other.day &&
            sectionsOverlap(candidate.startSection, candidate.endSection, other.startSection, other.endSection) &&
            weeksOverlap(candidate.weeks, other.weeks)
    }
    val withTimetable = timetable.filter { c ->
        candidate.day > 0 &&
            candidate.day == c.dayOfWeek &&
            // 候选节次段 → 网格行号（sectionToGridRow），与课表 sections 求交
            sectionsOverlap(
                com.jgcampus.core.logic.sectionToGridRow(candidate.startSection),
                com.jgcampus.core.logic.sectionToGridRow(candidate.endSection),
                c.sections.minOrNull() ?: Int.MAX_VALUE,
                c.sections.maxOrNull() ?: Int.MIN_VALUE,
            ) &&
            weeksOverlap(candidate.weeks, c.weeks)
    }
    return ClashReport(withSelected, withTimetable)
}

/** 冲突报告 → 提示文案（详情卡与添加确认共用）。 */
fun clashTexts(
    candidate: XkCourseClass,
    selected: List<XkCourseClass>,
    timetable: List<Course>,
): List<String> {
    val report = checkClashes(candidate, selected, timetable)
    val out = mutableListOf<String>()
    report.withSelected.forEach {
        out.add("与已选《${it.baseName}》${dayName(it.day)}${it.startSection}-${it.endSection}节时间冲突")
    }
    report.withTimetable.forEach {
        out.add("与已有课表《${it.name}》时间冲突")
    }
    return out
}

private fun dayName(day: Int): String =
    listOf("", "周一", "周二", "周三", "周四", "周五", "周六", "周日").getOrElse(day) { "" }

/** 添加候选（按 id 去重，幂等）。 */
fun addClass(selectedIds: List<Int>, id: Int): List<Int> =
    if (id in selectedIds) selectedIds else selectedIds + id

/** 移除候选。 */
fun removeClass(selectedIds: List<Int>, id: Int): List<Int> = selectedIds - id

/** 换班：同课名多班切换 = 原子移除旧班 + 添加新班。 */
fun swapClass(selectedIds: List<Int>, fromId: Int, toId: Int): List<Int> =
    removeClass(selectedIds, fromId).let { addClass(it, toId) }

/** 已选清单编解码（DataStore 存 JSON 数组；损坏一律还原空列表）。 */
object XkSelectionCodec {
    fun toJson(ids: List<Int>): String = JSONArray().apply { for (i in ids) put(i) }.toString()

    fun fromJson(raw: String): List<Int> = runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).mapNotNull { k -> arr.optInt(k).takeIf { it > 0 } }
    }.getOrDefault(emptyList())
}
