package com.jgcampus.core.logic

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 绩点计算器（规格 Task 7.1，PRD §2.5 走势规划）：
 *
 * 输入绩点来源由调用方决定（页面自带 jd 或折算公式），计算器只做聚合：
 * - 有效课程 = 未挂科 && 非重修 && 有绩点 && 学分 > 0；无效课程整条排除
 *   （挂科不产生学分，对齐 computeGradeStats 既有约定；重修排除为规格合同，
 *   具体口径待官方细则校准）。
 * - 学期 GPA = Σ(绩点×学分) / Σ学分（有效课程）；无有效课程返回 null。
 * - 总 GPA = 全部学期合并加权（不是逐学期 GPA 的简单平均）。
 * - 走势序列与标签一一对应，无有效课程的学期为 null 断点，走势图跳过。
 */
class GpaCalculatorTest {

    private fun course(
        name: String,
        credit: Double,
        gradePoint: Double?,
        failed: Boolean = false,
        retake: Boolean = false,
    ) = GpaCourse(name, credit, gradePoint, failed, retake)

    @Test
    fun `学期GPA - 学分加权平均`() {
        val gpa = GpaCalculator.semesterGpa(
            listOf(
                course("课程A", 3.0, 3.5),
                course("课程B", 2.0, 4.0),
            )
        )
        assertEquals(3.7, gpa!!, 1e-9)
    }

    @Test
    fun `挂科课程 - 整条排除不进学分也不进加权`() {
        val courses = listOf(
            course("课程A", 3.0, 3.5),
            course("挂科课", 4.0, null, failed = true),
        )
        assertEquals(3.5, GpaCalculator.semesterGpa(courses)!!, 1e-9)
        assertEquals(3.0, GpaCalculator.semesterCredits(courses), 1e-9)
    }

    @Test
    fun `重修课程 - 整条排除`() {
        val courses = listOf(
            course("课程A", 3.0, 3.5),
            course("重修课", 2.0, 4.0, retake = true),
        )
        assertEquals(3.5, GpaCalculator.semesterGpa(courses)!!, 1e-9)
        assertEquals(3.0, GpaCalculator.semesterCredits(courses), 1e-9)
    }

    @Test
    fun `未知绩点 - 排除（不进学分也不进加权）`() {
        val courses = listOf(
            course("课程A", 3.0, 3.5),
            course("未知绩点课", 2.0, null),
        )
        assertEquals(3.5, GpaCalculator.semesterGpa(courses)!!, 1e-9)
        assertEquals(3.0, GpaCalculator.semesterCredits(courses), 1e-9)
    }

    @Test
    fun `学分为0 - 排除`() {
        val courses = listOf(
            course("课程A", 3.0, 3.5),
            course("零学分", 0.0, 4.0),
        )
        assertEquals(3.5, GpaCalculator.semesterGpa(courses)!!, 1e-9)
    }

    @Test
    fun `学期全无效 - GPA返回null`() {
        assertNull(GpaCalculator.semesterGpa(emptyList()))
        assertNull(
            GpaCalculator.semesterGpa(
                listOf(course("挂科课", 3.0, null, failed = true))
            )
        )
    }

    @Test
    fun `总GPA - 全学期合并加权而非逐学期平均`() {
        val terms = listOf(
            listOf(course("课程A", 3.0, 4.0)),
            listOf(course("课程B", 1.0, 2.0)),
        )
        // 合并：(3×4.0 + 1×2.0) / 4 = 3.5；逐学期平均会是 (4.0+2.0)/2 = 3.0
        val total = GpaCalculator.totalGpa(terms)!!
        assertEquals(3.5, total, 1e-9)
        assertTrue(total != 3.0)
    }

    @Test
    fun `总GPA - 全部学期无有效课程返回null`() {
        assertNull(GpaCalculator.totalGpa(emptyList()))
        assertNull(
            GpaCalculator.totalGpa(
                listOf(listOf(course("挂科课", 3.0, null, failed = true)))
            )
        )
    }

    @Test
    fun `走势序列 - 与标签一一对应且无有效课程为断点`() {
        val series = GpaCalculator.gpaSeries(
            labels = listOf("20251", "20252", "20261"),
            terms = listOf(
                listOf(course("课程A", 3.0, 4.0)),
                listOf(course("挂科课", 2.0, null, failed = true)),
                listOf(course("课程B", 2.0, 2.5), course("课程C", 2.0, 3.5)),
            ),
        )
        assertEquals(3, series.size)
        assertEquals("20251", series[0].label)
        assertEquals(4.0, series[0].gpa!!, 1e-9)
        assertEquals(3.0, series[0].credits, 1e-9)
        assertEquals("20252", series[1].label)
        assertNull(series[1].gpa)
        assertEquals("20261", series[2].label)
        assertEquals(3.0, series[2].gpa!!, 1e-9)
        assertEquals(4.0, series[2].credits, 1e-9)
    }

    @Test
    fun `走势序列 - 空输入返回空序列`() {
        assertTrue(GpaCalculator.gpaSeries(emptyList(), emptyList()).isEmpty())
    }
}
