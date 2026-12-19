package com.jgcampus.notify

import com.jgcampus.data.cache.CachedSchedule
import com.jgcampus.data.model.Course
import com.jgcampus.data.model.WeekDates
import com.jgcampus.data.model.skipKey
import org.junit.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 每日课程摘要的今日装配（规格 v1.1 Task 6.1 app 层）：
 * 按「星期 + 周次 + 不上了标记」过滤当天课，换算上课时刻；学期外整周清空；
 * 周次缺失宁可放弃不推，绝不按第 1 周兜底（lessons.md 2026-12-17 教训）。
 */
class MorningDigestTest {

    private val week1Monday = LocalDate.parse("2026-09-07")

    private fun wd() = WeekDates(week1Monday = week1Monday, weekCount = 20, tmId = "20261")

    /** 第 5 周周四 = 2026-10-08。 */
    private val thursday = LocalDate.parse("2026-10-08")

    private fun course(
        name: String,
        day: Int,
        sections: List<Int>,
        weeks: List<Int> = (1..20).toList(),
    ) = Course(
        name = name, teacher = "", location = "主楼#101", campus = "", className = "",
        dayOfWeek = day, sections = sections, weeks = weeks, weeksText = "",
        credit = 0.0, type = "", rawTime = "",
    )

    @Test
    fun `按星期与周次过滤 - 单双周课只在对应周出现`() {
        val cs = listOf(
            course("每周课", day = 4, sections = listOf(1, 2)),
            course("双周课", day = 4, sections = listOf(3, 4), weeks = listOf(2, 4, 6)),
        )
        // 2026-10-08 属第 5 周（奇数周）：双周课不出现
        val lessons = MorningDigest.lessonsForToday(cs, thursday, wd(), emptySet())!!
        assertEquals(listOf("每周课"), lessons.map { it.name })
    }

    @Test
    fun `不上标记 - 当天该节被隐藏`() {
        val cs = listOf(course("每周课", day = 4, sections = listOf(1, 2)))
        val skipped = setOf(cs[0].skipKey(thursday))
        val lessons = MorningDigest.lessonsForToday(cs, thursday, wd(), skipped)!!
        assertTrue(lessons.isEmpty())
    }

    @Test
    fun `时刻换算 - 午1按 12-30 早于第5节`() {
        val cs = listOf(
            course("第五节课", day = 4, sections = listOf(5, 6)),
            course("午间课", day = 4, sections = listOf(51, 52)),
        )
        val lessons = MorningDigest.lessonsForToday(cs, thursday, wd(), emptySet())!!
        assertEquals("午间课", lessons.first().name)
        assertEquals(java.time.LocalTime.of(12, 30), lessons.first().start)
    }

    @Test
    fun `周次缺失 - 宁可不推`() {
        assertNull(MorningDigest.lessonsForToday(emptyList(), thursday, null, emptySet()))
        assertNull(MorningDigest.build(emptyList(), thursday, weekDates = null, skippedKeys = emptySet()))
    }

    @Test
    fun `学期外日期 - 清空课程不误报第1周`() {
        // 寒假里 weekOf 会钳到 1，必须先按学期范围判定，绝不拿第 1 周课冒充今天
        val afterTerm = week1Monday.plusWeeks(21).plusDays(1)
        val lessons = MorningDigest.lessonsForToday(
            listOf(course("每周课", day = 4, sections = listOf(1, 2))),
            afterTerm, wd(), emptySet(),
        )!!
        assertTrue(lessons.isEmpty())
    }

    @Test
    fun `build - 正常学期日产出文案`() {
        val cs = listOf(course("高等数学", day = 4, sections = listOf(1, 2)))
        val d = MorningDigest.build(cs, thursday, wd(), emptySet())!!
        assertEquals("今日课程", d.title)
        assertTrue(d.body.contains("首课 08:00《高等数学》"), d.body)
    }

    @Test
    fun `缓存挑选 - 优先 weekDates 覆盖今天的学期`() {
        val newTerm = CachedSchedule(
            fetchedAt = LocalDate.parse("2026-10-08"),
            result = com.jgcampus.data.model.ScheduleResult(emptyList(), "", ""),
            weekDates = WeekDates(week1Monday = LocalDate.parse("2026-09-07"), weekCount = 20, tmId = "20261"),
        )
        val oldTerm = CachedSchedule(
            fetchedAt = LocalDate.parse("2026-10-09"), // 更新但学期不含今天
            result = com.jgcampus.data.model.ScheduleResult(emptyList(), "", ""),
            weekDates = WeekDates(week1Monday = LocalDate.parse("2026-03-02"), weekCount = 20, tmId = "20252"),
        )
        assertEquals(newTerm, MorningDigest.pickCache(listOf(oldTerm, newTerm), thursday))
    }

    @Test
    fun `缓存挑选 - 都不覆盖时取最新`() {
        val a = CachedSchedule(
            fetchedAt = LocalDate.parse("2026-10-01"),
            result = com.jgcampus.data.model.ScheduleResult(emptyList(), "", ""),
            weekDates = null,
        )
        val b = a.copy(fetchedAt = LocalDate.parse("2026-10-02"))
        assertEquals(b, MorningDigest.pickCache(listOf(a, b), thursday))
    }
}
