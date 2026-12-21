package com.jgcampus.data.model

import org.junit.Test
import kotlin.test.assertEquals

/**
 * 成绩页统计（总学分 + 平均绩点）：页面自带 jd 直取；
 * jd 缺失（cj 页无绩点列，现恒空）按教务绩点页官方公式折算百分制成绩，
 * 等级成绩（优/合格…）教务无折算规则 → 不计学分不进加权（与 GpaCalculator 合同一致）。
 */
class GradeStatsTest {

    private fun record(score: String, credit: Double, gradePoint: String = "") = GradeRecord(
        courseCode = "KC001", courseName = "课", score = score, credit = credit, gradePoint = gradePoint,
        examNature = "", courseNature = "", scoreNote = "", teacher = "",
    )

    @Test
    fun `jd缺失 - 百分制按官方公式计入`() {
        val stats = computeGradeStats(
            listOf(record(score = "85", credit = 3.0), record(score = "60", credit = 1.0)),
        )
        // (3.578125×3 + 1.0×1) / 4 = (10.734375 + 1) / 4 = 2.93359375
        assertEquals(4.0, stats.totalCredits, 1e-9)
        assertEquals(2.93359375, stats.avgGpa, 1e-9)
    }

    @Test
    fun `页面自带jd - 优先直取不折算`() {
        val stats = computeGradeStats(listOf(record(score = "85", credit = 3.0, gradePoint = "4.0")))
        assertEquals(3.0, stats.totalCredits, 1e-9)
        assertEquals(4.0, stats.avgGpa, 1e-9)
    }

    @Test
    fun `等级成绩 - 不计学分不进加权`() {
        val stats = computeGradeStats(listOf(record(score = "优", credit = 2.0), record(score = "合格", credit = 1.0)))
        assertEquals(0.0, stats.totalCredits, 1e-9)
        assertEquals(0.0, stats.avgGpa, 1e-9)
    }

    @Test
    fun `挂科 - 整条排除（原有约定）`() {
        val stats = computeGradeStats(
            listOf(record(score = "45", credit = 3.0), record(score = "不及格", credit = 2.0), record(score = "90", credit = 2.0, gradePoint = "3.8")),
        )
        assertEquals(2.0, stats.totalCredits, 1e-9)
        assertEquals(3.8, stats.avgGpa, 1e-9)
    }
}
