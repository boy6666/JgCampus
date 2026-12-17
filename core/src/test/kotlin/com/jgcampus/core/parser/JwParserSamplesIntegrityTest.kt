package com.jgcampus.core.parser

import org.junit.jupiter.api.Test
import kotlin.test.assertTrue

/**
 * 样本结构完整性保护网：确保 resources 下四个样本无论内容如何替换（如去隐私化），
 * 表格结构始终可被解析器消费。内容级断言在 JwParserTest 中。
 */
class JwParserSamplesIntegrityTest {

    private fun res(name: String) =
        javaClass.classLoader.getResourceAsStream(name)!!.readBytes().toString(Charsets.UTF_8)

    @Test
    fun `kb_sample 结构完整 - 至少解析出一条排课`() {
        val courses = JwParser.parseTimetable(res("kb_sample.html"))
        assertTrue(courses.isNotEmpty(), "课表样本应至少解析出一条排课，实际 ${courses.size}")
        assertTrue(courses.all { it.name.isNotBlank() && it.weeks.isNotEmpty() })
    }

    @Test
    fun `cj_sample 结构完整 - 至少解析出一条成绩`() {
        val grades = JwParser.parseGrades(res("cj_sample.html"))
        assertTrue(grades.size >= 3, "成绩样本应至少解析出 3 条，实际 ${grades.size}")
    }

    @Test
    fun `ksap_sample 结构完整 - 可解析无异常`() {
        // 样本本为「当前没有记录」空表，能无异常解析即结构完好
        val exams = JwParser.parseExams(res("ksap_sample.html"))
        assertTrue(exams.isEmpty())
    }

    @Test
    fun `tbk_sample 结构完整 - 可解析无异常`() {
        val adjusts = JwParser.parseAdjust(res("tbk_sample.html"))
        assertTrue(adjusts.isEmpty())
    }
}
