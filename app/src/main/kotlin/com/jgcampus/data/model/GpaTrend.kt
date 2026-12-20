package com.jgcampus.data.model

import com.jgcampus.core.logic.GpaCalculator
import com.jgcampus.core.logic.GpaCourse
import com.jgcampus.core.logic.GpaPoint

/**
 * 跨学期绩点走势（成绩页走势卡数据，规格 Task 7.2）。
 *
 * 绩点数值来自页面自带 jd（cj 页无绩点列，jd 现恒空；数据源接入点：
 * gpa/xytj 页解析或折算公式——折算公式待官方细则）。绩点缺失的学期
 * 序列点为 null 断点，走势图跳过，不代表该学期 GPA 为 0。
 */
data class GpaTrend(
    /** 时间升序逐学期序列（旧→新）。 */
    val points: List<GpaPoint>,
    /** 全部学期合并加权总 GPA；无有效绩点时 null。 */
    val totalGpa: Double?,
    /** 计入总 GPA 的学分合计。 */
    val totalCredits: Double,
)

/** GradeRecord → 绩点计算输入（[GpaCalculator] 不感知教务字段）。 */
fun GradeRecord.toGpaCourse(): GpaCourse = GpaCourse(
    courseName = kcmc,
    credit = xf,
    gradePoint = jdValue,
    failed = failed,
    // 重修标记：考试性质/课程性质/备注含「重修」（真实取值待核；字段现恒空时恒 false）
    retake = ksxz.contains("重修") || kcxzmc.contains("重修") || cjbz.contains("重修"),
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
