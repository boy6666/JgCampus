package com.jgcampus.ui.todo

import com.jgcampus.data.store.TodoItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/**
 * 待办展示纯函数测试（PRD §2.11 / 规格 Task 5.3 Step 1）：
 * 今日待办过滤与排序、临近截止标红判定。
 */
class TodoOrderingTest {

    private val now = LocalDateTime.of(2026, 12, 20, 10, 0)

    private fun item(
        id: Long,
        due: LocalDateTime?,
        done: Boolean = false,
        title: String = "t$id",
    ) = TodoItem(id = id, title = title, due = due, done = done, createdAt = now)

    // ---- 今日待办：未完成且截止在今天内（含过期未完成），按截止升序 ----

    @Test
    fun `todayItems keeps undone due today or overdue only`() {
        val items = listOf(
            item(1L, now.plusHours(2)),                                    // 今天 12:00 ✓
            item(2L, now.minusDays(1)),                                    // 昨天（过期未完成）✓
            item(3L, now.plusDays(1)),                                     // 明天 ✗
            item(4L, null),                                                // 无截止 ✗
            item(5L, now.plusHours(1), done = true),                       // 已完成 ✗
        )
        assertEquals(listOf(2L, 1L), TodoOrdering.todayItems(items, now).map { it.id })
    }

    @Test
    fun `todayItems sorts by due ascending`() {
        val items = listOf(
            item(1L, now.plusHours(3)),
            item(2L, now.minusHours(1)),
            item(3L, now.plusHours(2)),
        )
        assertEquals(listOf(2L, 3L, 1L), TodoOrdering.todayItems(items, now).map { it.id })
    }

    // ---- 临近截止标红：未完成且（已过期 或 剩余不超过 2 小时） ----

    @Test
    fun `isUrgent when due within two hours`() {
        assertTrue(TodoOrdering.isUrgent(item(1L, now.plusMinutes(90)), now))
    }

    @Test
    fun `isUrgent when overdue and undone`() {
        assertTrue(TodoOrdering.isUrgent(item(1L, now.minusMinutes(30)), now))
    }

    @Test
    fun `not urgent when due later than window`() {
        assertFalse(TodoOrdering.isUrgent(item(1L, now.plusHours(3)), now))
    }

    @Test
    fun `not urgent when done or no due`() {
        assertFalse(TodoOrdering.isUrgent(item(1L, now.plusMinutes(30), done = true), now))
        assertFalse(TodoOrdering.isUrgent(item(2L, null), now))
    }
}
