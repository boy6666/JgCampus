package com.jgcampus.ui.xk

import com.jgcampus.core.model.XkCourseClass
import com.jgcampus.data.model.Course
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 课程班详情与冲突预检（Task 15A.6，PRD §2.20）：
 * - CourseClashChecker 纯函数（13C.3 反向复用合同）：候选 vs 已选课程班 vs 已有课表双源求交；
 *   星期×网格行×周次三重相交，周次缺失保守判冲突；
 * - 冲突报告文案（含对方课名与时间段）；
 * - 添加/移除/换班纯逻辑（同课名多班换班 = 原子移除+添加，幂等）；
 * - 已选清单编解码（DataStore 持久化，损坏还原空）。
 */
class XkDetailTest {

    private fun klass(
        id: Int,
        baseName: String = "《道德经》导读",
        day: Int = 4,
        startSec: Int = 7,
        endSec: Int = 8,
        weeks: List<Int> = (1..15).toList(),
    ) = XkCourseClass(
        id = id, roundId = 461, name = baseName, baseName = baseName,
        credit = 2.0, hours = 32, weeksText = "1-15", teacher = "何定攀",
        timeText = "周四7-8节(每周)(待定)(1-15周)",
        day = day, startSection = startSec, endSection = endSec, room = "待定",
        weeks = weeks, limit = 80, note = "", preKnowledge = "", limitDesc = "",
    )

    private fun gridCourse(
        name: String,
        day: Int = 4,
        rows: List<Int> = listOf(9, 10),
        weeks: List<Int> = (1..16).toList(),
    ) = Course(
        name = name, teacher = "", location = "", campus = "", className = "",
        dayOfWeek = day, sections = rows, weeks = weeks, weeksText = "", credit = 0.0,
        type = "", rawTime = "",
    )

    // ---- 冲突预检：双源求交 ----

    @Test
    fun `冲突预检 - 与已选课班同日同节相交`() {
        val selected = listOf(klass(1, baseName = "《周易》入门"))
        val report = checkClashes(klass(2, baseName = "中国文化思想史"), selected, emptyList())
        assertEquals(1, report.withSelected.size)
        assertEquals("《周易》入门", report.withSelected.first().baseName)
    }

    @Test
    fun `冲突预检 - 与已有课表同日同行段相交`() {
        val timetable = listOf(gridCourse("Linux操作系统"))
        val report = checkClashes(klass(9, baseName = "新候选课"), emptyList(), timetable)
        assertEquals(1, report.withTimetable.size)
        assertEquals("Linux操作系统", report.withTimetable.first().name)
    }

    @Test
    fun `冲突预检 - 不同星期或周次错开不冲突`() {
        val empty = checkClashes(
            klass(9, day = 2),
            listOf(klass(1, day = 4)),
            emptyList(),
        )
        assertTrue(empty.withSelected.isEmpty() && empty.withTimetable.isEmpty())
        val weekDisjoint = checkClashes(
            klass(9, weeks = (1..7).toList()),
            emptyList(),
            listOf(gridCourse("Linux", weeks = (9..16).toList())),
        )
        assertTrue(weekDisjoint.withTimetable.isEmpty())
    }

    @Test
    fun `冲突预检 - 自己不在已选清单中不与自己冲突`() {
        val self = klass(1)
        val report = checkClashes(self, listOf(self), emptyList())
        assertTrue(report.withSelected.isEmpty())
    }

    // ---- 冲突报告文案 ----

    @Test
    fun `冲突文案 - 含对方课名与时间提示`() {
        val texts = clashTexts(
            klass(2, baseName = "中国文化思想史"),
            listOf(klass(1, baseName = "《周易》入门")),
            listOf(gridCourse("Linux操作系统")),
        )
        assertEquals(2, texts.size)
        assertTrue(texts[0].contains("《周易》入门") && texts[0].contains("已选"))
        assertTrue(texts[1].contains("Linux操作系统") && texts[1].contains("已有课表"))
    }

    // ---- 添加 / 移除 / 换班 ----

    @Test
    fun `添加 - 去重幂等`() {
        val ids = addClass(emptyList(), 1)
        assertEquals(listOf(1), addClass(ids, 1))
    }

    @Test
    fun `移除 - 按 id 删除`() {
        assertEquals(listOf(1), removeClass(listOf(1, 2), 2))
    }

    @Test
    fun `换班 - 原子移除旧班添加新班`() {
        val ids = listOf(1, 5)
        assertEquals(listOf(5, 2), swapClass(ids, fromId = 1, toId = 2))
    }

    // ---- 已选清单编解码 ----

    @Test
    fun `已选编解码 - 往返保留序`() {
        val raw = XkSelectionCodec.toJson(listOf(3, 1, 7))
        assertEquals(listOf(3, 1, 7), XkSelectionCodec.fromJson(raw))
    }

    @Test
    fun `已选编解码 - 损坏还原空`() {
        assertTrue(XkSelectionCodec.fromJson("not json").isEmpty())
    }
}
