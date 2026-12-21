package com.jgcampus.core.parser

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 课程库解析（Task 15A.0 ①，2026-12-21 实测 `?c=Kc&a=index`）：
 * 行 = 课程代码(toggle)|中文名称|学分|总学时(合计/理论/实践)|管理单位|授课语种|
 * 指导版2.0(dgv2)|指导版3.0(dgv3)——只有指导版列，无执行版；
 * 大纲链接形如 `?c=Kc&a=dgv2&kc_id=N`（正文页含「六、考核方式与要求」表）。
 * ⚠️ 全库 240 页/约 7200 门（spec 记载"4 页"已过时），匹配策略见 store 层。
 */
class KcParserTest {

    private fun page() = KcParser.parseCourseLib(
        javaClass.classLoader.getResourceAsStream("kc_index.html")!!
            .readBytes().toString(Charsets.UTF_8),
    )

    @Test
    fun `课程库首页 - 20 行 total 4798`() {
        val p = page()
        assertEquals(20, p.courses.size)  // 课程库 20 条/页（≠选课课程班的 30）
        assertEquals(4798, p.total)
        assertEquals(1, p.page)
    }

    @Test
    fun `首行字段 - 代码名称学分单位`() {
        val first = page().courses.first()
        assertEquals("00014", first.code)
        assertEquals("货币银行学(A)", first.name)
        assertEquals(3.0, first.credit, 0.001)
        assertEquals("会计与金融学院", first.unit)
    }

    @Test
    fun `大纲链接 - dgv2 kc_id 提取`() {
        val first = page().courses.first()
        assertTrue(first.syllabusUrls.any { it.contains("a=dgv2") && it.contains("kc_id=3557") })
    }

    @Test
    fun `容错 - 空页无表`() {
        assertTrue(KcParser.parseCourseLib("").courses.isEmpty())
        assertTrue(KcParser.parseCourseLib("<html><body>无表</body></html>").courses.isEmpty())
    }
}
