/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.core.logic

/**
 * 嘉庚 13 行网格的节次↔行号映射（自 app data/model 下沉至 core，2026-12-21）。
 * 网格行序：1-4 节占 1-4 行、午1(51)→5、午2(52)→6、第 5-8 节占 7-10 行、第 9-11 节占 11-13 行。
 * 抓取路径（JgClient 门面）、老缓存兜底（Course）、调停补课记录（AdjustedTimetableResolver）共用。
 */

/** 节次文本解析："1-2节" -> [1, 2]；"5-6,9-10节" -> [5, 6, 9, 10]。 */
fun parseSections(raw: String): List<Int> {
    val result = sortedSetOf<Int>()
    val rangeRe = Regex("""(\d+)\s*[-—~至]\s*(\d+)""")
    for (seg in raw.split(",")) {
        val m = rangeRe.find(seg)
        if (m != null) {
            val a = m.groupValues[1].toInt()
            val b = m.groupValues[2].toInt()
            for (i in a..b) result.add(i)
        } else {
            val s = Regex("""\d+""").find(seg)
            if (s != null) result.add(s.value.toInt())
        }
    }
    return result.toList()
}

/** 语义节次号 → 网格行号。映射单调，连续节次区间转换后仍连续。 */
fun sectionToGridRow(section: Int): Int = when (section) {
    51 -> 5
    52 -> 6
    in 1..4 -> section
    else -> section + 2 // 第 5-11 节
}

/**
 * 语义节次文本 → 网格行号列表（调停补课记录 / 老缓存兜底共用）。
 * "5-6节"→[7,8]、"午1-午2节"→[5,6]：先把午间文字码归一成 51/52，再逐节走 [sectionToGridRow]。
 */
fun semanticTextToRows(raw: String): List<Int> =
    parseSections(raw.replace("午1", "51").replace("午2", "52"))
        .map { sectionToGridRow(it) }
        .distinct()
        .sorted()
