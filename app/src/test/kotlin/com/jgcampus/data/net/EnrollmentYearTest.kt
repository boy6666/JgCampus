package com.jgcampus.data.net

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * 学号反推入学年（Phase 3.6C）。
 * 嘉庚学号 = 院系缩写 + 年份后两位 + 序号（如 swe24006 → 2024 级）。
 * 启发式：取第一段连续数字的前两位作年份；越界（<2010 或 >当前年）视为非学生学号，返回 null。
 */
class EnrollmentYearTest {

    @Test
    fun `常规学号 - 小写院系缩写`() {
        assertEquals(2024, JgClient.enrollmentYearFrom("swe24006", thisYear = 2026))
    }

    @Test
    fun `常规学号 - 大写院系缩写`() {
        assertEquals(2026, JgClient.enrollmentYearFrom("SWE26012", thisYear = 2026))
    }

    @Test
    fun `无数字返回 null`() {
        assertNull(JgClient.enrollmentYearFrom("abcde", thisYear = 2026))
        assertNull(JgClient.enrollmentYearFrom("", thisYear = 2026))
    }

    @Test
    fun `年份过旧越界返回 null`() {
        assertNull(JgClient.enrollmentYearFrom("swe05003", thisYear = 2026), "2005 年不在合理区间")
    }

    @Test
    fun `年份在未来越界返回 null`() {
        assertNull(JgClient.enrollmentYearFrom("swe30001", thisYear = 2026), "2030 年尚未入学")
    }

    @Test
    fun `区间下限边界 - 2010 级有效`() {
        assertEquals(2010, JgClient.enrollmentYearFrom("fin10012", thisYear = 2026))
    }
}
