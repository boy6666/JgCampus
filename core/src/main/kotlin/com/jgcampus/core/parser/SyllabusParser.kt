/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.core.parser

import com.jgcampus.core.model.AssessmentComponent
import com.jgcampus.core.model.SyllabusVersion
import org.jsoup.Jsoup

/**
 * 执行大纲解析器（Task 15A.2）：
 * - 「六、考核要求」表 → [AssessmentComponent]（构成/方式/比例/时长/标准 五列）；
 * - [hasClosedExam] = 任一构成方式含"闭卷"（选课筛选维度，PRD §2.20）；
 * - [parseVersions] 多版本执行大纲链接。
 * ⚠️ 大纲正文页真实结构 15A.0 ② 待探（当前无活跃会话可探）——考核表定位按表头含
 *   「构成」+「比例」泛匹配、版本链接按锚文本含「执行大纲」提取；探针到位后校准。
 */
object SyllabusParser {

    private val PERCENT_RE = Regex("""(\d+)\s*%?""")

    /** 解析考核要求表；无表/空页 → 空列表。
     *  列按表头语义映射，兼容两种实测形态：
     *  - 合成/规格版：构成|方式|比例|时长|标准
     *  - 真实 dgv 大纲（2026-12-21 实测）：序号|构成名称|考核方式|成绩比例|备注（无时长列） */
    fun parseAssessments(html: String): List<AssessmentComponent> {
        if (html.isBlank()) return emptyList()
        val doc = Jsoup.parse(html)
        val table = doc.select("table").firstOrNull { t ->
            val heads = t.select("th").map { it.text().trim() }
            heads.any { it.contains("构成") } && heads.any { it.contains("比例") }
        } ?: return emptyList()
        val heads = table.select("thead th").map { it.text().trim() }
        fun col(vararg keys: String): Int = heads.indexOfFirst { h -> keys.any { h.contains(it) } }
        val iComponent = col("构成")
        val iMode = col("考核方式", "方式")
        val iPercent = col("成绩比例", "比例")
        val iDuration = col("时长")
        val iStandard = col("备注", "标准")
        return table.select("tbody tr").mapNotNull { tr ->
            val tds = tr.select("td")
            if (iComponent < 0 || iPercent < 0 || tds.size <= maxOf(iComponent, iPercent)) {
                return@mapNotNull null
            }
            val percent = PERCENT_RE.find(tds[iPercent].text())?.groupValues?.get(1)?.toIntOrNull() ?: 0
            AssessmentComponent(
                component = tds[iComponent].text().trim(),
                mode = if (iMode in tds.indices) tds[iMode].text().trim() else "",
                percent = percent,
                duration = if (iDuration in tds.indices) tds[iDuration].text().trim() else "",
                standard = if (iStandard in tds.indices) tds[iStandard].text().trim() else "",
            )
        }
    }

    /** 任一构成方式含"闭卷"（空列表 → false）。 */
    fun hasClosedExam(assessments: List<AssessmentComponent>): Boolean =
        assessments.any { it.mode.contains("闭卷") }

    /** 多版本执行大纲链接（锚文本含「执行大纲」）；无则空列表。 */
    fun parseVersions(html: String): List<SyllabusVersion> {
        if (html.isBlank()) return emptyList()
        return Jsoup.parse(html).select("a").mapNotNull { a ->
            val title = a.text().trim()
            if (!title.contains("执行大纲")) return@mapNotNull null
            val href = a.attr("href")
            if (href.isBlank()) return@mapNotNull null
            SyllabusVersion(title = title, url = href)
        }
    }
}
