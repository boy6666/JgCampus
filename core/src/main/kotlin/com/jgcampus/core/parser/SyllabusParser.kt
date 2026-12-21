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

    /** 解析考核要求表；无表/空页 → 空列表。 */
    fun parseAssessments(html: String): List<AssessmentComponent> {
        if (html.isBlank()) return emptyList()
        val doc = Jsoup.parse(html)
        val table = doc.select("table").firstOrNull { t ->
            val heads = t.select("th").map { it.text().trim() }
            "构成" in heads && "比例" in heads
        } ?: return emptyList()
        return table.select("tbody tr").mapNotNull { tr ->
            val tds = tr.select("td")
            if (tds.size < 3) return@mapNotNull null
            val percent = PERCENT_RE.find(tds[2].text())?.groupValues?.get(1)?.toIntOrNull() ?: 0
            AssessmentComponent(
                component = tds[0].text().trim(),
                mode = tds[1].text().trim(),
                percent = percent,
                duration = if (tds.size > 3) tds[3].text().trim() else "",
                standard = if (tds.size > 4) tds[4].text().trim() else "",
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
