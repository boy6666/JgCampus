package com.jgcampus.sync

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** 调课通知文案构造（Worker 的可测纯逻辑部分）。 */
class AdjustNotifyTest {

    private val one = listOf("第5周 周三 1-2节 示例课程甲 教室调整：主楼#101 → 理工#204")
    private val many = one + listOf("第8周 周一 3-4节 示例课程戊 新增调/停课：教室 理工#203（2026-11-02）")

    @Test
    fun `空摘要不通知`() {
        assertNull(AdjustNotify.build(emptyList()))
    }

    @Test
    fun `单条摘要全文展示`() {
        assertEquals("调课变化" to one[0], AdjustNotify.build(one))
    }

    @Test
    fun `多条摘要首条加计数`() {
        val (title, text) = AdjustNotify.build(many)!!
        assertEquals("调课变化", title)
        assertEquals("${one[0]} 等 2 条变化", text)
    }
}
