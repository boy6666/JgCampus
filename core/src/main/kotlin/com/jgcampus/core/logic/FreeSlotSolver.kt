/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.core.logic

/**
 * 空档建议（PRD §2.11）：当天一段连续空闲。
 * [startSection]/[endSection] 为嘉庚节次号（1-4 上午、5-8 下午、9-11 晚上），
 * [startRow]/[endRow] 为对应课表网格行号（供课表页定位/高亮）。
 */
data class FreeSlot(
    val segment: String,
    val startSection: Int,
    val endSection: Int,
    val startRow: Int,
    val endRow: Int,
)

/**
 * 课表空档推导（规格 Task 5.2）。
 *
 * 输入 = 当天已占用的网格行号集合。嘉庚 13 行网格
 * （1-4=第 1-4 节、5/6=午 1/午 2、7-10=第 5-8 节、11-13=第 9-11 节，
 * 行序即 JwParser/Wdkc 解析的课表数据行号）。
 *
 * 调用方（app 层）已完成周次/星期/隐藏课程过滤——本函数只做纯几何推导：
 * - 午间两行（5/6）永不参与建议；
 * - 段内连续空闲 < 2 行不成档；
 * - 整段空闲给整段（1-4 / 5-8 / 9-11）。
 */
object FreeSlotSolver {

    /** 三段定义：行区间 → 节次偏移（section = row - offset）。 */
    private val segments = listOf(
        Triple("上午", 1..4, 0),
        Triple("下午", 7..10, 2),
        Triple("晚上", 11..13, 2),
    )

    fun solve(occupiedRows: Set<Int>): List<FreeSlot> {
        val out = mutableListOf<FreeSlot>()
        for ((name, rows, offset) in segments) {
            var runStart: Int? = null
            for (r in rows) {
                val free = r !in occupiedRows
                if (free && runStart == null) runStart = r
                if ((!free || r == rows.last) && runStart != null) {
                    // 段尾且当前行空闲时把该行计入；否则到上一行为止
                    val runEnd = if (free && r == rows.last) r else r - 1
                    if (runEnd - runStart + 1 >= 2) {
                        out.add(
                            FreeSlot(
                                segment = name,
                                startSection = runStart - offset,
                                endSection = runEnd - offset,
                                startRow = runStart,
                                endRow = runEnd,
                            ),
                        )
                    }
                    runStart = null
                }
            }
        }
        return out
    }
}
