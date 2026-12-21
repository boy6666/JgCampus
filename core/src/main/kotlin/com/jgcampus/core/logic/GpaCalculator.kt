/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.core.logic

/**
 * 绩点计算输入：一门课的学分与绩点。
 *
 * 绩点来源由调用方决定（页面自带 jd 列、gpa/xytj 页解析、或折算公式——折算公式
 * 待官方细则，规格 Task 7.1 标注待核），本计算器只做聚合，不折算、不解析。
 */
data class GpaCourse(
    val courseName: String,
    val credit: Double,
    /** 绩点数值；null = 未知或不计绩点（如等级成绩页未给、挂科）。 */
    val gradePoint: Double?,
    val failed: Boolean = false,
    val retake: Boolean = false,
)

/** 学期绩点序列点（走势图数据）。 */
data class GpaPoint(
    /** 学期标识（tm_id，如 "20261"）。 */
    val label: String,
    /** 该学期 GPA；无可计课程时为 null（走势图断点）。 */
    val gpa: Double?,
    /** 计入 GPA 的学分合计。 */
    val credits: Double,
)

/**
 * 绩点计算器（规格 Task 7.1）：
 *
 * - 有效课程 = 未挂科 && 非重修 && 有绩点 && 学分 > 0；无效课程整条排除：
 *   挂科不产生学分（对齐 GradeStats 既有约定），重修排除为规格合同（口径待细则校准），
 *   未知绩点同样不进学分也不进加权（与 computeGradeStats 一致）。
 * - 学期 GPA = Σ(绩点×学分) / Σ学分，仅对有效课程；无有效课程返回 null。
 * - 总 GPA = 全部学期合并加权计算，不是逐学期 GPA 的简单平均。
 */
object GpaCalculator {

    /** 学期 GPA：学分加权平均；无有效课程返回 null。 */
    fun semesterGpa(courses: List<GpaCourse>): Double? {
        var credits = 0.0
        var weighted = 0.0
        for (c in courses) {
            if (!c.valid) continue
            credits += c.credit
            weighted += c.gradePoint!! * c.credit
        }
        return if (credits > 0) weighted / credits else null
    }

    /** 学期计入 GPA 的学分合计。 */
    fun semesterCredits(courses: List<GpaCourse>): Double =
        courses.filter { it.valid }.sumOf { it.credit }

    /** 逐学期绩点序列，与 [labels] 一一对应（走势图数据源）。 */
    fun gpaSeries(labels: List<String>, terms: List<List<GpaCourse>>): List<GpaPoint> {
        if (labels.isEmpty()) return emptyList()
        return labels.mapIndexed { i, label ->
            val term = terms.getOrElse(i) { emptyList() }
            GpaPoint(label = label, gpa = semesterGpa(term), credits = semesterCredits(term))
        }
    }

    /** 总 GPA：全部学期合并计算；无有效课程返回 null。 */
    fun totalGpa(terms: List<List<GpaCourse>>): Double? =
        semesterGpa(terms.flatten())

    private val GpaCourse.valid: Boolean
        get() = !failed && !retake && gradePoint != null && credit > 0
}
