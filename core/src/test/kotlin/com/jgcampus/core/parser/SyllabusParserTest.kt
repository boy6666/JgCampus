package com.jgcampus.core.parser

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 执行大纲解析（Task 15A.2）：
 * - 「六、考核要求」表 → AssessmentComponent（构成/方式/比例/时长/标准）；
 * - hasClosedExam = 任一构成方式含"闭卷"（筛选维度，PRD §2.20）；
 * - 多版本执行大纲列表 → SyllabusVersion。
 * ⚠️ 夹具为合成样本（依据用户实测考核构成数值；大纲正文页结构 15A.0 ② 待探，探针到位后校准）。
 */
class SyllabusParserTest {

    /** 用户实测样例：出勤 10% + 平时 20% + 期中闭卷 20%（90分钟）+ 期末闭卷 50%（90分钟）。 */
    private fun closedExamHtml() = SyllabusParser.parseAssessments(res("syllabus_closed_sample.html"))

    /** 全开卷/无考试型：出勤 20% + 平时 40% + 期末考查 40%。 */
    private fun openOnlyHtml() = SyllabusParser.parseAssessments(res("syllabus_open_sample.html"))

    private fun res(name: String) =
        javaClass.classLoader.getResourceAsStream(name)!!.readBytes().toString(Charsets.UTF_8)

    @Test
    fun `考核要求表 - 四行构成解析`() {
        val a = closedExamHtml()
        assertEquals(4, a.size)
        assertEquals("出勤", a[0].component)
        assertEquals(10, a[0].percent)
        assertEquals("期末", a[3].component)
    }

    @Test
    fun `考核要求表 - 方式比例时长标准`() {
        val a = closedExamHtml()
        assertEquals("闭卷", a[2].mode)
        assertEquals(20, a[2].percent)
        assertEquals("90分钟", a[2].duration)
        assertEquals("闭卷", a[3].mode)
        assertEquals(50, a[3].percent)
        assertEquals("90分钟", a[3].duration)
        assertEquals("考查", a[1].mode)
        assertEquals("作业与课堂表现", a[1].standard)
    }

    @Test
    fun `比例合计 - 实测样例 100`() {
        assertEquals(100, closedExamHtml().sumOf { it.percent })
    }

    @Test
    fun `闭卷判定 - 含期中期末闭卷为 true`() {
        assertTrue(SyllabusParser.hasClosedExam(closedExamHtml()))
    }

    @Test
    fun `闭卷判定 - 全开卷无考试型为 false`() {
        val a = openOnlyHtml()
        assertEquals(listOf(20, 40, 40), a.map { it.percent })
        assertEquals(false, SyllabusParser.hasClosedExam(a))
    }

    @Test
    fun `多版本大纲 - 提取执行大纲链接列表`() {
        val versions = SyllabusParser.parseVersions(res("syllabus_versions_sample.html"))
        assertEquals(2, versions.size)
        assertEquals("2024级执行大纲", versions[0].title)
        assertTrue(versions[0].url.contains("dashouce"))
        assertEquals("2025级执行大纲", versions[1].title)
    }

    @Test
    fun `容错 - 无考核要求表与空页`() {
        assertTrue(SyllabusParser.parseAssessments("<html><body><p>无表</p></body></html>").isEmpty())
        assertTrue(SyllabusParser.parseAssessments("").isEmpty())
        assertEquals(false, SyllabusParser.hasClosedExam(emptyList()))
    }

    // ---------- 真实大纲正文页（2026-12-21 实测 dgv2，指导版 2.0） ----------

    /** 真实表头：序号|构成名称|考核方式|成绩比例|备注（无时长列；比例纯数字无 %）。 */
    private fun realAssessments() = SyllabusParser.parseAssessments(res("kc_dgv2_3557.html"))

    @Test
    fun `真实表头 - 构成名称与成绩比例命中`() {
        val a = realAssessments()
        assertEquals(3, a.size)
        assertEquals("出勤", a[0].component)
        assertEquals("课堂点名", a[0].mode)
        assertEquals(10, a[0].percent)
        assertEquals("迟到三次扣2分，旷课一次扣2分", a[0].standard)
    }

    @Test
    fun `真实表头 - 期末闭卷 60 判定`() {
        val a = realAssessments()
        assertEquals("期末", a[2].component)
        assertEquals("闭卷", a[2].mode)
        assertEquals(60, a[2].percent)
        assertTrue(SyllabusParser.hasClosedExam(a))
        // 真实表无时长列
        assertEquals("", a[2].duration)
    }

    @Test
    fun `真实表头 - 比例合计 100`() {
        assertEquals(100, realAssessments().sumOf { it.percent })
    }
}
