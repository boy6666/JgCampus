/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.core.parser

import com.jgcampus.core.model.ElectricRecord
import org.jsoup.Jsoup

/**
 * xyfw 电费页解析（Phase 9 Task 9.2）。
 * /home/electric.html 为服务端直渲染 layui 表格（规格 §7 待探#1 结论：无 XHR，
 * 表单 GET type=1..4 过滤时间范围，limit=20 cookie 控制页大小）。
 *
 * 解析按表头名映射列位（房间/日期/用量（度/吨）/用量（元）/缴费余额（元）/
 * 总用量（度/吨）/总购量（度/吨）/单价（元/度）），列序变化与缺列不敏感；
 * 数据按日期倒序（最新在前），首行余额即当前余额。
 */
object XyfwParser {

    /** 表头名 → 记录字段，映射用 includes 匹配（表头带单位后缀）。 */
    private val HEADER_KEYS = listOf(
        "房间", "日期", "用量（度", "用量（元", "缴费余额", "总用量", "总购量", "单价",
    )

    fun parseElectric(html: String): List<ElectricRecord> {
        val doc = Jsoup.parse(html)
        val table = doc.select("table").firstOrNull { t ->
            val headers = t.select("th").map { it.text().trim() }
            headers.any { it.contains("房间") } && headers.any { it.contains("缴费余额") }
        } ?: return emptyList()

        val headers = table.select("th").map { it.text().trim() }
        val idx = HEADER_KEYS.associateWith { key ->
            headers.indexOfFirst { it.contains(key) }.takeIf { it >= 0 } ?: -1
        }

        return table.select("tr").drop(1).mapNotNull { tr ->
            val tds = tr.select("td").map { it.text().trim() }
            if (tds.isEmpty()) return@mapNotNull null
            val room = idx["房间"]?.takeIf { it >= 0 }?.let { tds.getOrNull(it) } ?: return@mapNotNull null
            if (room.isEmpty()) return@mapNotNull null
            ElectricRecord(
                room = room,
                date = idx["日期"]?.takeIf { it >= 0 }?.let { tds.getOrNull(it) } ?: "",
                usageKwh = idx["用量（度"]?.takeIf { it >= 0 }?.let { tds.getOrNull(it)?.toDoubleOrNull() } ?: 0.0,
                usageFee = idx["用量（元"]?.takeIf { it >= 0 }?.let { tds.getOrNull(it)?.toDoubleOrNull() } ?: 0.0,
                balance = idx["缴费余额"]?.takeIf { it >= 0 }?.let { tds.getOrNull(it)?.toDoubleOrNull() } ?: 0.0,
                totalUsage = idx["总用量"]?.takeIf { it >= 0 }?.let { tds.getOrNull(it)?.toDoubleOrNull() } ?: 0.0,
                totalPurchase = idx["总购量"]?.takeIf { it >= 0 }?.let { tds.getOrNull(it)?.toDoubleOrNull() } ?: 0.0,
                unitPrice = idx["单价"]?.takeIf { it >= 0 }?.let { tds.getOrNull(it)?.toDoubleOrNull() } ?: 0.0,
            )
        }
    }
}
