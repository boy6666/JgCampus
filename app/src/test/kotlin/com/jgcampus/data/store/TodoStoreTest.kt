package com.jgcampus.data.store

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/**
 * 待办存储测试（PRD §2.11 / 规格 Task 5.1）：
 * 编解码往返、损坏容错、增删改查纯函数、按截止时间排序。
 */
class TodoStoreTest {

    private val t0 = LocalDateTime.of(2026, 12, 20, 8, 0)

    private fun item(
        id: Long,
        title: String = "t$id",
        note: String = "",
        due: LocalDateTime? = null,
        course: String = "",
        done: Boolean = false,
        createdAt: LocalDateTime = t0,
    ) = TodoItem(id, title, note, due, course, done, createdAt)

    // ---- 编解码 ----

    @Test
    fun `codec round trip preserves all fields`() {
        val items = listOf(
            item(1L, "交实验报告", note = "实验三 周五前", due = LocalDateTime.of(2026, 12, 21, 17, 10), course = "数据结构"),
            item(2L, "买电容", createdAt = LocalDateTime.of(2026, 12, 20, 9, 30)),
            item(3L, "已交", done = true, due = LocalDateTime.of(2026, 12, 19, 12, 0)),
        )
        assertEquals(items, TodoCodec.fromJson(TodoCodec.toJson(items)))
    }

    @Test
    fun `codec corrupt input returns empty`() {
        assertEquals(emptyList<TodoItem>(), TodoCodec.fromJson("not json"))
        assertEquals(emptyList<TodoItem>(), TodoCodec.fromJson("123"))
    }

    @Test
    fun `codec missing fields fall back to defaults`() {
        val back = TodoCodec.fromJson("""[{"title":"x"}]""")
        assertEquals(1, back.size)
        assertEquals("x", back[0].title)
        assertEquals(null, back[0].due)
        assertEquals(false, back[0].done)
        assertTrue(back[0].id == 0L)
    }

    // ---- 增删改查纯函数 ----

    @Test
    fun `add appends with new id`() {
        val items = listOf(item(1L), item(3L))
        val out = TodoOps.add(items, "新待办", note = "n", due = null, courseName = "", now = t0)
        assertEquals(3, out.size)
        assertEquals(4L, out.last().id)
        assertEquals("新待办", out.last().title)
    }

    @Test
    fun `remove drops only target id`() {
        val items = listOf(item(1L), item(2L), item(3L))
        assertEquals(listOf(1L, 3L), TodoOps.remove(items, 2L).map { it.id })
    }

    @Test
    fun `update transforms only target id`() {
        val items = listOf(item(1L), item(2L))
        val out = TodoOps.update(items, 2L) { it.copy(title = "改了") }
        assertEquals("t1", out[0].title)
        assertEquals("改了", out[1].title)
    }

    @Test
    fun `toggleDone flips done state`() {
        val items = listOf(item(1L), item(2L, done = true))
        val out = TodoOps.toggleDone(items, 1L)
        assertTrue(out[0].done)
        assertTrue(out[1].done)          // 未被切换的条目保持原状
        val back = TodoOps.toggleDone(out, 1L)
        assertTrue(!back[0].done)        // 再切一次恢复
    }

    // ---- 排序：未完成优先，按截止时间升序，无截止排后，已完成沉底 ----

    @Test
    fun `sort puts undone with due first ordered by due`() {
        val items = listOf(
            item(1L, due = LocalDateTime.of(2026, 12, 22, 9, 0)),
            item(2L, done = true, due = LocalDateTime.of(2026, 12, 20, 9, 0)),
            item(3L, due = LocalDateTime.of(2026, 12, 21, 9, 0)),
            item(4L),
        )
        assertEquals(listOf(3L, 1L, 4L, 2L), TodoOps.sortByDue(items).map { it.id })
    }

    @Test
    fun `sort keeps stable order for equal keys`() {
        val items = listOf(item(2L), item(1L))
        assertEquals(listOf(2L, 1L), TodoOps.sortByDue(items).map { it.id })
    }

    @Test
    fun `sort handles empty list`() {
        assertEquals(emptyList<TodoItem>(), TodoOps.sortByDue(emptyList()))
    }
}
