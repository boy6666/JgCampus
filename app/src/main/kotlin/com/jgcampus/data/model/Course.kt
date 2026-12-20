/*
 * 派生自 GzmtuView（https://github.com/HZzzHe/GzmtuView），Copyright 2026 HZzzHe，
 * 以 Apache License 2.0 授权。本文件已按本项目需要修改（包名替换、嘉庚教务
 * 数据源适配、文案与交互调整等）。完整许可见根目录 LICENSE 与 NOTICE。
 */
package com.jgcampus.data.model

import org.json.JSONArray
import org.json.JSONObject

/**
 * 课程模型（对应正方课表接口 kbList 中的一项）。
 * 字段映射：kcmc->name, xm->teacher, cdmc->location, xqmc->campus,
 * jxbmc->className, xqj->dayOfWeek, jc->sections, zcd->weeks,
 * xf->credit, kcxszc->type。
 */
data class Course(
    val name: String,
    val teacher: String,
    val location: String,
    val campus: String,
    val className: String,
    val dayOfWeek: Int,        // 星期几 1-7
    val sections: List<Int>,   // 节次（解析后，如 [1,2]）
    val weeks: List<Int>,      // 周次（解析后，1-based；空表示解析失败，视为每周都有）
    val weeksText: String,     // 原始周次文本，如 "1-16周(单)"
    val credit: Double,
    val type: String,          // 课程性质，如 "必修"
    val rawTime: String,       // 原始节次文本，如 "1-2节"
) {
    /** 该课程是否在指定周次上课。weeks 为空时视为每周都有。 */
    fun inWeek(week: Int): Boolean = weeks.isEmpty() || weeks.contains(week)

    /** 是否为单双周课程（只有部分周上课）。 */
    val isAlternate: Boolean
        get() = weeksText.contains("单") || weeksText.contains("双")

    companion object {
        fun fromJson(json: JSONObject): Course {
            val rawWeeks = json.optString("zcd", "")
            val weekInfo = parseWeeks(rawWeeks)
            // 网格行号优先取持久化的 rows（抓取路径已做语义节次→行号转换）；
            // 老缓存无 rows 键时从 jc 文本按同一映射重推，保证回读与同步后显示一致（课表漂移修复）
            val rows = json.optJSONArray("rows")?.let { arr ->
                (0 until arr.length()).mapNotNull { k -> arr.optInt(k).takeIf { it > 0 } }
            } ?: legacyRowsFromRawTime(json.optString("jc", ""))
            return Course(
                name = json.optString("kcmc", "未知课程"),
                teacher = json.optString("xm", ""),
                location = json.optString("cdmc", ""),
                campus = json.optString("xqmc", ""),
                className = json.optString("jxbmc", ""),
                dayOfWeek = json.optString("xqj", "").toIntOrNull() ?: 1,
                sections = rows,
                weeks = weekInfo.weeks,
                weeksText = rawWeeks,
                credit = json.optString("xf", "").toDoubleOrNull() ?: 0.0,
                type = json.optString("kcxszc", ""),
                rawTime = json.optString("jc", ""),
            )
        }

        /**
         * 老缓存兜底：jc 文本是语义节次（"5-6节"=14:30、"午1-午2节"=午间），网格定位需要行号。
         * 先把午间文字码归一成 51/52，再逐节走 [sectionToGridRow]——与抓取路径完全同一映射。
         */
        private fun legacyRowsFromRawTime(rawTime: String): List<Int> {
            val normalized = rawTime.replace("午1", "51").replace("午2", "52")
            return parseSections(normalized).map { sectionToGridRow(it) }.distinct()
        }
    }

    /** 序列化为正方课表接口同构 JSON（供本地缓存往返使用）。 */
    fun toJson(): JSONObject = JSONObject().apply {
        put("kcmc", name)
        put("xm", teacher)
        put("cdmc", location)
        put("xqmc", campus)
        put("jxbmc", className)
        put("xqj", dayOfWeek.toString())
        put("jc", rawTime)
        put("zcd", weeksText)
        put("xf", credit.toString())
        put("kcxszc", type)
        // 网格行号单独持久化：jc 只是语义节次文本，回读若重推会丢 sectionToGridRow 转换（课表漂移根因）
        put("rows", JSONArray(sections))
    }
}

/** 周次解析结果。 */
data class WeekInfo(val weeks: List<Int>, val isAlternate: Boolean)

/**
 * 解析节次文本："1-2节" -> [1, 2]；"5-6,9-10节" -> [5, 6, 9, 10]。
 */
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

/**
 * 解析周次文本并处理单双周。
 * - "1-16周" -> 每周
 * - "1-8,10-16周(单)" -> 单周（1,3,5,7,11,13,15）
 * - "1-16周(双)" -> 双周
 * - "1-16周(单双)" -> 每周
 */
fun parseWeeks(raw: String): WeekInfo {
    val hasDan = raw.contains("单")
    val hasShuang = raw.contains("双")
    val isSingle = hasDan && !hasShuang
    val isDouble = hasShuang && !hasDan
    val alternate = isSingle || isDouble

    val weeks = sortedSetOf<Int>()
    val rangeRe = Regex("""(\d+)\s*[-—~]\s*(\d+)""")
    fun accept(v: Int) {
        if (!alternate || (if (isSingle) v % 2 == 1 else v % 2 == 0)) weeks.add(v)
    }
    for (seg in raw.split(",")) {
        val m = rangeRe.find(seg)
        if (m != null) {
            val a = m.groupValues[1].toInt()
            val b = m.groupValues[2].toInt()
            for (i in a..b) accept(i)
        } else {
            val s = Regex("""\d+""").find(seg)
            if (s != null) accept(s.value.toInt())
        }
    }
    return WeekInfo(weeks = weeks.toList(), isAlternate = alternate)
}
