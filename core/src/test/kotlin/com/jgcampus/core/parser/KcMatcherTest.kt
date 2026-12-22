package com.jgcampus.core.parser

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 课程库匹配器（课程班主干名 → 课程库条目择优，大纲拉取接线用）：
 * filter 检索是**包含匹配**，多命中时按「名称以主干名开头 > 包含」择优；
 * 全部未命中返回 null（上层进入未匹配兜底）。
 */
class KcMatcherTest {

    private fun kc(id: Int, name: String) = com.jgcampus.core.model.KcCourse(
        code = "C$id", name = name, credit = 2.0, unit = "",
        syllabusUrls = listOf("/student/index.php?c=Kc&a=dgv2&kc_id=$id"),
    )

    @Test
    fun `择优 - 前缀命中优先于包含命中`() {
        val hits = listOf(kc(1, "大学物理实验(一)"), kc(2, "大学物理(一)"), kc(3, "医学大学物理"))
        val best = KcMatcher.pickBest(hits, "大学物理")
        assertEquals(2, best!!.syllabusUrls.first().substringAfterLast("kc_id=").toInt())
    }

    @Test
    fun `择优 - 无前缀命中时取包含命中`() {
        val hits = listOf(kc(9, "《道德经》导读"))
        val best = KcMatcher.pickBest(hits, "道德经")
        assertEquals(9, best!!.syllabusUrls.first().substringAfterLast("kc_id=").toInt())
    }

    @Test
    fun `未命中 - 空列表返回 null`() {
        assertNull(KcMatcher.pickBest(emptyList(), "不存在的课"))
    }

    @Test
    fun `多前缀命中 - 取第一个保持稳定`() {
        val hits = listOf(kc(5, "Web前端框架技术"), kc(6, "Web前端框架技术(实验)"))
        assertEquals(5, KcMatcher.pickBest(hits, "Web前端框架")!!.syllabusUrls
            .first().substringAfterLast("kc_id=").toInt())
    }

    @Test
    fun `GBK 检索编码 - 黄金值`() {
        // 教务 filter 参数按 GBK 百分号编码（2026-12-22 实测"道德经"=%B5%C0%B5%C2%BE%AD）
        assertEquals("%B5%C0%B5%C2%BE%AD", KcMatcher.gbkPercentEncoded("道德经"))
        assertTrue(KcMatcher.gbkPercentEncoded("Java企业级Web应用技术").startsWith("Java"))
    }
}
