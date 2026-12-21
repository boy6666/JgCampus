package com.jgcampus.ui.xk

import com.jgcampus.core.model.XkCourseClass
import com.jgcampus.core.model.XkRound
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 选课搭建器首屏状态（Task 15A.4）：
 * - 状态门控三分支：以教务服务器时间为锚（UI 不得用本机时间）vs 轮次起止；
 * - 学分按轮次分类小计 vs 上限（超限红字）；
 * - 冲突对渲染参数：星期×节次×周次三重求交（周次缺失保守提示）；
 * - XkCourseClass → 网格 Course 转换（复用 sectionToGridRow 行号映射）。
 */
class XkTabStateTest {

    private fun round(
        id: Int = 461,
        start: String = "2026-12-21 12:00",
        end: String = "2026-12-23 12:00",
        creditMax: Int = 6,
        entryState: String = "未开始",
    ) = XkRound(
        id = id, name = "2026—2027学年第二学期通识选修课", major = "软件工程", grade = "2024",
        direction = "不限", creditMax = creditMax, result = "未发布", roundRule = "1 (随机筛选)",
        start = start, end = end, entryState = entryState,
    )

    private fun klass(
        id: Int = 1,
        roundId: Int = 461,
        day: Int = 4,
        startSec: Int = 7,
        endSec: Int = 8,
        weeks: List<Int> = (1..15).toList(),
        credit: Double = 2.0,
        baseName: String = "《道德经》导读",
    ) = XkCourseClass(
        id = id, roundId = roundId, name = baseName, baseName = baseName,
        credit = credit, hours = 32, weeksText = "1-15", teacher = "何定攀",
        timeText = "周四7-8节(每周)(待定)(1-15周)",
        day = day, startSection = startSec, endSection = endSec, room = "待定",
        weeks = weeks, limit = 80, note = "", preKnowledge = "", limitDesc = "",
    )

    // ---- 状态门控三分支 ----

    @Test
    fun `状态门控 - 服务器时间早于开始为未开始`() {
        val s = deriveRoundStatus(round(), "2026-12-21 10:55:49")
        assertEquals(XkRoundPhase.NOT_STARTED, s.phase)
        assertTrue(s.countdownText.contains("距开始"))
    }

    @Test
    fun `状态门控 - 服务器时间在起止之间为进行中`() {
        val s = deriveRoundStatus(round(), "2026-12-22 09:00:00")
        assertEquals(XkRoundPhase.ONGOING, s.phase)
        assertTrue(s.countdownText.contains("剩余"))
    }

    @Test
    fun `状态门控 - 服务器时间晚于结束为已结束`() {
        val s = deriveRoundStatus(round(), "2026-12-24 00:00:00")
        assertEquals(XkRoundPhase.ENDED, s.phase)
    }

    @Test
    fun `状态门控 - 无服务器时间回退进入列文案`() {
        assertEquals(XkRoundPhase.NOT_STARTED, deriveRoundStatus(round(entryState = "未开始"), null).phase)
        assertEquals(XkRoundPhase.ONGOING, deriveRoundStatus(round(entryState = "进入"), null).phase)
    }

    // ---- 学分按轮次分类小计 ----

    @Test
    fun `学分小计 - 按轮次聚合且不超限`() {
        val subtotals = creditSubtotals(
            rounds = listOf(round(id = 461, creditMax = 6), round(id = 460, creditMax = 2)),
            selected = listOf(klass(id = 1, roundId = 461), klass(id = 2, roundId = 461), klass(id = 3, roundId = 460, baseName = "技能课A")),
        )
        assertEquals(2, subtotals.size)
        val r461 = subtotals.first { it.roundId == 461 }
        assertEquals(4.0, r461.addedCredits, 1e-6)
        assertEquals(6, r461.creditMax)
        assertFalse(r461.overLimit)
        val r460 = subtotals.first { it.roundId == 460 }
        assertEquals(2.0, r460.addedCredits, 1e-6)
        assertFalse(r460.overLimit)
    }

    @Test
    fun `学分小计 - 超限红字标记`() {
        val subtotals = creditSubtotals(
            rounds = listOf(round(id = 461, creditMax = 6)),
            selected = listOf(klass(1), klass(2), klass(3), klass(4)),
        )
        val s = subtotals.first()
        assertEquals(8.0, s.addedCredits, 1e-6)
        assertTrue(s.overLimit)
    }

    @Test
    fun `学分小计 - 无已选课为空列表`() {
        assertTrue(creditSubtotals(listOf(round()), emptyList()).isEmpty())
    }

    // ---- 冲突对 ----

    @Test
    fun `冲突对 - 同日节次段与周次均相交`() {
        val pairs = findClashPairs(listOf(klass(1, startSec = 7, endSec = 8), klass(2, startSec = 8, endSec = 9, baseName = "另一门")))
        assertEquals(1, pairs.size)
        assertEquals(1, pairs.first().firstId)
        assertEquals(2, pairs.first().secondId)
    }

    @Test
    fun `冲突对 - 不同星期或周次错开不冲突`() {
        val differentDay = findClashPairs(listOf(klass(1, day = 4), klass(2, day = 2, baseName = "周二课")))
        assertTrue(differentDay.isEmpty())
        val differentWeeks = findClashPairs(
            listOf(
                klass(1, weeks = (1..8).toList()),
                klass(2, weeks = (9..15).toList(), baseName = "后半学期课"),
            ),
        )
        assertTrue(differentWeeks.isEmpty())
    }

    @Test
    fun `冲突对 - 周次缺失保守判冲突`() {
        val pairs = findClashPairs(
            listOf(
                klass(1, weeks = emptyList()),
                klass(2, weeks = (10..15).toList(), baseName = "周次未知的课"),
            ),
        )
        assertEquals(1, pairs.size)
    }

    // ---- 网格 Course 转换 ----

    @Test
    fun `网格转换 - 节次映射行号与字段`() {
        val c = klass(id = 1, day = 4, startSec = 7, endSec = 8, weeks = (1..15).toList()).let { toGridCourse(it) }
        assertEquals(4, c.dayOfWeek)
        // 第 5-11 节行号 = 节次+2：7-8 节 → 行 9-10
        assertEquals(listOf(9, 10), c.sections)
        assertEquals((1..15).toList(), c.weeks)
        assertEquals("《道德经》导读", c.name)
        assertEquals("何定攀", c.teacher)
        assertEquals("待定", c.location)
        assertEquals(2.0, c.credit, 1e-6)
    }

    // ---- 刷新节流（Task 15A.7：60s 防脚本误判，教务明文警告脚本选课） ----

    @Test
    fun `刷新节流 - 首次放行 60 秒内拦下 到点再放行`() {
        val gate = XkRefreshGate(lastAttemptAtMs = 0L)
        assertTrue(gate.canRefresh(nowMs = 1_000L))
        val afterFirst = gate.record(nowMs = 1_000L)
        assertTrue(!afterFirst.canRefresh(nowMs = 30_000L))
        assertTrue(afterFirst.canRefresh(nowMs = 61_000L))
    }

    @Test
    fun `刷新节流 - 拦下时剩余秒数文案`() {
        val gate = XkRefreshGate(lastAttemptAtMs = 1_000L)
        assertEquals(30, gate.remainingSeconds(nowMs = 31_000L)!!)
        assertTrue(gate.remainingSeconds(nowMs = 61_000L) == null)
    }
}
