/* Copyright (c) 2026 JgCampus（嘉庚校园） */

package com.jgcampus.ui.todo

import com.jgcampus.data.store.TodoItem
import java.time.LocalDateTime

/**
 * 待办展示纯函数（PRD §2.11）：今日待办过滤排序 + 临近截止标红判定。
 * 不含 UI 状态，纯 JVM 可测（TodoOrderingTest）。
 */
object TodoOrdering {

    /**
     * 今日待办：未完成且截止在今天内（含已过期未完成的），按截止时间升序。
     * 明天截止、无截止、已完成的不进今日列。
     */
    fun todayItems(items: List<TodoItem>, now: LocalDateTime): List<TodoItem> =
        items
            .filter {
                !it.done && it.due != null && !it.due.toLocalDate().isAfter(now.toLocalDate())
            }
            .sortedBy { it.due }

    /** 临近截止（今日列标红）：未完成且（已过期 或 剩余 ≤ 2 小时）。 */
    fun isUrgent(item: TodoItem, now: LocalDateTime): Boolean =
        !item.done && item.due != null && !item.due.isAfter(now.plusHours(2))
}
