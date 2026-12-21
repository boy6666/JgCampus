/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.data.model

import com.jgcampus.core.logic.GpaCalculator
import com.jgcampus.core.logic.GpaPoints
import com.jgcampus.core.logic.GpaCourse
import com.jgcampus.core.logic.GpaPoint

/**
 * 跨学期绩点走势（成绩页走势卡数据，规格 Task 7.2）。
 *
 * 绩点数值：页面自带 jd 直取；jd 缺失（cj 页无绩点列，现恒空）按教务绩点页
 * 官方公式折算百分制成绩（[GpaPoints]，60 以下 0，等级制不计）。等级制/挂科
 * 课程不产生绩点，整学期全无有效绩点时该学期为 null 断点，走势图跳过。
 */
data class GpaTrend(
    /** 时间升序逐学期序列（旧→新）。 */
    val points: List<GpaPoint>,
    /** 全部学期合并加权总 GPA；无有效绩点时 null。 */
    val totalGpa: Double?,
    /** 计入总 GPA 的学分合计。 */
    val totalCredits: Double,
)

/** GradeRecord → 绩点计算输入（[GpaCalculator] 不感知教务字段）。绩点：jd 直取，缺则官方公式折算。 */
fun GradeRecord.toGpaCourse(): GpaCourse = GpaCourse(
    courseName = this.courseName,
    credit = this.credit,
    gradePoint = this.gpaValue ?: GpaPoints.fromScore(this.score),
    failed = this.failed,
    // 重修标记：考试性质/课程性质/备注含「重修」（真实取值待核；字段现恒空时恒 false）
    retake = this.examNature.contains("重修") || this.courseNature.contains("重修") || this.scoreNote.contains("重修"),
)

/** 走势组装：GradeRecord 矩阵 → 序列 + 总计。 */
object GpaTrendBuilder {

    /**
     * [labels] 与 [termGrades] 一一对应，**时间升序**（旧→新）。
     * 只有含有效绩点课程的学期才产生 GPA 点。
     */
    fun build(labels: List<String>, termGrades: List<List<GradeRecord>>): GpaTrend {
        val terms = termGrades.map { list -> list.map { it.toGpaCourse() } }
        return GpaTrend(
            points = GpaCalculator.gpaSeries(labels, terms),
            totalGpa = GpaCalculator.totalGpa(terms),
            totalCredits = terms.sumOf { GpaCalculator.semesterCredits(it) },
        )
    }
}
