package com.jgcampus.core.parser

import com.jgcampus.core.model.KcCourse
import java.net.URLEncoder

/**
 * 课程库匹配器（大纲拉取接线，2026-12-22）：课程班主干名在课程库检索结果中择优。
 * filter 检索是**包含匹配**（实测"道德经"命中《道德经》导读）；多命中时
 * 「名称以主干名开头」优先于「包含」，保持稳定取首个；未命中返回 null 由上层兜底。
 */
object KcMatcher {

    /** 课程库条目择优：前缀命中里取名称最短（残留最少=最贴近主干，如 大学物理(一) 优先于
     *  大学物理实验(一)）> 包含命中首个 > 列表首个；空列表 → null。 */
    fun pickBest(courses: List<KcCourse>, baseName: String): KcCourse? {
        if (courses.isEmpty()) return null
        return courses.filter { it.name.startsWith(baseName) }
            .minByOrNull { it.name.length }
            ?: courses.firstOrNull { it.name.contains(baseName) }
            ?: courses.first()
    }

    /** 教务 filter 参数 GBK 百分号编码（教务为 GBK 系统，2026-12-22 实测黄金值）。 */
    fun gbkPercentEncoded(keyword: String): String =
        URLEncoder.encode(keyword, charset("GBK")).replace("+", "%20")
}
