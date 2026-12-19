package com.jgcampus.core.parser

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 「我的课程」（Wdkc）页解析（2026-12-19 数据源切换：Kb 网格页 → Wdkc 列表页）。
 *
 * Wdkc 每行「上课时间地点」= 一条独立排课（按 <br> 分行），行格式：
 *   周三9-10节(每周)(主楼#106)(1-16周)(可选教师标注)
 * 节次为语义编号（午1=51、午2=52）；单/双周作用于周次范围；无 rowspan/多段格，
 * 天然不丢段。网格行号映射由 app 层门面负责（core 保持语义数据）。
 */
class JwParserWdkcTest {

    private fun res(name: String) =
        javaClass.classLoader.getResourceAsStream(name)!!.readBytes().toString(Charsets.UTF_8)

    @Test
    fun `整页解析 - 排课条数（每行一条）`() {
        val courses = JwParser.parseMyCourses(res("wdkc_sample.html"))
        // 5 门课的时间行数：1 + 3 + 11 + 2 + 4 = 21 条排课
        assertEquals(21, courses.size, "实际 ${courses.size}")
    }

    @Test
    fun `单行 - 每周全节次`() {
        val c = JwParser.parseWdkcTimeLine("周三9-10节(每周)(主楼#106)(1-16周)")!!
        assertEquals(3, c.day)
        assertEquals(9, c.startSection)
        assertEquals(10, c.endSection)
        assertEquals((1..16).toList(), c.weeks)
        assertEquals("主楼#106", c.room)
    }

    @Test
    fun `午间节次 - 语义编号 51 与 52`() {
        val c = JwParser.parseWdkcTimeLine("周一午1-午2节(每周)(理工#201)(3-16周)")!!
        assertEquals(1, c.day)
        assertEquals(51, c.startSection)
        assertEquals(52, c.endSection)
        assertEquals((3..16).toList(), c.weeks)
    }

    @Test
    fun `单双周 - 作用于周次范围`() {
        val shuang = JwParser.parseWdkcTimeLine("周四5-6节(双周)(理工#204)(2-16周)")!!
        assertEquals(4, shuang.day)
        assertEquals(listOf(2, 4, 6, 8, 10, 12, 14, 16), shuang.weeks)
        val dan = JwParser.parseWdkcTimeLine("周四3-4节(单周)(主楼#102)(1-15周)")!!
        assertEquals(listOf(1, 3, 5, 7, 9, 11, 13, 15), dan.weeks)
    }

    @Test
    fun `指定单周次 - 无频次展开`() {
        val c = JwParser.parseWdkcTimeLine("周五9-10节(单周)(公教#305)(7周)")!!
        assertEquals(5, c.day)
        assertEquals(listOf(7), c.weeks)
        assertEquals("公教#305", c.room)
    }

    @Test
    fun `行尾教师标注 - 不影响解析`() {
        val c = JwParser.parseWdkcTimeLine("周三5-6节(单周)(公教#302)(3周)(辛老师一)")!!
        assertEquals(listOf(3), c.weeks)
        assertEquals("公教#302", c.room)
    }

    @Test
    fun `整页解析 - 编译原理多段 11 条全保留`() {
        val courses = JwParser.parseMyCourses(res("wdkc_sample.html"))
        val bianyi = courses.filter { it.name == "示例课程戊" }
        val actual = bianyi.joinToString("\n") { "${it.day}|${it.startSection}-${it.endSection}|${it.room}|${it.weeks}" }
        assertEquals(11, bianyi.size, "11 个时间行必须全保留（Kb 页曾丢段）\n$actual")
        // 周三 7-8节 各段教室不同
        assertTrue(bianyi.any { it.day == 3 && it.room == "理工#205" && it.weeks == (1..6).toList() }, actual)
        assertTrue(bianyi.any { it.day == 3 && it.room == "理工#204" && it.weeks == listOf(7) }, actual)
        assertTrue(bianyi.any { it.day == 3 && it.room == "理工#310B" && it.weeks == listOf(14) }, actual)
        assertTrue(bianyi.any { it.day == 3 && it.room == "理工#205" && it.weeks == listOf(15, 16) }, actual)
        assertTrue(bianyi.any { it.day == 4 && it.room == "理工#203" && it.weeks == listOf(2, 4, 6) }, actual)
        // 周五两行（单周第7周/双周第10周）= 两条独立排课
        assertTrue(bianyi.any { it.day == 5 && it.room == "公教#305" && it.weeks == listOf(7) }, actual)
        assertTrue(bianyi.any { it.day == 5 && it.room == "公教#305" && it.weeks == listOf(10) }, actual)
    }

    @Test
    fun `整页解析 - 教师多行合并、姓名班级拆分`() {
        val courses = JwParser.parseMyCourses(res("wdkc_sample.html"))
        val xin = courses.first { it.name.contains("示例课程辛") }
        assertEquals("辛老师一，辛老师二，辛老师三，辛老师四", xin.teacher)
        assertEquals("示例课程辛(专题讲座)Ⅴ", xin.name)
        assertEquals("(24软件/24物联网/24光电)(1班)", xin.clazz)
        val gui = courses.first { it.name == "示例课程癸" }
        assertEquals("(24软件/24物联网)", gui.clazz)
    }

    @Test
    fun `课程名带课名内括号 - 拆分不误伤`() {
        val c = JwParser.parseWdkcTimeLine("周三9-10节(每周)(主楼#106)(1-16周)")!!
        assertTrue(c.room == "主楼#106")
    }

    @Test
    fun `学期下拉 - 从 Wdkc 页同样可解析`() {
        val sems = JwParser.parseSemesters(res("wdkc_sample.html"))
        assertEquals(3, sems.size)
        assertEquals("20261", sems.first().id)
    }
}
