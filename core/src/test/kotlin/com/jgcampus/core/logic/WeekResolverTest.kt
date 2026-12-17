package com.jgcampus.core.logic

import org.junit.jupiter.api.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * 周次三级兜底链（规格 v1.1 §2.2）：
 * ① 首页权威值存在 → 采用 ② 首页失败 → 沿用上次权威缓存
 * ③ 缓存也为空 → 固定开学日推算 ④ 全空 → null（UI 落到第 1 周）
 */
class WeekResolverTest {

    @Test
    fun `resolve - 首页权威值优先`() {
        assertEquals(13, WeekResolver.resolve(fetched = 13, cached = 12, fallback = 10))
    }

    @Test
    fun `resolve - 首页失败沿用缓存`() {
        assertEquals(12, WeekResolver.resolve(fetched = null, cached = 12, fallback = 10))
    }

    @Test
    fun `resolve - 缓存为空用开学日推算`() {
        assertEquals(10, WeekResolver.resolve(fetched = null, cached = null, fallback = 10))
    }

    @Test
    fun `resolve - 全空返回 null`() {
        assertNull(WeekResolver.resolve(fetched = null, cached = null, fallback = null))
    }

    @Test
    fun `weekFromTermStart - 开学当天为第1周`() {
        val monday = LocalDate.of(2026, 9, 7)
        assertEquals(1, WeekResolver.weekFromTermStart(monday, LocalDate.of(2026, 9, 7)))
        assertEquals(1, WeekResolver.weekFromTermStart(monday, LocalDate.of(2026, 9, 13)))
    }

    @Test
    fun `weekFromTermStart - 跨周递增`() {
        val monday = LocalDate.of(2026, 9, 7)
        assertEquals(2, WeekResolver.weekFromTermStart(monday, LocalDate.of(2026, 9, 14)))
        // 第 13 周：周一 11-30 与周日 12-06；12-07 已是第 14 周周一
        assertEquals(13, WeekResolver.weekFromTermStart(monday, LocalDate.of(2026, 11, 30)))
        assertEquals(13, WeekResolver.weekFromTermStart(monday, LocalDate.of(2026, 12, 6)))
        assertEquals(14, WeekResolver.weekFromTermStart(monday, LocalDate.of(2026, 12, 7)))
    }

    @Test
    fun `weekFromTermStart - 开学前或超出合理范围返回 null`() {
        val monday = LocalDate.of(2026, 9, 7)
        assertNull(WeekResolver.weekFromTermStart(monday, LocalDate.of(2026, 9, 6)))
        assertNull(WeekResolver.weekFromTermStart(monday, LocalDate.of(2027, 5, 1))) // >30 周
    }
}
