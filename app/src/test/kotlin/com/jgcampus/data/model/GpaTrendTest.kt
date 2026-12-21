package com.jgcampus.data.model

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 绩点走势组装（规格 Task 7.2，PRD §2.5 走势规划）：
 *
 * - GradeRecord → GpaCourse 映射：页面自带 jd 直取；挂科标记沿用 [GradeRecord.failed]；
 *   重修标记看 考试性质/课程性质/备注 是否含「重修」（真实取值待核，字段现全为空时恒 false）。
 * - 组装输出时间升序逐学期序列（GpaCalculator.gpaSeries）+ 合并总 GPA + 总学分。
 * - 无有效绩点的学期为 null 断点，走势图跳过。
 */
class GpaTrendTest {

    private fun record(
        name: String,
        credit: Double,
        score: String = "85",
        gradePoint: String = "3.5",
        examNature: String = "",
        courseNature: String = "",
        scoreNote: String = "",
    ) = GradeRecord(
        courseCode = "KC001", courseName = name, score = score, credit = credit, gradePoint = gradePoint,
        examNature = examNature, courseNature = courseNature, scoreNote = scoreNote, teacher = "",
    )

    @Test
    fun `映射 - 页面绩点直取 挂科与重修标记透传`() {
        val normal = record("课程A", 3.0, gradePoint = "3.5").toGpaCourse()
        assertEquals(3.5, normal.gradePoint!!, 1e-9)
        assertEquals(3.0, normal.credit, 1e-9)
        assertTrue(!normal.failed && !normal.retake)

        val failed = record("挂科课", 3.0, score = "不及格", gradePoint = "无").toGpaCourse()
        assertTrue(failed.failed)

        val retake = record("重修课", 2.0, examNature = "重修").toGpaCourse()
        assertTrue(retake.retake)
    }

    @Test
    fun `映射 - jd缺失按官方公式折算百分制 等级制不计`() {
        // cj 页无绩点列（jd 恒空）：百分制成绩按教务绩点页官方公式折算
        val byFormula = record("公式课", 3.0, score = "85", gradePoint = "").toGpaCourse()
        assertEquals(3.578125, byFormula.gradePoint!!, 1e-9)
        // 59 分：绩点 0（60 以下为 0），且 ≥50 未达嘉庚挂科线 → 计入但绩点 0
        val zeroPoint = record("临界课", 2.0, score = "59", gradePoint = "").toGpaCourse()
        assertEquals(0.0, zeroPoint.gradePoint!!, 1e-9)
        assertTrue(!zeroPoint.failed)
        // 等级成绩教务无折算规则 → null（不计学分不进加权）
        val graded = record("等级课", 2.0, score = "优", gradePoint = "").toGpaCourse()
        assertNull(graded.gradePoint)
    }

    @Test
    fun `组装 - 时间升序逐学期序列与合并总GPA`() {
        val trend = GpaTrendBuilder.build(
            labels = listOf("20251", "20261"),
            termGrades = listOf(
                listOf(record("课程A", 3.0, gradePoint = "4.0")),
                listOf(record("课程B", 1.0, gradePoint = "2.0")),
            ),
        )
        assertEquals(2, trend.points.size)
        assertEquals("20251", trend.points[0].label)
        assertEquals(4.0, trend.points[0].gpa!!, 1e-9)
        assertEquals(2.0, trend.points[1].gpa!!, 1e-9)
        // 合并：(3×4.0 + 1×2.0) / 4 = 3.5，不是逐学期平均 3.0
        assertEquals(3.5, trend.totalGpa!!, 1e-9)
        assertEquals(4.0, trend.totalCredits, 1e-9)
    }

    @Test
    fun `组装 - 全等级制学期为断点`() {
        // 百分制走公式折算，不再产生断点；断点只剩「整学期全为等级制/挂科课」
        val trend = GpaTrendBuilder.build(
            labels = listOf("20251", "20261"),
            termGrades = listOf(
                listOf(record("选修课", 2.0, score = "优", gradePoint = "")),
                listOf(record("新课", 2.0, gradePoint = "3.0")),
            ),
        )
        assertNull(trend.points[0].gpa)
        assertEquals(3.0, trend.points[1].gpa!!, 1e-9)
        assertEquals(2.0, trend.totalCredits, 1e-9)
    }

    @Test
    fun `组装 - 百分制jd缺失学期正常产出GPA与学分`() {
        val trend = GpaTrendBuilder.build(
            labels = listOf("20261"),
            termGrades = listOf(listOf(record("课程A", 3.0, score = "85", gradePoint = ""))),
        )
        assertEquals(3.578125, trend.totalGpa!!, 1e-9)
        assertEquals(3.0, trend.totalCredits, 1e-9)
    }

    @Test
    fun `组装 - 空输入返回空序列`() {
        val trend = GpaTrendBuilder.build(emptyList(), emptyList())
        assertTrue(trend.points.isEmpty())
        assertNull(trend.totalGpa)
    }
}
