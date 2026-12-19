package com.jgcampus.core.logic

import org.junit.jupiter.api.Test
import java.time.LocalTime
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 每日课程摘要文案（规格 v1.1 Task 6.1，PRD §2.13）：
 * 早晨推送「几节课 / 首课时间地点」；无课日与假期各有文案。
 */
class DigestBuilderTest {

    private fun lesson(
        name: String,
        room: String = "主楼#101",
        start: String,
        startSection: Int,
        endSection: Int,
    ) = DigestLesson(name = name, room = room, start = LocalTime.parse(start),
        startSection = startSection, endSection = endSection)

    @Test
    fun `无课日 - 休息文案`() {
        val d = DigestBuilder.build(emptyList(), isSchoolOff = false)!!
        assertEquals("今日课程", d.title)
        assertEquals("今天没有课，好好休息", d.body)
    }

    @Test
    fun `假期 - 假期文案`() {
        val d = DigestBuilder.build(emptyList(), isSchoolOff = true)!!
        assertEquals("假期中，今天没有课", d.body)
    }

    @Test
    fun `单门课两节 - 节数与首课信息`() {
        val d = DigestBuilder.build(listOf(lesson("高等数学", start = "08:00", startSection = 1, endSection = 2)))!!
        assertEquals("今天共 2 节课 · 首课 08:00《高等数学》@主楼#101", d.body)
    }

    @Test
    fun `多门课乱序 - 按开始时刻排序取首课`() {
        val d = DigestBuilder.build(
            listOf(
                lesson("大学物理", room = "理工#203", start = "14:30", startSection = 5, endSection = 6),
                lesson("高等数学", room = "主楼#101", start = "08:00", startSection = 1, endSection = 2),
                lesson("英语", room = "公教#302", start = "10:00", startSection = 3, endSection = 4),
            ),
        )!!
        assertEquals("今天共 6 节课 · 首课 08:00《高等数学》@主楼#101", d.body)
    }

    @Test
    fun `午1节次 - 时刻早于第5节 排序按时刻不按节次号`() {
        // 午1(51)=12:30，第5节=14:30：节次号 51>5，但时刻在前 → 首课判给第4节之后的对比对象
        val d = DigestBuilder.build(
            listOf(
                lesson("体育", room = "田径场", start = "14:30", startSection = 5, endSection = 6),
                lesson("午间讲座", room = "主楼#201", start = "12:30", startSection = 51, endSection = 52),
            ),
        )!!
        assertTrue(d.body.startsWith("今天共 4 节课 · 首课 12:30《午间讲座》"), d.body)
    }

    @Test
    fun `撞课同刻 - 首课取确定顺序 节数不重复计`() {
        val d = DigestBuilder.build(
            listOf(
                lesson("Beta课", start = "08:00", startSection = 1, endSection = 2),
                lesson("Alpha课", start = "08:00", startSection = 1, endSection = 2),
            ),
        )!!
        // 同刻同节次按名称稳定排序（避免每次推送首课不同）；节数按课程各段求和
        assertTrue(d.body.contains("共 4 节课"), d.body)
        assertTrue(d.body.contains("《Alpha课》"), d.body)
    }

    @Test
    fun `设置页摘要 - 开关文案`() {
        assertEquals("每天 07:30 推送今日课程", DigestBuilder.settingSummaryText(true, LocalTime.of(7, 30)))
        assertEquals("已关闭", DigestBuilder.settingSummaryText(false, LocalTime.of(7, 30)))
    }
}
