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
                    parseCourseCell(text, day, sectionIdx, sectionIdx + span - 1)
                        ?.let { courses.add(it) }
                }
                if (span > 1) rowspanLeft[c] = span - 1 // 只占本列
                c++
            }
        }
        return courses
    }

    /** 解析一个课程格文本（按 \n 分行）："软件质量与测试(A)(24软件)(1班)\n辜萍萍\n主5#408\n1-16周(每周)" */
    internal fun parseCourseCell(text: String, day: Int, startSec: Int, endSec: Int): Course? {
        val lines = text.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.size < 2) return null
        // 周次 = 最后一段含 "周(" 或 "N-M周" 的行
        val weekLine = lines.lastOrNull { it.contains("周(") || Regex("\\d+-\\d+周").containsMatchIn(it) }
            ?: return null
        val weeks = parseWeeks(weekLine) ?: return null
        // 周次行之前的行：课程名(班级) / 教师 / 教室
        val headLines = lines.takeWhile { it !== weekLine }.filter { !it.contains("周(") }
        if (headLines.isEmpty()) return null
        val teacher = headLines.getOrNull(1) ?: ""
        val room = headLines.getOrNull(2) ?: ""
        // 拆课程名与班级：末尾**以数字开头**的括号组（如 (24软件)/(1班)）归班级；
        // 其他括号组（如 (A) 变体号）属于课程名
        var nameAndClass = headLines[0]
        val classBuf = StringBuilder()
        while (true) {
            val m = Regex("\\(([^)]*)\\)$").find(nameAndClass) ?: break
            val content = m.groupValues[1]
            if (!content.matches(Regex("\\d.*"))) break
            classBuf.insert(0, m.value)
            nameAndClass = nameAndClass.substring(0, m.range.first)
        }
        val name = nameAndClass.trim()
        val clazz = classBuf.toString()
        return Course(name, clazz, teacher, room, day, startSec, endSec, weeks)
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
                out.add(AdjustRecord(currentType, tds[2], tds[3], tds[4], tds[5], tds[6], tds[7], tds[8]))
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
