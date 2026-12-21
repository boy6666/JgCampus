package com.jgcampus.core.logic

import com.jgcampus.core.model.AdjustRecord
import org.junit.jupiter.api.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * AdjustedTimetableResolver 测试（补课实时课表架构重构，2026-12-21）：
 * 输入原始课表（BaseCourse，行号已就位）+ 调停补课记录 + 当前周日期，
 * 输出「调整后视图」= 补/调加卡 + 停课标记。用例全部取自真实抓包形状。
 */
class AdjustedTimetableResolverTest {

    private val week15 = (21..27).map { LocalDate.of(2026, 12, it) } // 第15周 12/21-12/27

    private fun base(name: String, clazz: String, vararg rows: Int) =
        AdjustedTimetableResolver.BaseCourse(name, clazz, rows.toList())

    private fun rec(
        type: String,
        name: String,
        date: String,
        section: String,
        room: String = "公1#305",
    ) = AdjustRecord(type, name, "颜逸凡", "15", "周五", section, date, room)

    // ---- 补课/调课 → 加卡 ----

    @Test
    fun `补课记录产出加卡 - 行号由节次文本换算`() {
        val base = listOf(base("编译原理", "(24软件)(2班)", 9, 10))
        val view = AdjustedTimetableResolver.resolve(
            base,
            listOf(rec("补课", "编译原理(24软件)(2班)", "2026-12-25", "9-10")),
            week15,
        )
        assertEquals(1, view.extraCards.size)
        val card = view.extraCards[0]
        assertEquals(LocalDate.of(2026, 12, 25), card.date)
        assertEquals(11, card.startRow)
        assertEquals(12, card.endRow)
        assertEquals("补课", card.type)
        assertEquals("公1#305", card.room)
    }

    @Test
    fun `课名主干剥掉班级后缀`() {
        val base = listOf(base("编译原理", "(24软件)(2班)", 7, 8))
        val view = AdjustedTimetableResolver.resolve(
            base,
            listOf(rec("补课", "编译原理(24软件)(2班)", "2026-12-25", "9-10")),
            week15,
        )
        assertEquals("编译原理", view.extraCards[0].courseName)
    }

    @Test
    fun `调课记录同样加卡`() {
        val view = AdjustedTimetableResolver.resolve(
            listOf(base("操作系统", "(24软件)(2班)", 3, 4)),
            listOf(rec("调课", "操作系统(24软件)(2班)", "2026-12-24", "3-4", "主5#418")),
            week15,
        )
        assertEquals("调课", view.extraCards[0].type)
        assertEquals(listOf(3, 4), listOf(view.extraCards[0].startRow, view.extraCards[0].endRow))
    }

    // ---- 过滤 ----

    @Test
    fun `非本人记录不产出`() {
        // 1班学生不吃 2班 的记录
        val base = listOf(base("编译原理", "(24软件)(1班)", 7, 8))
        val view = AdjustedTimetableResolver.resolve(
            base,
            listOf(rec("补课", "编译原理(24软件)(2班)", "2026-12-25", "9-10")),
            week15,
        )
        assertTrue(view.extraCards.isEmpty())
        assertTrue(view.cancelMarks.isEmpty())
    }

    @Test
    fun `当前周之外的记录不产出`() {
        val base = listOf(base("编译原理", "(24软件)(2班)", 9, 10))
        val view = AdjustedTimetableResolver.resolve(
            base,
            listOf(rec("补课", "编译原理(24软件)(2班)", "2027-01-01", "9-10")),
            week15,
        )
        assertTrue(view.extraCards.isEmpty())
    }

    @Test
    fun `日期无法解析的记录跳过`() {
        val base = listOf(base("编译原理", "(24软件)(2班)", 9, 10))
        val view = AdjustedTimetableResolver.resolve(
            base,
            listOf(rec("补课", "编译原理(24软件)(2班)", "第十六周", "9-10")),
            week15,
        )
        assertTrue(view.extraCards.isEmpty())
    }

    // ---- 停课 → 标记（置灰/隐藏用） ----

    @Test
    fun `停课记录产出取消标记 - 键为日期加课名主干`() {
        val base = listOf(base("中西文化比较", "(2班)", 9, 10))
        val view = AdjustedTimetableResolver.resolve(
            base,
            listOf(rec("停课", "中西文化比较(2班)", "2026-12-25", "9-10", "公1#203")),
            week15,
        )
        val rows = view.cancelMarks["2026-12-25|中西文化比较"]
        assertEquals(setOf(11, 12), rows)
        assertTrue(view.extraCards.isEmpty(), "停课不加卡")
    }

    @Test
    fun `空记录返回空视图`() {
        val view = AdjustedTimetableResolver.resolve(listOf(base("编译原理", "(24软件)(2班)", 7, 8)), emptyList(), week15)
        assertTrue(view.extraCards.isEmpty())
        assertTrue(view.cancelMarks.isEmpty())
    }
}
