package com.jgcampus.data.model

import org.junit.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 学期模型（嘉庚原生 tmId 编码，Phase 3.6A）。
 * tm_id = 学年起始年 + 学期序号（20261 = 2026-2027 第1学期）；
 * 数值顺序天然等于学期时间顺序，rank 直接取 tmId 数值。
 */
class SemesterTest {

    @Test
    fun `tmId 构造与派生属性`() {
        val sem = Semester("20261")
        assertEquals("2026", sem.yearStart)
        assertEquals("1", sem.termNo)
        assertEquals("2026-2027", sem.yearRange)
        assertEquals("2026-2027 第1学期", sem.label)
    }

    @Test
    fun `rank 数值序即学期时间序`() {
        // 20252(2025-2026 第2) < 20261(2026-2027 第1) < 20262 < 20271
        val list = listOf(
            Semester("20271"), Semester("20252"), Semester("20262"), Semester("20261"),
        )
        assertEquals(
            listOf("20252", "20261", "20262", "20271"),
            list.sortedBy { it.rank }.map { it.tmId },
        )
    }

    @Test
    fun `isStandard - 第1第2学期true 短学期false`() {
        assertTrue(Semester("20261").isStandard)
        assertTrue(Semester("20262").isStandard)
        assertFalse(Semester("20263").isStandard, "短学期（预留）不进课表/考试/成绩")
    }

    @Test
    fun `非法 tmId 不崩溃`() {
        val sem = Semester("")
        assertEquals(0, sem.rank)
        assertFalse(sem.isStandard)
    }

    @Test
    fun `WeekDates - tmId 匹配`() {
        val sem = Semester("20261")
        val wd = WeekDates(LocalDate.parse("2026-09-07"), 20, "20261")
        assertTrue(wd.matches(sem))
        assertFalse(WeekDates(LocalDate.parse("2026-09-07"), 20, "20252").matches(sem))
    }

    @Test
    fun `WeekDates - 无学期标识且是当前学期则接受`() {
        val sem = Semester("20261")
        val blank = WeekDates(LocalDate.parse("2026-09-07"), 20, "")
        assertEquals(blank, blank.usableFor(sem, sem), "页面没标学期 + 目标即当前学期 → 接受")
        assertNull(blank.usableFor(sem, Semester("20252")), "目标非当前学期 → 弃用")
    }

    @Test
    fun `WeekDates JSON 往返`() {
        val wd = WeekDates(LocalDate.parse("2026-09-07"), 20, "20261")
        assertEquals(wd, WeekDates.fromJson(WeekDates.toJson(wd)))
    }
}
