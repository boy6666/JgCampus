package com.jgcampus.core.logic

import org.junit.jupiter.api.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 假期校历（规格 v1.1 §2.17）：放假区间不计入教学周。
 *
 * 规则：假期吞掉的**周一~周五教学日**每满 5 天折抵 1 个教学周（7 天连休≈5 个教学日→跳 1 周；
 * 元旦 1~3 天小假→不跳）。date 落在假期内返回 null（UI 显示「假期中」）。
 * 注意：本推算只作第三级兜底与翻周日期修正——首页权威周次永远优先。
 * 用例锚定 2026 年国庆：10-01(周四)~10-07(周三)，开学日设 2026-09-07(周一)。
 */
class TermCalendarTest {

    private val week1Monday = LocalDate.of(2026, 9, 7)
    private val calendar = TermCalendar(
        listOf(TermCalendar.Holiday("国庆", LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 7)))
    )

    @Test
    fun `isHoliday - 假期区间内为真`() {
        assertTrue(calendar.isHoliday(LocalDate.of(2026, 10, 1)))
        assertTrue(calendar.isHoliday(LocalDate.of(2026, 10, 3)))
        assertTrue(calendar.isHoliday(LocalDate.of(2026, 10, 7)))
    }

    @Test
    fun `isHoliday - 假期外为假`() {
        assertFalse(calendar.isHoliday(LocalDate.of(2026, 9, 30)))
        assertFalse(calendar.isHoliday(LocalDate.of(2026, 10, 8)))
    }

    @Test
    fun `weekOf - 假期中的日期返回 null`() {
        assertNull(calendar.weekOf(LocalDate.of(2026, 10, 1), week1Monday))
        assertNull(calendar.weekOf(LocalDate.of(2026, 10, 6), week1Monday))
    }

    @Test
    fun `weekOf - 假期前连续计数`() {
        assertEquals(1, calendar.weekOf(LocalDate.of(2026, 9, 7), week1Monday))
        assertEquals(3, calendar.weekOf(LocalDate.of(2026, 9, 21), week1Monday)) // 第3周周一
        assertEquals(4, calendar.weekOf(LocalDate.of(2026, 9, 30), week1Monday)) // 假期前最后一天
    }

    @Test
    fun `weekOf - 假期后跳过国庆周（10-08 属第4教学周）`() {
        // 10-08 自然周序 5，假期吞 8 个工作日中 5 个折抵 1 周 → 第 4 教学周
        assertEquals(4, calendar.weekOf(LocalDate.of(2026, 10, 8), week1Monday))
        assertEquals(4, calendar.weekOf(LocalDate.of(2026, 10, 11), week1Monday)) // 同周日
        assertEquals(5, calendar.weekOf(LocalDate.of(2026, 10, 12), week1Monday)) // 下周一
    }

    @Test
    fun `weekOf - 小假不折抵教学周`() {
        val newYear = TermCalendar(
            listOf(TermCalendar.Holiday("元旦", LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 3)))
        )
        // 元旦 3 天只吞 1~2 个教学日，不足 5 → 不跳周
        assertEquals(18, newYear.weekOf(LocalDate.of(2027, 1, 4), week1Monday))
    }

    @Test
    fun `weekOf - 空假期表退化为连续周推算`() {
        val empty = TermCalendar(emptyList())
        assertEquals(1, empty.weekOf(week1Monday, week1Monday))
        assertEquals(14, empty.weekOf(LocalDate.of(2026, 12, 7), week1Monday))
    }

    @Test
    fun `daysUntilHoliday - 距下个假期天数`() {
        assertEquals(11, calendar.daysUntilHoliday(LocalDate.of(2026, 9, 20)))
        assertEquals(1, calendar.daysUntilHoliday(LocalDate.of(2026, 9, 30)))
        // 假期开始当天起即为「假期中」（UI 用 holidayAt 显示横幅），不再给倒数
        assertNull(calendar.daysUntilHoliday(LocalDate.of(2026, 10, 1)))
        assertNull(calendar.daysUntilHoliday(LocalDate.of(2026, 10, 5))) // 已在假期中
        assertNull(calendar.daysUntilHoliday(LocalDate.of(2026, 10, 10))) // 假期已过
    }

    @Test
    fun `holidayAt - 当前所处假期（供「假期中（国庆）」文案）`() {
        assertEquals("国庆", calendar.holidayAt(LocalDate.of(2026, 10, 3))?.name)
        assertNull(calendar.holidayAt(LocalDate.of(2026, 9, 20)))
    }
}
