package com.jgcampus.data.model

import org.junit.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * HolidayAdjustCalendar 的假期块/倒数 API（规格 v1.1 §2.17）。
 * holidayBlocks = 公告 Block + 学校停课段（putSchoolOff），供 TermCalendar 周次折抵与 UI 倒数。
 */
class HolidayAdjustCalendarTest {

    @Test
    fun `holidayBlocks - 含 2026 国庆与学校停课段`() {
        val blocks = HolidayAdjustCalendar.holidayBlocks()
        val national = blocks.filter { it.name == "国庆节" }
        // 公告段 10-01~10-07 与学校停课段 09-28~09-30 都要进来
        assertTrue(national.any { it.start == LocalDate.of(2026, 10, 1) && it.end == LocalDate.of(2026, 10, 7) })
        assertTrue(national.any { it.start == LocalDate.of(2026, 9, 28) && it.end == LocalDate.of(2026, 9, 30) })
    }

    @Test
    fun `nextHoliday - 9 月 20 日下一个假期是中秋`() {
        val next = HolidayAdjustCalendar.nextHoliday(LocalDate.of(2026, 9, 20))
        assertEquals("中秋节", next?.name)
        assertEquals(LocalDate.of(2026, 9, 25), next?.start)
    }

    @Test
    fun `nextHoliday - 假期中与耗尽后返回 null`() {
        // 9-29 在停课段内：没有「严格晚于今天」的段起点？有——10-01 国庆段。
        // 语义保持与 TermCalendar.daysUntilHoliday 一致：假期中返回 null（UI 用 holidayName 显示假期中）
        assertNull(HolidayAdjustCalendar.nextHoliday(LocalDate.of(2026, 9, 29)))
        assertNull(HolidayAdjustCalendar.nextHoliday(LocalDate.of(2027, 2, 1))) // 2027 只录到元旦
    }

    @Test
    fun `holidayBlocks - 按开始日升序`() {
        val starts = HolidayAdjustCalendar.holidayBlocks().map { it.start }
        assertEquals(starts.sorted(), starts)
    }
}
