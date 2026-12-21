/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.core.parser

import com.jgcampus.core.model.AdjustRecord
import com.jgcampus.core.model.Course
import com.jgcampus.core.model.Exam
import com.jgcampus.core.model.Grade
import com.jgcampus.core.model.Semester
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

/**
 * 嘉庚教务 HTML 解析器（GBK 已在上层转 UTF-8）。
 *
 * 课表表结构（实测样本 page_Kb_20261.html）：
 *  - 表头 th：节次/星期 + 周一(colspan 1..2)...，colspan 累加得到列->星期映射
 *  - 课程格：td.daycss，内容 "课程名(班级)<br>教师<br>教室<br>周次模式"，rowspan 跨节
 *  - 周次模式："1-16周(每周)" / "1-15周(单周)" / "2-16周(双周)" / 多段空格分隔 / "3-3周"
 */
object JwParser {

    private val DAY_NAMES = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    // ---------- 学期列表 ----------

    fun parseSemesters(html: String): List<Semester> {
        val doc = Jsoup.parse(html)
        return doc.select("select[name=tm_id] option")
            .map { Semester(it.attr("value").trim(), it.text().trim()) }
            .filter { it.id.isNotEmpty() }
    }

    /**
     * 响应页学期下拉的选中值（服务端学期一致性的权威来源）。
     * 教务对未发布学期无视 tm_id 参数、原样返回当前学期页（2026-12-20 实测
     * tm_id=20262/20261/无参数 三份响应 MD5 相同），故以页面下拉的 selected
     * 选项为准；无下拉/无选中返回 null（调用方自行降级，不做硬校验）。
     */
    fun parseSelectedTmId(html: String): String? =
        Jsoup.parse(html)
            .selectFirst("select[name=tm_id] option[selected]")
            ?.attr("value")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

    // ---------- 我的课程（Wdkc，2026-12-19 起为课表数据主源） ----------

    private val WDKC_DAY_NAMES = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
    private val WDKC_NOON_SECTIONS = mapOf("午1" to 51, "午2" to 52)

    /** 课程名(班级)拆分：末尾**以数字开头**的括号组（如 (24软件)/(1班)）归班级，其余（如 (A) 变体号）属课程名。 */
    private fun splitNameClass(raw: String): Pair<String, String> {
        var nameAndClass = raw
        val classBuf = StringBuilder()
        while (true) {
            val m = Regex("\\(([^)]*)\\)$").find(nameAndClass) ?: break
            val content = m.groupValues[1]
            if (!content.matches(Regex("\\d.*"))) break
            classBuf.insert(0, m.value)
            nameAndClass = nameAndClass.substring(0, m.range.first)
        }
        return nameAndClass.trim() to classBuf.toString()
    }

    /**
     * 解析「我的课程」页（?c=Default&a=Wdkc，tm_id 选学期）：
     * 每行「上课时间地点」= 一条独立排课，行格式
     *   周四5-6节(双周)(理工#406)(2-16周)(可选教师标注)
     * 节次为语义编号（午1=51、午2=52）；单/双周作用于周次范围。
     * 无 rowspan/多段格，不丢段（Kb 网格页曾因多段格子丢课，2026-12-19 切换到此数据源）。
     * 网格行号映射由 app 层门面负责（core 保持语义数据）。
     */
    fun parseMyCourses(html: String): List<Course> {
        val doc = Jsoup.parse(html)
        val out = mutableListOf<Course>()
        for (row in doc.select("#data_table tbody tr")) {
            val tds = row.select("td")
            if (tds.size < 8) continue // 跳过「备注信息」展开行（单个 colspan 大格）
            val nameRaw = tds.getOrNull(1)?.text()?.trim() ?: continue
            if (nameRaw.isEmpty()) continue
            val (name, clazz) = splitNameClass(nameRaw)
            val teacher = tds.getOrNull(3)?.html()
                ?.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "，")
                ?.let { Jsoup.parse(it).wholeText() }
                ?.replace(Regex("\\s+"), "")
                ?.trim() ?: ""
            val timeCell = tds.getOrNull(4) ?: continue
            val timeLines = timeCell.html()
                .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
                .let { Jsoup.parse(it).wholeText() }
                .split("\n").map { it.trim() }.filter { it.isNotEmpty() }
            for (line in timeLines) {
                parseWdkcTimeLine(line)?.let {
                    out += it.copy(name = name, clazz = clazz, teacher = teacher)
                }
            }
        }
        return out
    }

    /**
     * 解析一条上课时间行：返回 Course（name/teacher 为空占位，由 [parseMyCourses] 填充）。
     * 频次（每周/单周/双周）作用于周次范围；范围缺省为止端相同（单周次）。
     */
    internal fun parseWdkcTimeLine(line: String): Course? {
        val m = Regex(
            """^(周[一二三四五六日])(午1|午2|\d+)(?:-(午1|午2|\d+))?节\((每周|单周|双周)\)\(([^)]+)\)\((\d+)(?:-(\d+))?周\)(?:\(([^)]*)\))?\s*$""",
        ).find(line.trim()) ?: return null
        val g = m.groupValues
        val day = WDKC_DAY_NAMES.indexOf(g[1]) + 1
        fun sec(s: String): Int = WDKC_NOON_SECTIONS[s] ?: s.toInt()
        val start = sec(g[2])
        val end = if (g[3].isEmpty()) start else sec(g[3])
        val base = if (g[7].isEmpty()) listOf(g[6].toInt()) else (g[6].toInt()..g[7].toInt()).toList()
        val weeks = when (g[4]) {
            "单周" -> base.filter { it % 2 == 1 }
            "双周" -> base.filter { it % 2 == 0 }
            else -> base // 每周
        }
        if (weeks.isEmpty()) return null
        return Course(name = "", clazz = "", teacher = "", room = g[5], day = day,
            startSection = start, endSection = end, weeks = weeks)
    }

    // ---------- 个人课表 ----------

    fun parseTimetable(html: String): List<Course> {
        val doc = Jsoup.parse(html)
        val tables = doc.select("table")
        // 主课表 = 含 "节次/星期" 表头的表
        val table = tables.firstOrNull { it.selectFirst("th:containsOwn(节次/星期)") != null }
            ?: return emptyList()
        val rows = table.select("tr")
        if (rows.isEmpty()) return emptyList()

        // 1) 表头：列 index -> 星期（colspan 累加）
        val colToDay = mutableMapOf<Int, Int>()
        var col = 0
        var foundHeader = false
        for (th in rows.first()!!.select("th, td")) {
            val text = th.text().trim()
            val cs = th.attr("colspan").toIntOrNull() ?: 1
            if (text == "节次/星期") { foundHeader = true; col += cs; continue }
            if (!foundHeader) continue
            val dayIdx = DAY_NAMES.indexOf(text)
            if (dayIdx >= 0) {
                repeat(cs) { colToDay[col] = dayIdx + 1; col++ }
            } else col += cs
        }

        val courses = mutableListOf<Course>()
        // 2) 数据行：grid 算法处理 rowspan（rowspan 只占本列，行进时逐列消耗）
        val rowspanLeft = IntArray(64) // 每列剩余被上方 rowspan 占用的行数
        val sectionNames = mutableListOf<String>() // 顺序节名：第1节/午1节...
        for (r in 1 until rows.size) {
            val tr = rows[r]
            // 节名（首格）
            val firstTd = tr.selectFirst("td")
            val sectionIdx = r // 数据行序号即节次序（1-based）
            if (firstTd != null) sectionNames.add(firstTd.text().trim())
            var c = 0
            for (td in tr.select("td")) {
                // 跳过被上方 rowspan 占用的列
                while (c < rowspanLeft.size && rowspanLeft[c] > 0) { rowspanLeft[c]--; c++ }
                if (c >= rowspanLeft.size) break
                val span = td.attr("rowspan").toIntOrNull() ?: 1
                val day = colToDay[c]
                // 保留 <br> 换行结构：名称/教师/教室/周次 四行
                val text = td.html().replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
                    .let { Jsoup.parse(it).wholeText() }.trim()
                val isCourse = td.hasClass("daycss") && text.isNotEmpty() && text != "\u00a0"
                if (isCourse && day != null) {
                    courses.addAll(parseCourseCell(text, day, sectionIdx, sectionIdx + span - 1))
                }
                if (span > 1) rowspanLeft[c] = span - 1 // 只占本列
                c++
            }
        }
        return courses
    }

    /**
     * 解析一个课程格文本（按 \n 分行）："课程名(班级)\n教师\n教室\n周次模式"。
     *
     * 多段排课（一格内 ---- 分隔换教室/分周段，如编译原理 1-6/9-13/15-16周 在 A 教室、
     * 第 7 周 B 教室、第 14 周 C 教室）：按 ---- 切段，**每段一条 Course**
     * （继承课程名/教师/星期/节次，各自教室+周次集合）。
     * 此前 lastOrNull 只取最后一个周次行，前面的段全部丢失（2026-12-19 修复）。
     * 单教室多周次行（如形势与政策每周不同老师）：周次行合并为一个集合，仍是一条课。
     */
    internal fun parseCourseCell(text: String, day: Int, startSec: Int, endSec: Int): List<Course> {
        val lines = text.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.size < 2) return emptyList()

        // ---- 分隔符切段；无分隔符 = 单段（首段即完整四行结构）
        val groups = mutableListOf<MutableList<String>>(mutableListOf())
        for (line in lines) {
            if (line.startsWith("----")) groups.add(mutableListOf())
            else groups.last().add(line)
        }
        val head = groups[0]
        if (head.isEmpty()) return emptyList()

        // 课程名(班级)拆分：末尾以数字开头的括号组归班级（如 (24软件)/(1班)）
        val (name, clazz) = splitNameClass(head[0])
        val teacher = head.getOrNull(1) ?: ""

        fun weeksOf(seg: List<String>): List<Int>? =
            parseWeeks(seg.filter { it.contains("周(") || Regex("\\d+-\\d+周").containsMatchIn(it) }.joinToString(" "))

        fun make(room: String, weeks: List<Int>) =
            Course(name, clazz, teacher, room, day, startSec, endSec, weeks)

        return if (groups.size == 1) {
            val weeks = weeksOf(head.drop(2)) ?: return emptyList()
            listOf(make(head.getOrNull(2) ?: "", weeks))
        } else {
            groups.drop(1).mapNotNull { seg ->
                val weeks = weeksOf(seg.drop(1)) ?: return@mapNotNull null
                make(seg.getOrNull(0) ?: "", weeks)
            }
        }
    }

    /** 解析周次描述为具体周集合："1-16周(每周) 2-6周(双周)" / "1-15周(单周)" / "3-3周" */
    internal fun parseWeeks(desc: String): List<Int>? {
        val segs = Regex("(\\d+)-(\\d+)周\\s*(?:\\(([^)]*)\\))?|(\\d+)周\\s*(?:\\(([^)]*)\\))?").findAll(desc)
        if (!segs.any()) return null
        val out = mutableSetOf<Int>()
        for (m in segs) {
            val g = m.groupValues
            val (a, b, type) = if (g[1].isNotEmpty()) Triple(g[1].toInt(), g[2].toInt(), g[3])
            else Triple(g[4].toInt(), g[4].toInt(), g[5])
            when (type) {
                "单周" -> for (w in a..b) if (w % 2 == 1) out.add(w)
                "双周" -> for (w in a..b) if (w % 2 == 0) out.add(w)
                null, "", "每周" -> for (w in a..b) out.add(w)
                else -> for (w in a..b) out.add(w) // 未知类型按每周
            }
        }
        return out.sorted()
    }

    // ---------- 调停补课 ----------

    fun parseAdjust(html: String): List<AdjustRecord> {
        val doc = Jsoup.parse(html)
        val out = mutableListOf<AdjustRecord>()
        var currentType = "调/停课"
        for (table in doc.select("table")) {
            val headers = table.select("tr").firstOrNull()?.select("th")?.map { it.text().trim() } ?: emptyList()
            if (headers.none { it.contains("序号") }) continue
            if (headers.any { it.contains("补课周") }) currentType = "补课"
            for (tr in table.select("tr").drop(1)) {
                val tds = tr.select("td").map { it.text().trim() }
                if (tds.size < 9 || tds.any { it.contains("没有记录") }) continue
                // 类型逐行取「类型」列：调/停课表内调课与停课逐行混排，
                // 网格渲染靠它区分（补课/调课加卡、停课置灰）；表级类型仅作缺列兜底
                val type = tds.getOrNull(1)?.takeIf { it.contains("课") } ?: currentType
                out.add(AdjustRecord(type, tds[2], tds[3], tds[4], tds[5], tds[6], tds[7], tds[8]))
            }
        }
        return out
    }

    // ---------- 考试安排 ----------

    fun parseExams(html: String): List<Exam> {
        val doc = Jsoup.parse(html)
        val table = doc.select("table").firstOrNull {
            it.selectFirst("th:containsOwn(考试名称)") != null
        } ?: return emptyList()
        return table.select("tr").drop(1).mapNotNull { tr ->
            val tds = tr.select("td").map { it.text().trim() }
            if (tds.size < 9 || tds.any { it.contains("没有记录") }) return@mapNotNull null
            Exam(tds[1], tds[2], tds[3], tds[4], tds[5], tds[6], tds[7], tds[8])
        }
    }

    // ---------- 成绩 ----------

    fun parseGrades(html: String): List<Grade> {
        val doc = Jsoup.parse(html)
        val table = doc.select("table").firstOrNull {
            it.selectFirst("th:containsOwn(课程名称)") != null
        } ?: return emptyList()
        return table.select("tr").drop(1).mapNotNull { tr ->
            val tds = tr.select("td").map { it.text().trim() }
            if (tds.size < 8 || tds.any { it.contains("没有记录") }) return@mapNotNull null
            Grade(tds[1], tds[2], tds[3], tds[4], tds[6], tds[7])
        }
    }
}
