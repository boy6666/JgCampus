/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.core.parser

/**
 * 教务首页（登录页，免登录可达）解析。
 *
 * 首页日期表格含「本学期第N周」（JS 拼接的 innerHTML 与静态节点两处出现）——
 * 这是教务服务器计算的**权威教学周**：放假（国庆等）不计入教学周、自动顺延，
 * 因此作为周次显示的第一优先来源（三级兜底：首页权威值 > 假期表修正 > 固定开学日）。
 * 输入应为已解码文本（JwClient.bodyText 已处理 GBK→UTF-8）。
 */
object HomeParser {

    /** 合理学期周数上限（超过视为误匹配，如统计文本）。 */
    private const val MAX_WEEK = 30

    /** 解析当前教学周；无有效标记返回 null。 */
    fun parseCurrentWeek(html: String): Int? =
        Regex("""本学期第\s*(\d+)\s*周""").findAll(html)
            .firstNotNullOfOrNull { m ->
                m.groupValues[1].toIntOrNull()?.takeIf { it in 1..MAX_WEEK }
            }
}
