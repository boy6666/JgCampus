package com.jgcampus.notify

import com.jgcampus.core.logic.DigestLesson
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 课前 15 分钟提醒的触发时刻计算（规格 v1.1 Task 6.2，PRD §2.13 可选项）：
 * 触发点 = 开课时刻 − 15 分钟；已开课/触发点已过的不排；按时间升序。
 */
class PreClassAlarmTest {

    private fun lesson(name: String, start: String, startSection: Int, endSection: Int) =
        DigestLesson(name = name, room = "主楼#101", start = LocalTime.parse(start),
            startSection = startSection, endSection = endSection)

    private val today = LocalDate.parse("2026-12-19")

    @Test
    fun `正常触发 - 开课前15分钟`() {
        val triggers = PreClassAlarm.triggers(
            listOf(lesson("高数", "08:00", 1, 2)),
            now = LocalDateTime.of(today, LocalTime.of(7, 0)),
        )
        assertEquals(1, triggers.size)
        assertEquals(LocalDateTime.of(today, LocalTime.of(7, 45)), triggers[0].first)
        assertEquals("高数", triggers[0].second.name)
    }

    @Test
    fun `午1课程 - 12-15 触发（51节时刻正确换算）`() {
        val triggers = PreClassAlarm.triggers(
            listOf(lesson("午间课", "12:30", 51, 52)),
            now = LocalDateTime.of(today, LocalTime.of(8, 0)),
        )
        assertEquals(LocalDateTime.of(today, LocalTime.of(12, 15)), triggers[0].first)
    }

    @Test
    fun `已开课与触发点已过 - 均不排`() {
        val now = LocalDateTime.of(today, LocalTime.of(7, 50))
        val triggers = PreClassAlarm.triggers(
            listOf(
                lesson("已开课", "08:00", 1, 2),    // 开课在即但触发点 07:45 已过
                lesson("下午课", "14:30", 5, 6),    // 正常排
            ),
            now = now,
        )
        assertEquals(listOf("下午课"), triggers.map { it.second.name })
    }

    @Test
    fun `多课 - 按触发时间升序`() {
        val triggers = PreClassAlarm.triggers(
            listOf(
                lesson("下午课", "14:30", 5, 6),
                lesson("早课", "08:00", 1, 2),
            ),
            now = LocalDateTime.of(today, LocalTime.of(7, 0)),
        )
        assertTrue(triggers[0].first.isBefore(triggers[1].first))
        assertEquals("早课", triggers[0].second.name)
    }

    @Test
    fun `空课表 - 空触发表`() {
        assertTrue(PreClassAlarm.triggers(emptyList(), LocalDateTime.of(today, LocalTime.of(7, 0))).isEmpty())
    }
}
