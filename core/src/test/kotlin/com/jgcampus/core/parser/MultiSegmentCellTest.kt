package com.jgcampus.core.parser

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 多段排课格子解析（2026-12-19「后面几周周四课消失」根因修复）：
 * 一格多段（换教室/分周段）此前 lastOrNull 只保留最后一个周次行，前面的段全丢。
 * 修复后：按 ---- 分隔符切段，每段一条 Course（继承课程名/教师，各自教室+周次集合）。
 */
class MultiSegmentCellTest {

    @Test
    fun `单段格子 - 行为不变（返回单元素列表）`() {
        val out = JwParser.parseCourseCell(
            "示例课程甲(A)(24软件)(1班)\n甲老师\n主楼#101\n1-16周(每周)", 1, 1, 2
        )
        assertEquals(1, out.size)
        val c = out[0]
        assertEquals("示例课程甲(A)", c.name)
        assertEquals("(24软件)(1班)", c.clazz)
        assertEquals("甲老师", c.teacher)
        assertEquals("主楼#101", c.room)
        assertEquals((1..16).toList(), c.weeks)
    }

    @Test
    fun `多段格子 - 每段一条课（各自教室与周次）`() {
        val out = JwParser.parseCourseCell(
            "示例课程戊(24软件)(1班)\n戊老师\n" +
                "---- ---- ----\n理工#205\n1-6周(每周)\n9-13周(每周)\n15-16周(每周)\n" +
                "---- ---- ----\n理工#204\n7-7周(单周)\n" +
                "---- ---- ----\n理工#310B\n14-14周(双周)",
            4, 3, 4,
        )
        assertEquals(3, out.size, "三段应产生三条课，实际 ${out.map { it.room }}")
        assertEquals("理工#205", out[0].room)
        assertEquals((1..6).toList() + (9..13).toList() + listOf(15, 16), out[0].weeks)
        assertEquals("理工#204", out[1].room)
        assertEquals(listOf(7), out[1].weeks)
        assertEquals("理工#310B", out[2].room)
        assertEquals(listOf(14), out[2].weeks)
        // 课程名/教师/星期/节次继承
        assertTrue(out.all { it.name == "示例课程戊" && it.teacher == "戊老师" && it.day == 4 })
        assertTrue(out.all { it.startSection == 3 && it.endSection == 4 })
    }

    @Test
    fun `单教室多周次行 - 周次全量保留（形势与政策场景）`() {
        val out = JwParser.parseCourseCell(
            "示例课程辛(专题讲座)Ⅴ(24软件/24物联网/24光电)(1班)\n" +
                "辛老师一,辛老师二,辛老师三,辛老师四\n公教#302\n" +
                "3-3周(单周)(辛老师一)\n6-6周(双周)(辛老师二)\n9-9周(单周)(辛老师三)\n12-12周(双周)(辛老师四)",
            3, 7, 8,
        )
        assertEquals(1, out.size)
        assertEquals(listOf(3, 6, 9, 12), out[0].weeks, "四个周段必须全保留，此前只剩最后一行")
    }

    @Test
    fun `跨双周多段 - 合并进同段周次集合`() {
        val out = JwParser.parseCourseCell(
            "示例课程戊(24软件)(1班)\n戊老师\n" +
                "---- ---- ----\n理工#203\n2-6周(双周)\n10-12周(双周)\n" +
                "---- ---- ----\n理工#406\n14-14周(双周)\n16-16周(双周)",
            3, 3, 4,
        )
        assertEquals(2, out.size)
        assertEquals(listOf(2, 4, 6, 10, 12), out[0].weeks)
        assertEquals(listOf(14, 16), out[1].weeks)
    }
}
