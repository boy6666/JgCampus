/* Copyright (c) 2026 JgCampus（嘉庚校园） */

package com.jgcampus.ui.xk

import com.jgcampus.core.model.XkCourseClass
import com.jgcampus.core.parser.SyllabusParser
import com.jgcampus.data.store.SyllabusEntry

/**
 * 选课筛选纯函数（Task 15A.5，PRD §2.20）：
 * 搜索（课程名/老师，ASCII 不分大小写）+ 星期 chips + 节次 chips + 老师 chips +
 * 有无闭卷二选一，各维度叠加求交（空维度=不限）。
 * 闭卷判定基于本地全量库大纲（baseName → 多版本考核要求）。
 */

/**
 * 考核方式筛选词 → 数据侧关键词映射（实测数据里方式是自由文本：
 * 「课设」在数据中写作「课程设计」，需按关键词组匹配）。
 */
val MODE_KEYWORDS: Map<String, List<String>> = mapOf(
    "闭卷" to listOf("闭卷"),
    "开卷" to listOf("开卷"),
    "机考" to listOf("机考"),
    "课设" to listOf("课程设计", "课设"),
)

/** 筛选条件（全部为空 = 不筛选，返回原序）。 */
data class XkFilter(
    val query: String = "",
    val days: Set<Int> = emptySet(),
    val sections: Set<Int> = emptySet(),
    val teachers: Set<String> = emptySet(),
    /** 考核方式多选（闭卷/开卷/机考/课设，任一关键词命中即通过；空=不限）。 */
    val modes: Set<String> = emptySet(),
    /** 无数据标签：未匹配到大纲的课（2026-12-22 用户要求）。 */
    val noSyllabus: Boolean = false,
) {
    val isActive: Boolean
        get() = query.isNotBlank() || days.isNotEmpty() || sections.isNotEmpty() ||
            teachers.isNotEmpty() || modes.isNotEmpty() || noSyllabus
}

/** 本地过滤（保持原顺序）。 */
fun applyFilter(
    classes: List<XkCourseClass>,
    filter: XkFilter,
    syllabi: Map<String, List<SyllabusEntry>> = emptyMap(),
): List<XkCourseClass> {
    val q = filter.query.trim().lowercase()
    return classes.filter { c ->
        if (q.isNotEmpty()) {
            val hit = c.baseName.lowercase().contains(q) ||
                c.name.lowercase().contains(q) ||
                c.teacher.lowercase().contains(q)
            if (!hit) return@filter false
        }
        if (filter.days.isNotEmpty() && c.day !in filter.days) return@filter false
        if (filter.sections.isNotEmpty()) {
            val covers = filter.sections.any { s -> c.startSection <= s && s <= c.endSection }
            if (!covers) return@filter false
        }
        if (filter.teachers.isNotEmpty() && c.teacher !in filter.teachers) return@filter false
        if (filter.modes.isNotEmpty()) {
            val entries = syllabi[c.baseName].orEmpty()
            if (entries.isEmpty()) return@filter false // 无大纲数据不进方式集合
            val modeTexts = entries.flatMap { it.assessments }.map { it.mode }
            val hit = filter.modes.any { m ->
                MODE_KEYWORDS[m].orEmpty().any { kw -> modeTexts.any { it.contains(kw) } }
            }
            if (!hit) return@filter false
        }
        if (filter.noSyllabus && syllabi[c.baseName].orEmpty().isNotEmpty()) {
            return@filter false // 无数据标签：只留未匹配大纲的课
        }
        true
    }
}

/** 老师本地聚合（去重 + 码点排序， lessons：中文排序勿赌拼音直觉）。 */
fun teacherOptions(classes: List<XkCourseClass>): List<String> =
    classes.map { it.teacher }.filter { it.isNotBlank() }.distinct().sorted()

/** 考核摘要徽标（XkResultRow 渲染：closed=橙色闭卷标 / 绿色无闭卷标 / null 不显示）。 */
data class XkExamBadge(val label: String, val closed: Boolean)

/** 从本地大纲推导考核摘要：任一版本含闭卷 → 取期末闭卷比例（无期末取首个闭卷比例）。 */
fun examBadge(
    cls: XkCourseClass,
    syllabi: Map<String, List<SyllabusEntry>>,
): XkExamBadge? {
    val entries = syllabi[cls.baseName].orEmpty()
    if (entries.isEmpty()) return null
    val all = entries.flatMap { it.assessments }
    if (!SyllabusParser.hasClosedExam(all)) return XkExamBadge("无闭卷", closed = false)
    val closedRows = all.filter { it.mode.contains("闭卷") }
    val final = closedRows.firstOrNull { it.component.contains("期末") } ?: closedRows.first()
    return XkExamBadge("${final.component}闭卷${final.percent}%", closed = true)
}
