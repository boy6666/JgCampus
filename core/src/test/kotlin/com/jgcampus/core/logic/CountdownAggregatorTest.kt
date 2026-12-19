package com.jgcampus.core.logic

import org.junit.jupiter.api.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 倒数日聚合（规格 v1.1 Task 6.3，PRD §2.14）：
 * 考试日（自动）+ 自定义倒数日（四六级/放假/报名截止）合并；按剩余天数升序；
 * 过期剔除；同名同日去重；「今天」= 剩 0 天照常展示。
 */
class CountdownAggregatorTest {

    private val today = LocalDate.parse("2026-12-19")

    private fun exam(name: String, date: String) = CountdownExam(name, LocalDate.parse(date))
    private fun custom(id: Long, name: String, date: String, yearly: Boolean = false) =
        CountdownCustom(id, name, LocalDate.parse(date), yearly)

    @Test
    fun `合并排序 - 考试与自定义按剩余天数升序`() {
        val items = CountdownAggregator.aggregate(
            exams = listOf(exam("数据结构期末", "2026-12-28")),
            custom = listOf(custom(1, "四六级", "2026-12-20"), custom(2, "报名截止", "2027-01-05")),
            today = today,
        )
        assertEquals(listOf("四六级", "数据结构期末", "报名截止"), items.map { it.name })
        assertEquals(listOf(1L, 9L, 17L), items.map { it.daysUntil })
    }

    @Test
    fun `今天边界 - 剩0天照常展示`() {
        val items = CountdownAggregator.aggregate(
            exams = listOf(exam("今天的考试", "2026-12-19")),
            custom = emptyList(),
            today = today,
        )
        assertEquals(1, items.size)
        assertEquals(0, items[0].daysUntil)
    }

    @Test
    fun `过期过滤 - 昨天及更早剔除`() {
        val items = CountdownAggregator.aggregate(
            exams = listOf(exam("昨天的考试", "2026-12-18")),
            custom = listOf(custom(1, "过期截止", "2026-12-01")),
            today = today,
        )
        assertTrue(items.isEmpty())
    }

    @Test
    fun `同日去重 - 同名同日只留一条（自定义优先）`() {
        val items = CountdownAggregator.aggregate(
            exams = listOf(exam("四六级", "2026-12-20")),
            custom = listOf(custom(1, "四六级", "2026-12-20")),
            today = today,
        )
        assertEquals(1, items.size)
        assertTrue(items[0].source == CountdownSource.CUSTOM, "同名同日保留用户自定义")
    }

    @Test
    fun `同名不同日 - 两条都保留`() {
        val items = CountdownAggregator.aggregate(
            exams = listOf(exam("四六级", "2026-12-20")),
            custom = listOf(custom(1, "四六级", "2027-06-12")),
            today = today,
        )
        assertEquals(2, items.size)
    }

    @Test
    fun `年度重复 - 已过日期推到下一次出现`() {
        val items = CountdownAggregator.aggregate(
            exams = emptyList(),
            custom = listOf(custom(1, "校庆", "2026-10-01", yearly = true)),
            today = today,
        )
        assertEquals(LocalDate.parse("2027-10-01"), items[0].date)
        assertTrue(items[0].daysUntil > 0)
    }

    @Test
    fun `考试解析失败的时间 - 由调用方过滤 聚合器不收空日期`() {
        // 聚合器输入约定：date 已解析成功的考试（parseExamStart 失败的不会进来）
        val items = CountdownAggregator.aggregate(exams = emptyList(), custom = emptyList(), today = today)
        assertTrue(items.isEmpty())
    }
}
