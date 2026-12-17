package com.jgcampus.core.logic

import com.jgcampus.core.model.AdjustRecord
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 调停补课 diff（规格 v1.1 Task 3.2）：
 * - 首基线（旧记录为空）→ 不通知全量，返回空；
 * - 记录身份 = type+课程+周+星期+节次+日期；教室/教师变更仍算同一条的变更；
 * - 新增 → 通知；变更 → 通知；消失（补课完成/过期）→ 不通知（勿扰）。
 */
class AdjustDiffTest {

    private fun rec(
        type: String = "调/停课",
        course: String = "示例课程甲(24软件)(1班)",
        teacher: String = "甲老师",
        week: String = "第5周",
        day: String = "周三",
        section: String = "1-2节",
        date: String = "2026-10-14",
        room: String = "主楼#101",
    ) = AdjustRecord(type, course, teacher, week, day, section, date, room)

    @Test
    fun `首基线不通知`() {
        val fresh = listOf(rec(), rec(type = "补课", room = "公教#301"))
        assertTrue(AdjustDiff.compute(emptyList(), fresh).isEmpty())
    }

    @Test
    fun `无变化返回空`() {
        val base = listOf(rec())
        assertTrue(AdjustDiff.compute(base, listOf(rec())).isEmpty())
    }

    @Test
    fun `新增一条通知一条`() {
        val base = listOf(rec())
        val changed = base + rec(
            course = "示例课程戊(24软件)(1班)", teacher = "戊老师", week = "第8周",
            day = "周一", section = "3-4节", date = "2026-11-02", room = "理工#203",
        )
        val out = AdjustDiff.compute(base, changed)
        assertEquals(1, out.size)
        assertTrue(out[0].contains("示例课程戊"), "摘要应含课程名：${out[0]}")
        assertTrue(out[0].contains("理工#203"))
    }

    @Test
    fun `教室变更通知（调教室场景）`() {
        val base = listOf(rec())
        val changed = listOf(rec(room = "理工#204"))
        val out = AdjustDiff.compute(base, changed)
        assertEquals(1, out.size)
        assertTrue(out[0].contains("主楼#101") && out[0].contains("理工#204"), "摘要应含新旧教室：${out[0]}")
    }

    @Test
    fun `记录消失不通知`() {
        val base = listOf(rec(), rec(room = "主楼#102", section = "3-4节"))
        val changed = listOf(rec()) // 另一条消失（补课完成/过期）
        assertTrue(AdjustDiff.compute(base, changed).isEmpty())
    }

    @Test
    fun `摘要文案可读`() {
        val out = AdjustDiff.compute(
            listOf(rec(room = "主楼#101")),
            listOf(rec(room = "理工#204")),
        )
        assertEquals(
            "第5周 周三 1-2节 示例课程甲(24软件)(1班) 教室调整：主楼#101 → 理工#204",
            out[0],
        )
    }
}
