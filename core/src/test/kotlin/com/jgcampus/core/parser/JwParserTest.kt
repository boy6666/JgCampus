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
            "示例课程甲(A)(24软件)(1班)\n甲老师\n主楼#101\n1-16周(每周)", 1, 1, 2
        ).first()
        assertEquals("示例课程甲(A)", c.name)
        assertEquals("(24软件)(1班)", c.clazz)
        assertEquals("甲老师", c.teacher)
        assertEquals("主楼#101", c.room)
        assertEquals(1, c.day)
        assertEquals(1, c.startSection)
        assertEquals(2, c.endSection)
        assertEquals((1..16).toList(), c.weeks)
    }

    @Test
    fun `parseCourseCell - 多段周次`() {
        val c = JwParser.parseCourseCell(
            "示例课程戊(24软件)(1班)\n戊老师\n理工#203\n2-6周(双周) 10-12周(双周)", 5, 3, 4
        ).first()
        assertEquals("示例课程戊", c.name)
        assertEquals(listOf(2, 4, 6, 10, 12), c.weeks)
    }

    @Test
    fun `parseTimetable - 真实样本全量解析`() {
        val courses = JwParser.parseTimetable(res("kb_sample.html"))
        // 11 个格子；9 个单段 + 示例课程戊两格多段（2 段 + 3 段）= 14 条
        assertEquals(14, courses.size, "应解析出 14 条排课，实际 ${courses.size}")
        // 抽查：示例课程甲 周一 1-2节
        val kc1 = courses.filter { it.name.contains("示例课程甲") }
        assertTrue(kc1.isNotEmpty())
        val mon = kc1.first()
        assertEquals(1, mon.day)
        assertEquals("甲老师", mon.teacher)
        // 抽查：示例课程戊多段段次齐全（原编译原理，曾因 lastOrNull 丢失前面段次）
        val kc5 = courses.filter { it.name.contains("示例课程戊") }
        assertEquals(5, kc5.size, "两格多段应拆出 5 条（2+3），实际 ${kc5.size}")
        assertTrue(kc5.any { it.weeks.contains(15) && it.room == "理工#205" }, "15-16 周段（理工#205）必须保留")
        assertTrue(kc5.any { it.weeks.contains(7) && it.room == "理工#204" }, "第 7 周段（理工#204）必须保留")
        assertTrue(kc5.any { it.weeks.contains(14) && it.room == "理工#310B" }, "第 14 周段（理工#310B）必须保留")
        assertTrue(kc5.any { it.weeks == listOf(2, 4, 6, 10, 12) && it.room == "理工#203" }, "双周段（理工#203）")
        // 注意：合成样本把真实教室 理工#406 映射成了 理工#204（隐私化替换表）
        assertTrue(kc5.any { it.weeks == listOf(14, 16) && it.room == "理工#204" }, "双周段（理工#204，原#406）")
        // 抽查：示例课程辛（原形势与政策）单教室多周次行全保留
        val kc8 = courses.filter { it.name.contains("示例课程辛") }
        assertEquals(listOf(3, 6, 9, 12), kc8.first().weeks)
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
    fun `parseAdjust - 真实样本逐行取类型列`() {
        // 2026-12-20 实测抓包（swe24063 会话）：调/停课表调课与停课逐行混排，
        // 类型必须取数据行「类型」列，不能整表统一标「调/停课」——网格渲染靠它区分加卡/置灰
        val adjusts = JwParser.parseAdjust(res("tbk_sample_records.html"))
        assertEquals(20, adjusts.size)
        assertEquals(10, adjusts.count { it.type == "调课" })
        assertEquals(1, adjusts.count { it.type == "停课" })
        assertEquals(9, adjusts.count { it.type == "补课" })
        val stop = adjusts.first { it.type == "停课" }
        assertEquals("中西文化比较(2班)", stop.courseName)
        assertEquals("2026-09-25", stop.date)
        assertEquals("7-8", stop.section)
        val makeup = adjusts.first { it.type == "补课" }
        assertEquals("信息安全技术(23软件)(1班)", makeup.courseName)
        assertEquals("2026-10-14", makeup.date)
        assertEquals("5-6", makeup.section)
    }

    @Test
    fun `parseGrades - 真实成绩样本`() {
        val grades = JwParser.parseGrades(res("cj_sample.html"))
        assertTrue(grades.size >= 3, "至少 3 门成绩，实际 ${grades.size}")
        val kc2 = grades.first { it.courseName.contains("示例课程二") }
        assertEquals("91", kc2.score)
        assertEquals("3", kc2.credit)
    }
}
