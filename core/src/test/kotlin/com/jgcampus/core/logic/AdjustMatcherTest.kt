package com.jgcampus.core.logic

import com.jgcampus.core.model.AdjustRecord
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * 调停补课记录 × 学生课程画像 匹配测试（补课实时课表 2026-12-21）。
 * tbk 页为院级公告板（实测含 23/24/25 级多班记录），必须过滤出与登录学生相关的记录。
 * 用例全部取自真实抓包形状（swe24006=1班 / swe24063=2班）。
 */
class AdjustMatcherTest {

    private fun rec(type: String, name: String, date: String = "2026-12-25", section: String = "5-6") =
        AdjustRecord(type, name, "老师", "15", "周五", section, date, "公1#305")

    private val swe24006 = listOf(
        AdjustMatcher.StudentCourse("编译原理", "(24软件)(1班)"),
        AdjustMatcher.StudentCourse("操作系统", "(24软件)(1班)"),
    )
    private val swe24063 = listOf(
        AdjustMatcher.StudentCourse("软件工程", "(24软件)(2班)"),
    )

    @Test
    fun `班级级命中 - 2班学生命中本班编译原理补课`() {
        assertTrue(AdjustMatcher.isPersonal(rec("补课", "编译原理(24软件)(2班)"), swe24063))
    }

    @Test
    fun `串班拒绝 - 1班学生不命中2班记录`() {
        assertFalse(AdjustMatcher.isPersonal(rec("补课", "编译原理(24软件)(2班)"), swe24006))
    }

    @Test
    fun `跨年级专业拒绝 - 25大数据的记录对24软件学生无效`() {
        assertFalse(AdjustMatcher.isPersonal(rec("补课", "人工智能(25大数据技术)(2班)"), swe24063))
    }

    @Test
    fun `课程级命中 - 课名一致且无班号冲突`() {
        val courses = listOf(AdjustMatcher.StudentCourse("跨平台移动App设计", "(24软件)(1班)"))
        assertTrue(AdjustMatcher.isPersonal(rec("补课", "跨平台移动App设计(24软件)"), courses))
    }

    @Test
    fun `完全无关课程拒绝`() {
        assertFalse(AdjustMatcher.isPersonal(rec("调课", "中西文化比较(2班)"), swe24006))
    }

    @Test
    fun `personalRecords 过滤列表并保持顺序`() {
        val records = listOf(
            rec("补课", "编译原理(24软件)(2班)", "2026-12-25"),
            rec("补课", "人工智能(25大数据技术)(2班)", "2026-12-23"),
            rec("调课", "操作系统(24软件)(2班)", "2026-11-19"),
        )
        val out = AdjustMatcher.personalRecords(records, swe24063)
        assertEquals(listOf("2026-12-25", "2026-11-19"), out.map { it.date })
    }

    @Test
    fun `classTokens 提取班级画像`() {
        assertEquals(setOf("(24软件)", "(2班)"), AdjustMatcher.classTokens("(24软件)(2班)"))
    }
}
