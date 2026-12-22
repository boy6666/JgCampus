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
        "《道德经》导读" to listOf(entry(component = "期末", mode = "开卷", percent = 60)),
        "Java企业级Web应用技术" to listOf(entry(component = "期末", mode = "闭卷", percent = 50)),
    )

    private fun entry(
        component: String = "期末", mode: String = "考查", percent: Int = 70,
    ) = SyllabusEntry(
        title = "2025级执行大纲", url = "u",
        assessments = listOf(
            AssessmentComponent("出勤", "", 100 - percent, "", ""),
            AssessmentComponent(component, mode, percent, "", ""),
        ),
    )

    @Test
    fun `考核方式筛选 - 闭卷开卷各自命中`() {
        assertEquals(
            listOf(2),
            applyFilter(classes, XkFilter(modes = setOf("闭卷")), syllabi).map { it.id },
        )
        assertEquals(
            listOf(1),
            applyFilter(classes, XkFilter(modes = setOf("开卷")), syllabi).map { it.id },
        )
    }

    @Test
    fun `考核方式筛选 - 课设匹配课程设计关键词`() {
        // 数据里方式写作「课程设计」（Java 企业级课实测），用户筛选词是「课设」——关键词映射
        val kcsheji = syllabi + mapOf(
            "Java企业级Web应用技术" to listOf(entry(component = "期末", mode = "课程设计", percent = 60)),
        )
        assertEquals(
            listOf(2),
            applyFilter(classes, XkFilter(modes = setOf("课设")), kcsheji).map { it.id },
        )
    }

    @Test
    fun `考核方式筛选 - 机考与多选 OR 组合`() {
        // 样本里无机考课 → 机考单独筛为空；与闭卷多选 = 任一命中
        val withJikao = listOf(klass(4, baseName = "程序设计实践", teacher = "王"))
        val syl = syllabi + mapOf(
            "程序设计实践" to listOf(entry(component = "期末", mode = "机考", percent = 50)),
        )
        assertTrue(applyFilter(classes + withJikao, XkFilter(modes = setOf("机考")), syl).map { it.id } == listOf(4))
        assertEquals(
            listOf(1, 2),
            applyFilter(classes, XkFilter(modes = setOf("开卷", "闭卷")), syllabi).map { it.id },
        )
    }

    @Test
    fun `无数据标签 - 未匹配大纲课可筛出`() {
        val onlyUnknown = listOf(klass(9, baseName = "没有大纲的课", teacher = "师"))
        assertEquals(
            listOf(9),
            applyFilter(onlyUnknown, XkFilter(noSyllabus = true), syllabi).map { it.id },
        )
        // 有大纲课不在无数据集合里（中国文化思想史无大纲 → 命中）
        assertEquals(
            listOf(3),
            applyFilter(classes, XkFilter(noSyllabus = true), syllabi).map { it.id },
        )
    }

    @Test
    fun `考核方式筛选 - 无大纲数据不进方式集合`() {
        val onlyUnknown = listOf(klass(9, baseName = "没有大纲的课", teacher = "师"))
        assertTrue(applyFilter(onlyUnknown, XkFilter(modes = setOf("闭卷")), syllabi).isEmpty())
        assertTrue(applyFilter(onlyUnknown, XkFilter(modes = setOf("开卷")), syllabi).isEmpty())
    }

    @Test
    fun `考核方式筛选 - 空不限含无数据课`() {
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
