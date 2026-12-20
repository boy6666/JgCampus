package com.jgcampus.core.logic

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 课表空档推导（规格 Task 5.2，PRD §2.11）：
 * 输入 = 当天已占用网格行号集合（嘉庚 13 行：1-4=第1-4节、5 与 6=午1 午2、7-10=第5-8节、11-13=第9-11节）。
 * 规则：午间两行永不建议；段内连续空闲不足 2 行不成档；整段空闲给整段。
 */
class FreeSlotSolverTest {

    @Test
    fun `全天无课 - 给出上午下午晚上三段整档`() {
        val slots = FreeSlotSolver.solve(emptySet())
        assertEquals(3, slots.size)
        assertEquals(FreeSlot("上午", 1, 4, 1, 4), slots[0])
        assertEquals(FreeSlot("下午", 5, 8, 7, 10), slots[1])
        assertEquals(FreeSlot("晚上", 9, 11, 11, 13), slots[2])
    }

    @Test
    fun `上午前两节被占 - 上午剩 3-4 节其余整段`() {
        val slots = FreeSlotSolver.solve(setOf(1, 2))
        assertEquals(3, slots.size)
        assertEquals(FreeSlot("上午", 3, 4, 3, 4), slots[0])
        assertEquals(FreeSlot("下午", 5, 8, 7, 10), slots[1])
        assertEquals(FreeSlot("晚上", 9, 11, 11, 13), slots[2])
    }

    @Test
    fun `连续空闲不足两节 - 不成档`() {
        // 上午只剩第 4 节（1 行）、下午只剩第 6 节（行 8，1 行）→ 都不建议，只有晚上
        val slots = FreeSlotSolver.solve(setOf(1, 2, 3, 7, 9, 10))
        assertEquals(1, slots.size)
        assertEquals(FreeSlot("晚上", 9, 11, 11, 13), slots[0])
    }

    @Test
    fun `午间两行不算空档 - 任何建议不覆盖行 5 与行 6`() {
        val slots = FreeSlotSolver.solve(setOf(1, 2, 3, 4))
        // 上午整段被占 → 无上午档；午间空闲但不建议；下午与晚上整段空闲
        assertEquals(2, slots.size)
        assertTrue(slots.all { it.startRow > 6 })
        assertEquals(FreeSlot("下午", 5, 8, 7, 10), slots[0])
        assertEquals(FreeSlot("晚上", 9, 11, 11, 13), slots[1])
    }

    @Test
    fun `下午后两节被占 - 下午剩 5-6 节`() {
        val slots = FreeSlotSolver.solve(setOf(9, 10))
        assertEquals(FreeSlot("下午", 5, 6, 7, 8), slots.first { it.segment == "下午" })
    }

    @Test
    fun `全天被占 - 无空档`() {
        val occupied = (1..13).toSet()
        assertEquals(emptyList(), FreeSlotSolver.solve(occupied))
    }
}
