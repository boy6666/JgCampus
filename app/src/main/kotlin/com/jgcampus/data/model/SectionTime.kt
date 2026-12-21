/*
 * 派生自 GzmtuView（https://github.com/HZzzHe/GzmtuView），Copyright 2026 HZzzHe，
 * 以 Apache License 2.0 授权。本文件已按本项目需要修改（包名替换、节次编号与作息表
 * 换为嘉庚教务部《上课时间表》、网格行序适配等）。完整许可见根目录 LICENSE 与 NOTICE。
 */
package com.jgcampus.data.model

/** 节次时间（上课起止时间）。 */
data class SectionTime(val section: Int, val start: String, val end: String)

/**
 * 嘉庚学院 13 行上课时间表（教务部《上课时间表》
 * https://jwb.xujc.com/2020/1006/c5996a124191/page.htm，2026-12-17 核对）。
 *
 * 编号沿用嘉庚课表行序（JwParser 输出的行号即网格行号）：
 * 第 1-4 节、午 1(51)、午 2(52)、第 5-8 节、第 9-11 节。
 * 官方页面只列到第 10 节（21:10 结束）；第 11 节按 10 分钟间隔推算为 21:20-22:05，**待核实**。
 */
val kDefaultSectionTimes: List<SectionTime> = listOf(
    SectionTime(1, "08:00", "08:45"),
    SectionTime(2, "08:55", "09:40"),
    SectionTime(3, "10:00", "10:45"),
    SectionTime(4, "10:55", "11:40"),
    SectionTime(51, "12:30", "13:15"), // 午1
    SectionTime(52, "13:25", "14:10"), // 午2
    SectionTime(5, "14:30", "15:15"),
    SectionTime(6, "15:25", "16:10"),
    SectionTime(7, "16:30", "17:15"),
    SectionTime(8, "17:25", "18:10"),
    SectionTime(9, "19:30", "20:15"),
    SectionTime(10, "20:25", "21:10"),
    SectionTime(11, "21:20", "22:05"), // 推算，待核实
)

/** 节次显示标签：午间两节显示「午1/午2」，其余显示节次号。 */
fun sectionLabel(section: Int): String = when (section) {
    51 -> "午1"
    52 -> "午2"
    else -> "$section"
}

/**
 * 语义节次号 → 课表网格行号。
 * 网格行序 = [kDefaultSectionTimes] 顺序：1-4 节占 1-4 行、午1(51)→5、午2(52)→6、
 * 第 5-8 节占 7-10 行、第 9-11 节占 11-13 行。
 * Wdkc 数据源的节次是语义编号，网格按行号定位，门面层（JgClient）负责转换；
 * 映射单调，连续节次区间转换后仍连续。
 */
fun sectionToGridRow(section: Int): Int = when (section) {
    51 -> 5
    52 -> 6
    in 1..4 -> section
    else -> section + 2 // 第 5-11 节
}

/**
 * 语义节次文本 → 网格行号列表（补课记录 / 老缓存兜底共用）。
 * "5-6节"→[7,8]、"午1-午2节"→[5,6]：先把午间文字码归一成 51/52，再逐节走 [sectionToGridRow]。
 */
fun semanticTextToRows(raw: String): List<Int> =
    parseSections(raw.replace("午1", "51").replace("午2", "52"))
        .map { sectionToGridRow(it) }
        .distinct()
        .sorted()
