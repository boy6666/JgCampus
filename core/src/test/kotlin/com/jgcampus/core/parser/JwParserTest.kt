package com.jgcampus.core.parser

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class JwParserTest {

    private fun res(name: String) =
        javaClass.classLoader.getResourceAsStream(name)!!.readBytes().toString(Charsets.UTF_8)

    @Test
    fun `parseWeeks - 每周`() {
        assertEquals((1..16).toList(), JwParser.parseWeeks("1-16周(每周)"))
    }

    @Test
    fun `parseWeeks - 单周`() {
        assertEquals(listOf(1, 3, 5, 7, 9, 11, 13, 15), JwParser.parseWeeks("1-15周(单周)"))
    }

    @Test
    fun `parseWeeks - 双周`() {
        assertEquals(listOf(2, 4, 6), JwParser.parseWeeks("1-6周(双周)"))
    }

    @Test
    fun `parseWeeks - 多段`() {
        assertEquals(listOf(2, 4, 6, 10, 12), JwParser.parseWeeks("2-6周(双周) 10-12周(双周)"))
    }

    @Test
    fun `parseCourseCell - 完整四行`() {
        val c = JwParser.parseCourseCell(
            "软件质量与测试(A)(24软件)(1班)\n辜萍萍\n主5#408\n1-16周(每周)", 1, 1, 2
        )!!
        assertEquals("软件质量与测试(A)", c.name)
        assertEquals("(24软件)(1班)", c.clazz)
        assertEquals("辜萍萍", c.teacher)
        assertEquals("主5#408", c.room)
        assertEquals(1, c.day)
        assertEquals(1, c.startSection)
        assertEquals(2, c.endSection)
        assertEquals((1..16).toList(), c.weeks)
    }

    @Test
    fun `parseCourseCell - 多段周次`() {
        val c = JwParser.parseCourseCell(
            "编译原理(24软件)(1班)\n郭一晶\n理工#305B\n2-6周(双周) 10-12周(双周)", 5, 3, 4
        )!!
        assertEquals("编译原理", c.name)
        assertEquals(listOf(2, 4, 6, 10, 12), c.weeks)
    }

    @Test
    fun `parseTimetable - 真实样本全量解析`() {
        val courses = JwParser.parseTimetable(res("kb_sample.html"))
        // 样本 41 个 daycss 格中仅 11 个有内容（其余为空网格占位），2026 春季实际排课 11 条
        assertEquals(11, courses.size, "应解析出 11 门排课，实际 ${courses.size}")
        // 抽查：软件质量与测试 周一 1-2节
        val swqc = courses.filter { it.name.contains("软件质量与测试") }
        assertTrue(swqc.isNotEmpty())
        val mon = swqc.first()
        assertEquals(1, mon.day)
        assertEquals("辜萍萍", mon.teacher)
        // 抽查：编译原理含双周多段
        val byyl = courses.filter { it.name.contains("编译原理") }
        assertTrue(byyl.any { it.weeks.size < 16 }, "编译原理应为部分周次")
        // 所有课程周次合法
        assertTrue(courses.all { it.weeks.isNotEmpty() })
        assertTrue(courses.all { it.day in 1..7 })
    }

    @Test
    fun `parseExams - 空记录返回空列表`() {
        assertEquals(0, JwParser.parseExams(res("ksap_sample.html")).size)
    }

    @Test
    fun `parseAdjust - 空记录返回空列表`() {
        assertEquals(0, JwParser.parseAdjust(res("tbk_sample.html")).size)
    }

    @Test
    fun `parseGrades - 真实成绩样本`() {
        val grades = JwParser.parseGrades(res("cj_sample.html"))
        assertTrue(grades.size >= 3, "至少 3 门成绩，实际 ${grades.size}")
        val java = grades.first { it.courseName.contains("Java") }
        assertEquals("97", java.score)
        assertEquals("3", java.credit)
    }
}
