package com.jgcampus.ui.schedule

import com.jgcampus.data.model.Semester
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 默认学期选择测试（「打开显示本周课程」排查，2026-12-20；12-21 补未来学期封顶）：
 * 缓存列表时间倒序（最新在前），但默认学期应优先选「今天落在其周次范围内」的在授学期，
 * 且绝不取超过日期推算当前学期（maxRank）的未来学期——未发布学期无校历，
 * 会导致周次双失效、落「全部课程」页。
 */
class PickDefaultSemesterTest {

    private val s20261 = Semester("20261")
    private val s20262 = Semester("20262")

    @Test
    fun `prefers in-session semester over newest`() {
        // 最新缓存是未发布的 20262，但在授的是 20261 → 应选 20261
        val out = pickDefaultSemester(listOf(s20262, s20261), weekOfToday = { if (it == s20261) 15 else null })
        assertEquals(s20261, out)
    }

    @Test
    fun `falls back to newest when no semester is in session`() {
        val out = pickDefaultSemester(listOf(s20262, s20261), weekOfToday = { null })
        assertEquals(s20262, out)
    }

    @Test
    fun `in-session newest wins naturally`() {
        val out = pickDefaultSemester(listOf(s20262, s20261), weekOfToday = { if (it == s20262) 3 else null })
        assertEquals(s20262, out)
    }

    @Test
    fun `empty list returns null`() {
        assertEquals(null, pickDefaultSemester(emptyList(), weekOfToday = { 1 }))
    }

    @Test
    fun `future semester beyond current rank is excluded`() {
        // 默认学期绝不取超过日期推算当前学期的未来学期（20262 未发布陷阱）
        val out = pickDefaultSemester(
            sems = listOf(s20262, s20261),
            weekOfToday = { null },
            maxRank = Semester("20261").rank,
        )
        assertEquals(s20261, out)
    }

    @Test
    fun `future semester excluded even when it is the only cached one`() {
        val out = pickDefaultSemester(
            sems = listOf(s20262),
            weekOfToday = { null },
            maxRank = Semester("20261").rank,
        )
        assertEquals(null, out)
    }
}
