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
        cj: String = "85",
        jd: String = "3.5",
        ksxz: String = "",
        kcxzmc: String = "",
        cjbz: String = "",
    ) = GradeRecord(
        kch = "KC001", kcmc = name, cj = cj, xf = credit, jd = jd,
        ksxz = ksxz, kcxzmc = kcxzmc, cjbz = cjbz, jsxm = "",
    )

    @Test
    fun `映射 - 页面绩点直取 挂科与重修标记透传`() {
        val normal = record("课程A", 3.0, jd = "3.5").toGpaCourse()
        assertEquals(3.5, normal.gradePoint!!, 1e-9)
        assertEquals(3.0, normal.credit, 1e-9)
        assertTrue(!normal.failed && !normal.retake)

        val failed = record("挂科课", 3.0, cj = "不及格", jd = "无").toGpaCourse()
        assertTrue(failed.failed)

        val retake = record("重修课", 2.0, ksxz = "重修").toGpaCourse()
        assertTrue(retake.retake)
    }

    @Test
    fun `组装 - 时间升序逐学期序列与合并总GPA`() {
        val trend = GpaTrendBuilder.build(
            labels = listOf("20251", "20261"),
            termGrades = listOf(
                listOf(record("课程A", 3.0, jd = "4.0")),
                listOf(record("课程B", 1.0, jd = "2.0")),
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
    fun `组装 - 绩点缺失学期为断点`() {
        val trend = GpaTrendBuilder.build(
            labels = listOf("20251", "20261"),
            termGrades = listOf(
                listOf(record("旧课", 2.0, jd = "")),   // jd 空 = 绩点未知（cj 页无绩点列）
                listOf(record("新课", 2.0, jd = "3.0")),
            ),
        )
        assertNull(trend.points[0].gpa)
        assertEquals(3.0, trend.points[1].gpa!!, 1e-9)
        // 断点学期学分不计入总学分
        assertEquals(2.0, trend.totalCredits, 1e-9)
    }

    @Test
    fun `组装 - 全部无绩点时总GPA为null`() {
        val trend = GpaTrendBuilder.build(
            labels = listOf("20261"),
            termGrades = listOf(listOf(record("课程A", 3.0, jd = ""))),
        )
        assertNull(trend.totalGpa)
        assertEquals(0.0, trend.totalCredits, 1e-9)
    }

    @Test
    fun `组装 - 空输入返回空序列`() {
        val trend = GpaTrendBuilder.build(emptyList(), emptyList())
        assertTrue(trend.points.isEmpty())
        assertNull(trend.totalGpa)
    }
}
