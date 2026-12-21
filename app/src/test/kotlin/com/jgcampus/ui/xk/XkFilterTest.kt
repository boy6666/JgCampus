package com.jgcampus.ui.xk

import com.jgcampus.core.model.AssessmentComponent
import com.jgcampus.core.model.XkCourseClass
import com.jgcampus.data.store.SyllabusEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 选课筛选纯函数（Task 15A.5，PRD §2.20）：
 * 搜索（课程名/老师本地即搜）+ 星期 chips + 节次 chips + 老师 chips + 有无闭卷二选一，
 * 各维度叠加求交；考核摘要徽标 [无闭卷]绿 / [期末闭卷50%]橙；无大纲数据不显示。
 */
class XkFilterTest {

    private fun klass(
        id: Int,
        baseName: String = "《道德经》导读",
        name: String = "$baseName (人文艺术类-人文类) / (x)",
        teacher: String = "何定攀",
        day: Int = 4,
        startSec: Int = 7,
        endSec: Int = 8,
    ) = XkCourseClass(
        id = id, roundId = 461, name = name, baseName = baseName,
        credit = 2.0, hours = 32, weeksText = "1-15", teacher = teacher,
        timeText = "周${if (day == 4) "四" else "二"}7-8节(每周)(待定)(1-15周)",
        day = day, startSection = startSec, endSection = endSec, room = "待定",
        weeks = (1..15).toList(), limit = 80, note = "", preKnowledge = "", limitDesc = "",
    )

    private val classes = listOf(
        klass(1, baseName = "《道德经》导读"),
        klass(2, baseName = "Java企业级Web应用技术", teacher = "林伟", day = 2, startSec = 3, endSec = 4),
        klass(3, baseName = "中国文化思想史", teacher = "何定攀", day = 4, startSec = 9, endSec = 10),
    )

    // ---- 搜索 ----

    @Test
    fun `搜索 - 命中主干名与老师`() {
        val byName = applyFilter(classes, XkFilter(query = "道德经"))
        assertEquals(listOf(1), byName.map { it.id })
        val byTeacher = applyFilter(classes, XkFilter(query = "林伟"))
        assertEquals(listOf(2), byTeacher.map { it.id })
    }

    @Test
    fun `搜索 - ASCII 不分大小写且空查询全量`() {
        assertEquals(listOf(2), applyFilter(classes, XkFilter(query = "java")).map { it.id })
        assertEquals(classes.map { it.id }, applyFilter(classes, XkFilter()).map { it.id })
    }

    // ---- 星期 / 节次 / 老师 ----

    @Test
    fun `星期过滤 - 只留所选星期`() {
        assertEquals(listOf(1, 3), applyFilter(classes, XkFilter(days = setOf(4))).map { it.id })
    }

    @Test
    fun `节次过滤 - 课程班节次段覆盖所选节次即命中`() {
        assertEquals(listOf(1), applyFilter(classes, XkFilter(sections = setOf(7))).map { it.id })
        assertEquals(listOf(1, 3), applyFilter(classes, XkFilter(sections = setOf(7, 10))).map { it.id })
    }

    @Test
    fun `老师过滤 - 精确匹配`() {
        assertEquals(listOf(1, 3), applyFilter(classes, XkFilter(teachers = setOf("何定攀"))).map { it.id })
    }

    // ---- 叠加 ----

    @Test
    fun `叠加 - 搜索与星期与老师同时生效`() {
        val out = applyFilter(
            classes,
            XkFilter(query = "思想史", days = setOf(4), teachers = setOf("何定攀")),
        )
        assertEquals(listOf(3), out.map { it.id })
    }

    // ---- 老师本地聚合 ----

    @Test
    fun `老师聚合 - 去重排序`() {
        assertEquals(listOf("何定攀", "林伟"), teacherOptions(classes))
    }

    // ---- 闭卷维度 ----

    private val syllabi = mapOf(
        "《道德经》导读" to listOf(entry(closed = false)),
        "Java企业级Web应用技术" to listOf(entry(closed = true, finalPercent = 50)),
    )

    private fun entry(closed: Boolean, finalPercent: Int = 0) = SyllabusEntry(
        title = "2025级执行大纲", url = "u",
        assessments = if (closed) listOf(
            AssessmentComponent("出勤", "", 10, "", ""),
            AssessmentComponent("期末", "闭卷", finalPercent, "90分钟", ""),
        ) else listOf(
            AssessmentComponent("出勤", "", 30, "", ""),
            AssessmentComponent("期末", "考查", 70, "", "课程论文"),
        ),
    )

    @Test
    fun `闭卷维度 - true 只留闭卷课 false 只留无闭卷课`() {
        assertEquals(
            listOf(2),
            applyFilter(classes, XkFilter(closedExam = true), syllabi).map { it.id },
        )
        assertEquals(
            listOf(1),
            applyFilter(classes, XkFilter(closedExam = false), syllabi).map { it.id },
        )
    }

    @Test
    fun `闭卷维度 - 无大纲数据不进任一集合`() {
        val onlyUnknown = listOf(klass(9, baseName = "没有大纲的课", teacher = "师"))
        assertTrue(
            applyFilter(onlyUnknown, XkFilter(closedExam = true), syllabi).isEmpty(),
        )
        assertTrue(
            applyFilter(onlyUnknown, XkFilter(closedExam = false), syllabi).isEmpty(),
        )
    }

    @Test
    fun `闭卷维度 - null 不限含无数据课`() {
        val mixed = classes + klass(9, baseName = "没有大纲的课", teacher = "师")
        assertEquals(mixed.map { it.id }, applyFilter(mixed, XkFilter(), syllabi).map { it.id })
    }

    // ---- 考核摘要徽标 ----

    @Test
    fun `徽标 - 期末闭卷比例橙标`() {
        val badge = examBadge(classes[1], syllabi)
        assertEquals("期末闭卷50%", badge!!.label)
        assertTrue(badge.closed)
    }

    @Test
    fun `徽标 - 无闭卷绿标`() {
        val badge = examBadge(classes[0], syllabi)
        assertEquals("无闭卷", badge!!.label)
        assertTrue(!badge.closed)
    }

    @Test
    fun `徽标 - 无大纲数据为 null 不显示`() {
        assertNull(examBadge(classes[2], syllabi))
    }
}
